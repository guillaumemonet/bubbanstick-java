package bubba.world;

import bubba.cpu.GameMemory;

/** The variables of stage 3. */
public final class Stage3 extends StageRecord {

    Stage3(GameMemory memory) {
        super(memory, 3, 0x12e90, 0x18);
    }

    /** {@link #shakeStep} and {@link #shakeSide}. */
    public int shakes() {
        return longAt(0x00);
    }

    public void shakes(int v) {
        longAt(0x00, v);
    }

    /** Step of the shaking of the screen. */
    public int shakeStep() {
        return wordAt(0x00);
    }

    public void shakeStep(int v) {
        wordAt(0x00, v);
    }

    /** $FFFF and 0 in turn: the screen one line down or not. */
    public int shakeSide() {
        return wordAt(0x02);
    }

    public void shakeSide(int v) {
        wordAt(0x02, v);
    }

    /** How the screen shakes (0 = not). */
    public int shaking() {
        return byteAt(0x04);
    }

    public void shaking(int v) {
        byteAt(0x04, v);
    }

    /** The last of the switches. */
    public int lastSwitch() {
        return byteAt(0x0d);
    }

    public void lastSwitch(int v) {
        byteAt(0x0d, v);
    }

    /** 0 and $FF in turn. */
    public int flip() {
        return byteAt(0x0e);
    }

    public void flip(int v) {
        byteAt(0x0e, v);
    }

    /** What happens once Bubba is pulled. */
    public int pullKind() {
        return byteAt(0x10);
    }

    public void pullKind(int v) {
        byteAt(0x10, v);
    }

    /** Not 0: the lift is called. */
    public int liftCalled() {
        return byteAt(0x12);
    }

    public void liftCalled(int v) {
        byteAt(0x12, v);
    }

    /** Not 0: the lift is there. */
    public int liftReady() {
        return byteAt(0x13);
    }

    public void liftReady(int v) {
        byteAt(0x13, v);
    }

    /** Period of the sound of the shaking (0 = no sound). */
    public int rumble() {
        return wordAt(0x16);
    }

    public void rumble(int v) {
        wordAt(0x16, v);
    }

    /** A switch, 0-8. */
    public int switchAt(int index) {
        return byteAt(0x05 + index);
    }

    public void switchAt(int index, int v) {
        byteAt(0x05 + index, v);
    }
}
