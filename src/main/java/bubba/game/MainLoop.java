package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

/**
 * 0x3AF0: one turn of the game's main loop, in Java. The VBL waits are not part of the logic; the
 * keyboard (0x79CE) and the BOB display (0x8470) are hooks of the emulator.
 */
public final class MainLoop {

    private MainLoop() {
    }

    /** One frame; returns false when the level is over (the original goes to 0x3CF0). */
    public static boolean frame(M68k c) {
        GameMemory m = c.mem;
        m.write8(0x827c, 0);
        m.write16(0x10b0a, m.read16(0x10b0a) + 1);
        m.write32(0xcae6, m.read32(0x108ca));
        shuffleRandom(m);
        m.write32(0xcae2, m.read32(0xcada));
        m.write32(0xcada, m.read32(0x10912));
        m.write32(0xcade, m.read32(0x10916));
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
        int key = nextKey(c);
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
        return rest(c);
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

    /** The next key of the keyboard buffer (0x79CE), -1 if none. */
    private static int nextKey(M68k c) {
        Calls.plain(c, 0x79ce);
        return c.z ? -1 : c.d[0] & 0xff;
    }

    /** Keys as the keyboard interrupt (0x799E) stores them: the raw code inverted. */
    public static final int KEY_P = 0xe6, KEY_ESC = 0xba;

    /** True while the game waits in its pause loop (0x3B9C). */
    public static boolean paused(GameMemory m) {
        return m.read8(0x826b) != 0;
    }

    /** 0x3B9C: the pause starts; the loop waits for a key ({@link #paused(M68k)}). */
    private static void pause(GameMemory m) {
        m.write8(0x8270, 0);
        m.write8(0x826b, 0xff);
        m.write8(0x826c, 0);
    }

    /**
     * One turn of the pause loop (0x3BAE): nothing moves until a key is read; then the frame
     * goes on where the pause stopped it (0x3BC0). Returns false when the level is over.
     */
    public static boolean paused(M68k c) {
        GameMemory m = c.mem;
        m.write8(0x8270, 0);
        m.write8(0x826c, 0);
        if (nextKey(c) < 0) {
            return true;
        }
        m.write8(0x826b, 0);
        m.write8(0x827e, 0);
        return rest(c);
    }

    /** 0x3BC0: the rest of the frame (objects, hero, camera, display lists). */
    private static boolean rest(M68k c) {
        GameMemory m = c.mem;
        Calls.plain(c, 0xc6b4);
        Calls.plain(c, 0xdee0);
        int flags = 0x1750b;
        if (m.read8(0x10966) == 0) {
            m.write8(flags, m.read8(flags) & 0xf9);
            Calls.plain(c, 0xbea8);
        } else {
            m.write8(flags, m.read8(flags) & 0xfb);
        }
        Calls.plain(c, 0xf04e);
        m.write8(flags, (m.read8(flags) & 6) | 0x19);
        if (m.read8(0x10aba) != 0 || m.read16(0xbda4) == 0x32) {
            m.write8(flags, m.read8(flags) & ~1);
        }
        Calls.plain(c, 0xf9a2);
        if (m.read8(0x10966) != 0) {
            m.write8(flags, m.read8(flags) & 0xfd);
        }
        Calls.plain(c, 0x9efa);
        Calls.plain(c, 0xd042);
        m.write16(0x61b62, (m.read8(0xcac8) & 4) != 0 ? 0 : 0x24); // chip hunk +$1B62 (copper list)
        int h = HERO;
        int state = m.read16(h + 0x66);
        if ((state & 1) != 0 || m.read16(h + 2) != m.read16(h + 0x20)) {
            m.write16(h + 0x68, state);
            m.write8(h + 0x65, m.read8(h + 0x55));
            m.write16(h + 0x6a, m.read16(h + 6));
        }
        if (m.read8(h + 0x6c) != 0 && m.read32(h + 0x28) == 0) {
            m.write8(h + 0x57, 0);
            HeroStates.epilogue(m, h, HeroHandlers.STATE, 0); // 0x9FD8, sub-state 0
        }
        for (int routine : new int[]{0xf5f6, 0x4a3a, 0x4bfc, 0x51d4, 0xfeaa, 0xfdba, 0x539e, 0x872a}) {
            Calls.plain(c, routine);
        }
        m.write32(0x8296, m.read32(0x8286));
        m.write8(0x8270, 0xff);
        Calls.plain(c, 0x8470);
        if (m.read8(0x8270) != 0) {
            m.write8(0x826c, 0xff);
        }
        Calls.plain(c, 0xdcb6);
        return true;
    }

    private static final int HERO = 0x10910;
}
