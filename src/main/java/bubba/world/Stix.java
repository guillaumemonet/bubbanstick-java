package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Stix: held by Bubba, thrown, coming back or planted ({@link #phaseState}).
 */
public final class Stix extends Actor {

    public static final int ADDRESS = 0x10988;

    public Stix(GameMemory memory) {
        super(memory, ADDRESS, SIZE);
    }

    /** +$0A.w: direction 0-15, also the sprite. */
    public int direction() {
        return wordAt(0x0a);
    }

    public void direction(int v) {
        wordAt(0x0a, v);
    }

    /** +$0C.l: frames of the planted animation. */
    public int shakeScript() {
        return longAt(0x0c);
    }

    public void shakeScript(int v) {
        longAt(0x0c, v);
    }

    /** +$34.b: high byte of {@link #flightTimer}. */
    public int flightTimerByte() {
        return byteAt(0x34);
    }

    public void flightTimerByte(int v) {
        byteAt(0x34, v);
    }

    /** +$34.w: frames of flight left, or shaking. */
    public int flightTimer() {
        return wordAt(0x34);
    }

    public void flightTimer(int v) {
        wordAt(0x34, v);
    }

    /** +$44.l: object it is planted in, or speed to cancel. */
    public int target() {
        return longAt(0x44);
    }

    public void target(int v) {
        longAt(0x44, v);
    }

    /** +$9C.b: high byte of {@link #phaseState}. */
    public int phaseStateHigh() {
        return byteAt(0x9c);
    }

    public void phaseStateHigh(int v) {
        byteAt(0x9c, v);
    }

    /** +$9C.w: -2 held, 0 flying, 2 slowing, 4 coming back, 6 planted / riding, 8 bounced, $A hit, $C stuck. */
    public int phaseState() {
        return wordAt(0x9c);
    }

    public void phaseState(int v) {
        wordAt(0x9c, v);
    }

    /** +$9D.b: low byte of {@link #phaseState}. */
    public int phaseStateLow() {
        return byteAt(0x9d);
    }

    public void phaseStateLow(int v) {
        byteAt(0x9d, v);
    }
}
