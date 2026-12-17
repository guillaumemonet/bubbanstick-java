package bubba.game;

import bubba.cpu.GameMemory;

/**
 * 0x3AF0: one turn of the game's main loop, in Java. The VBL waits are not part of the logic; the
 * keyboard (0x79CE) and the BOB display (0x8470) are hooks of the emulator.
 */
public final class MainLoop {

    private MainLoop() {
    }

    /** One frame; returns false when the level is over (the original goes to 0x3CF0). */
    public static boolean frame(GameMemory m) {
        m.write8(0x827c, 0);
        m.write16(0x10b0a, m.read16(0x10b0a) + 1);
        m.write32(0xcae6, m.camera.x());
        shuffleRandom(m);
        m.write32(0xcae2, m.read32(0xcada));
        m.write32(0xcada, m.bubba.x());
        m.write32(0xcade, m.bubba.y());
        if (m.read8(0x10abc) != 0) { // level over: a countdown
            int t = (short) (m.read16(0x10ac4) - 1);
            m.write16(0x10ac4, t);
            if (t <= 0) {
                return false;
            }
        }
        if (m.read8(0x4050) != 0) {
            pause(m);
            return true;
        }
        int key = readKey(m);
        if (key == KEY_P) {
            pause(m);
            return true;
        }
        if (key == KEY_ESC) { // give up the level
            m.write8(0x8278, 0xff);
            m.write8(0x10abc, 0xff);
            m.write16(0x10ac4, 0);
            m.write8(0x108e7, 0);
            m.write8(0x827f, 0);
        }
        return rest(m);
    }

    /**
     * The four words of the random generator ($10894) stirred four times (the generator itself,
     * {@link Regs#random}, steps them on demand).
     */
    private static void shuffleRandom(GameMemory m) {
        int w0 = m.read16(Regs.RND), w1 = m.read16(Regs.RND + 2), w2 = m.read16(Regs.RND + 4), w3 = m.read16(Regs.RND + 6);
        for (int i = 0; i < 4; i++) {
            w1 ^= w0;
            w2 ^= w1;
            w3 ^= w2;
            w3 = ((w3 >>> 1) | (w3 << 15)) & 0xffff;
            w0 ^= w3;
            w2 = (w2 + w0) & 0xffff;
            w1 = (w1 - w3) & 0xffff;
        }
        m.write16(Regs.RND, w0);
        m.write16(Regs.RND + 2, w1);
        m.write16(Regs.RND + 4, w2);
        m.write16(Regs.RND + 6, w3);
    }

    /** 0x79CE: the next key of the keyboard buffer $7EE4 (8 bytes, read index $7EE2, write $7EE0), -1 if none. */
    static int readKey(GameMemory m) {
        int r = m.read16(0x7ee2);
        if (r == m.read16(0x7ee0)) {
            return -1;
        }
        int key = m.read8(0x7ee4 + (short) r);
        m.write16(0x7ee2, (r + 1) & 7);
        return key;
    }

    /** Keys as the keyboard interrupt (0x799E) stores them: the raw code inverted. */
    public static final int KEY_P = 0xe6, KEY_ESC = 0xba;

    /** True while the game waits in its pause loop (0x3B9C). */
    public static boolean paused(GameMemory m) {
        return m.read8(0x826b) != 0;
    }

    /** 0x3B9C: the pause starts; the loop waits for a key ({@link #turn(GameMemory)}). */
    private static void pause(GameMemory m) {
        m.write8(0x8270, 0);
        m.write8(0x826b, 0xff);
        m.write8(0x826c, 0);
    }

    /**
     * One turn of the pause loop (0x3BAE): nothing moves until a key is read; then the frame
     * goes on where the pause stopped it (0x3BC0). Returns false when the level is over.
     */
    public static boolean turn(GameMemory m) {
        m.write8(0x8270, 0);
        m.write8(0x826c, 0);
        if (readKey(m) < 0) {
            return true;
        }
        m.write8(0x826b, 0);
        m.write8(0x827e, 0);
        return rest(m);
    }

    /** 0x3BC0: the rest of the frame (objects, hero, camera, display lists). */
    private static boolean rest(GameMemory m) {
        BlockAnims.run(m);           // 0xC6B4
        ObjectLoop.update(m);        // 0xDEE0
        int flags = 0x1750b;
        if (m.bubba.holdsStix() == 0) {
            m.write8(flags, m.read8(flags) & 0xf9);
            StixPort.run(m);         // 0xBEA8
        } else {
            m.write8(flags, m.read8(flags) & 0xfb);
        }
        BigObjects.update(m);        // 0xF04E
        m.write8(flags, (m.read8(flags) & 6) | 0x19);
        if (m.read8(0x10aba) != 0 || m.read16(0xbda4) == 0x32) {
            m.write8(flags, m.read8(flags) & ~1);
        }
        SolidObjects.run(m);         // 0xF9A2
        if (m.bubba.holdsStix() != 0) {
            m.write8(flags, m.read8(flags) & 0xfd);
        }
        HeroStates.frame(m);         // 0x9EFA
        HeroPhysics.move(m);         // 0xD042
        m.write16(0x61b62, (m.read8(0xcac8) & 4) != 0 ? 0 : 0x24); // chip hunk +$1B62 (copper list)
        bubba.world.Bubba h = m.bubba;
        int state = h.contacts();
        if ((state & 1) != 0 || h.px() != h.lastPx()) {
            h.lastContacts(state);
            h.wallFacing(h.facingLeft());
            h.wallPy(h.py());
        }
        if (h.walking() != 0 && h.vx() == 0) {
            h.running(0);
            HeroStates.epilogue(m, HeroHandlers.STATE, 0); // 0x9FD8, sub-state 0
        }
        HeroContacts.contacts(m);    // 0xF5F6
        CameraPorts.camera(m);       // 0x4A3A
        CameraPorts.scroll(m);       // 0x4BFC
        BlockAnims.phase(m);         // 0x51D4
        ObjectLife.activate(m);      // 0xFEAA
        ObjectLoop.particles(m);     // 0xFDBA
        HeroSprite.run(m);           // 0x539E
        StatusValues.run(m);         // 0x872A
        m.write32(0x8296, m.read32(0x8286));
        m.write8(0x8270, 0xff);
        // 0x8470: the BOB display, done by the Java renderer
        if (m.read8(0x8270) != 0) {
            m.write8(0x826c, 0xff);
        }
        ObjectLife.endOfFrame(m);    // 0xDCB6
        return true;
    }

}
