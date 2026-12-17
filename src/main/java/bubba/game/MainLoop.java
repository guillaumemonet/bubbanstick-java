package bubba.game;

import bubba.cpu.GameMemory;
import bubba.world.Sensors;

/**
 * 0x3AF0: one turn of the game's main loop, in Java. The VBL waits are not part of the logic; the
 * keyboard (0x79CE) and the BOB display (0x8470) are hooks of the emulator.
 */
public final class MainLoop {

    private MainLoop() {
    }

    /** One frame; returns false when the level is over (the original goes to 0x3CF0). */
    public static boolean frame(GameMemory m) {
        m.screen.frameStart(0);
        m.clock.frames(m.clock.frames() + 1);
        m.motion.lastCameraX(m.camera.x());
        shuffleRandom(m);
        m.motion.olderX(m.motion.lastX());
        m.motion.lastX(m.bubba.x());
        m.motion.lastY(m.bubba.y());
        if (m.status.over() != 0) { // level over: a countdown
            int t = (short) (m.status.countdown() - 1);
            m.status.countdown(t);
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
            m.screen.abandoned(0xff);
            m.status.over(0xff);
            m.status.countdown(0);
            m.levelEnd.done(0);
            m.screen.bonusLevel(0);
        }
        return rest(m);
    }

    /**
     * The four words of the random generator ($10894) stirred four times (the generator itself,
     * {@link Regs#random}, steps them on demand).
     */
    private static void shuffleRandom(GameMemory m) {
        int w0 = m.random.word(0), w1 = m.random.word(1), w2 = m.random.word(2), w3 = m.random.word(3);
        for (int i = 0; i < 4; i++) {
            w1 ^= w0;
            w2 ^= w1;
            w3 ^= w2;
            w3 = ((w3 >>> 1) | (w3 << 15)) & 0xffff;
            w0 ^= w3;
            w2 = (w2 + w0) & 0xffff;
            w1 = (w1 - w3) & 0xffff;
        }
        m.random.word(0, w0);
        m.random.word(1, w1);
        m.random.word(2, w2);
        m.random.word(3, w3);
    }

    /** 0x79CE: the next key of the keyboard buffer $7EE4 (8 bytes, read index $7EE2, write $7EE0), -1 if none. */
    static int readKey(GameMemory m) {
        int r = m.keyboard.readIndex();
        if (r == m.keyboard.writeIndex()) {
            return -1;
        }
        int key = m.keyboard.key(r);
        m.keyboard.readIndex((r + 1) & 7);
        return key;
    }

    /** Keys as the keyboard interrupt (0x799E) stores them: the raw code inverted. */
    public static final int KEY_P = 0xe6, KEY_ESC = 0xba;

    /** True while the game waits in its pause loop (0x3B9C). */
    public static boolean paused(GameMemory m) {
        return m.screen.paused() != 0;
    }

    /** 0x3B9C: the pause starts; the loop waits for a key ({@link #turn(GameMemory)}). */
    private static void pause(GameMemory m) {
        m.screen.drawn(0);
        m.screen.paused(0xff);
        m.screen.waiting(0);
    }

    /**
     * One turn of the pause loop (0x3BAE): nothing moves until a key is read; then the frame
     * goes on where the pause stopped it (0x3BC0). Returns false when the level is over.
     */
    public static boolean turn(GameMemory m) {
        m.screen.drawn(0);
        m.screen.waiting(0);
        if (readKey(m) < 0) {
            return true;
        }
        m.screen.paused(0);
        m.screen.keyWanted(0);
        return rest(m);
    }

    /** 0x3BC0: the rest of the frame (objects, hero, camera, display lists). */
    private static boolean rest(GameMemory m) {
        BlockAnims.run(m);           // 0xC6B4
        ObjectLoop.update(m);        // 0xDEE0
        Sensors sensors = m.sensors;
        if (m.bubba.holdsStix() == 0) {
            sensors.kindsLow(sensors.kindsLow() & ~(Sensors.STIX | Sensors.STIX_BOX));
            StixPort.run(m);         // 0xBEA8
        } else {
            sensors.kindsLow(sensors.kindsLow() & ~Sensors.STIX_BOX);
        }
        BigObjects.update(m);        // 0xF04E
        sensors.kindsLow((sensors.kindsLow() & (Sensors.STIX | Sensors.STIX_BOX))
                | Sensors.BUBBA | Sensors.BIG_OBJECTS | Sensors.OBJECTS);
        if (m.status.dead() != 0 || m.heroState.state() == 0x32) {
            sensors.kindsLow(sensors.kindsLow() & ~Sensors.BUBBA);
        }
        SolidObjects.run(m);         // 0xF9A2
        if (m.bubba.holdsStix() != 0) {
            sensors.kindsLow(sensors.kindsLow() & ~Sensors.STIX);
        }
        HeroStates.frame(m);         // 0x9EFA
        HeroPhysics.move(m);         // 0xD042
        m.write16(0x61b62, (m.motion.attributesHigh() & 4) != 0 ? 0 : 0x24); // chip hunk +$1B62 (copper list)
        bubba.world.Bubba h = m.bubba;
        int state = h.contacts();
        if ((state & 1) != 0 || h.px() != h.lastPx()) {
            h.lastContacts(state);
            h.wallFacing(h.facingLeft());
            h.wallPy(h.py());
        }
        if (h.walking() != 0 && h.vx() == 0) {
            h.running(0);
            HeroStates.epilogue(m, 0); // 0x9FD8, sub-state 0
        }
        HeroContacts.contacts(m);    // 0xF5F6
        CameraPorts.camera(m);       // 0x4A3A
        CameraPorts.scroll(m);       // 0x4BFC
        BlockAnims.phase(m);         // 0x51D4
        ObjectLife.activate(m);      // 0xFEAA
        ObjectLoop.particles(m);     // 0xFDBA
        HeroSprite.run(m);           // 0x539E
        StatusValues.run(m);         // 0x872A
        m.screen.shown(m.screen.screen2());
        m.screen.drawn(0xff);
        // 0x8470: the BOB display, done by the Java renderer
        if (m.screen.drawn() != 0) {
            m.screen.waiting(0xff);
        }
        ObjectLife.endOfFrame(m);    // 0xDCB6
        return true;
    }

}
