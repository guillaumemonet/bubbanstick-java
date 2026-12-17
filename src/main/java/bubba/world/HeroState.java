package bubba.world;

import bubba.cpu.GameMemory;

/** Bubba's state machine, and the joystick played by a script. */
public final class HeroState extends Record {

    public static final int ADDRESS = 0xbda0;

    public HeroState(GameMemory memory) {
        super(memory, ADDRESS, 0x6);
    }

    /** $FF when the scripted joystick has just ended. */
    public int scriptEnded() {
        return byteAt(0x00);
    }

    public void scriptEnded(int v) {
        byteAt(0x00, v);
    }

    /** Joystick byte played. */
    public int scriptJoystick() {
        return byteAt(0x01);
    }

    public void scriptJoystick(int v) {
        byteAt(0x01, v);
    }

    /** Frames left of the scripted joystick. */
    public int scriptTime() {
        return wordAt(0x02);
    }

    public void scriptTime(int v) {
        wordAt(0x02, v);
    }

    /** State (an even number, 0-$36). */
    public int state() {
        return wordAt(0x04);
    }

    public void state(int v) {
        wordAt(0x04, v);
    }
}
