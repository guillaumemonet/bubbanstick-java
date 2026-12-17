package bubba.world;

import bubba.cpu.GameMemory;

/** Changes asked to the status bar, death, end of the level, teleport. */
public final class Status extends Record {

    public static final int ADDRESS = 0x10ab0;

    public Status(GameMemory memory) {
        super(memory, ADDRESS, 0x22);
    }

    /** Points to add: 3 bytes of 2 digits. */
    public int points() {
        return longAt(0x00);
    }

    public void points(int v) {
        longAt(0x00, v);
    }

    /** Lives to add. */
    public int livesChange() {
        return wordAt(0x04);
    }

    public void livesChange(int v) {
        wordAt(0x04, v);
    }

    /** Energy to add at each step. */
    public int energyChange() {
        return wordAt(0x06);
    }

    public void energyChange(int v) {
        wordAt(0x06, v);
    }

    /** {@link #energyChange} and {@link #energySteps}. */
    public int energyChangeLong() {
        return longAt(0x06);
    }

    public void energyChangeLong(int v) {
        longAt(0x06, v);
    }

    /** Steps left. */
    public int energySteps() {
        return wordAt(0x08);
    }

    public void energySteps(int v) {
        wordAt(0x08, v);
    }

    /** $FF: Bubba is dying, nothing hurts him any more. */
    public int dead() {
        return byteAt(0x0a);
    }

    public void dead(int v) {
        byteAt(0x0a, v);
    }

    /** {@link #dead}, {@link #lastLife}, {@link #over} and the next byte. */
    public int deadLong() {
        return longAt(0x0a);
    }

    public void deadLong(int v) {
        longAt(0x0a, v);
    }

    /** $FF: that was the last life. */
    public int lastLife() {
        return byteAt(0x0b);
    }

    public void lastLife(int v) {
        byteAt(0x0b, v);
    }

    /** $FF: the level is over. */
    public int over() {
        return byteAt(0x0c);
    }

    public void over(int v) {
        byteAt(0x0c, v);
    }

    /** High digits of the points of an object. */
    public int pointsHigh() {
        return byteAt(0x0d);
    }

    public void pointsHigh(int v) {
        byteAt(0x0d, v);
    }

    /** Frames before the air goes down. */
    public int airDelay() {
        return wordAt(0x0e);
    }

    public void airDelay(int v) {
        wordAt(0x0e, v);
    }

    /** Air left: lines, then 1/256. */
    public int air() {
        return wordAt(0x10);
    }

    public void air(int v) {
        wordAt(0x10, v);
    }

    /** Lines of the gauge. */
    public int airLines() {
        return byteAt(0x10);
    }

    public void airLines(int v) {
        byteAt(0x10, v);
    }

    /** Low byte of {@link #air}. */
    public int airFraction() {
        return byteAt(0x11);
    }

    public void airFraction(int v) {
        byteAt(0x11, v);
    }

    /** Frames before the face goes back to normal. */
    public int faceTime() {
        return wordAt(0x12);
    }

    public void faceTime(int v) {
        wordAt(0x12, v);
    }

    /** Frames before the end of the level. */
    public int countdown() {
        return wordAt(0x14);
    }

    public void countdown(int v) {
        wordAt(0x14, v);
    }

    /** Face shown. */
    public int faceShown() {
        return wordAt(0x16);
    }

    public void faceShown(int v) {
        wordAt(0x16, v);
    }

    /** {@link #faceShown} and {@link #face}. */
    public int faceShownLong() {
        return longAt(0x16);
    }

    public void faceShownLong(int v) {
        longAt(0x16, v);
    }

    /** Face to show. */
    public int face() {
        return wordAt(0x18);
    }

    public void face(int v) {
        wordAt(0x18, v);
    }

    /** $FF: a teleport starts. */
    public int teleport() {
        return byteAt(0x1a);
    }

    public void teleport(int v) {
        byteAt(0x1a, v);
    }

    /** Kind of teleport (3 = the end of the level). */
    public int teleportKind() {
        return byteAt(0x1b);
    }

    public void teleportKind(int v) {
        byteAt(0x1b, v);
    }

    /** Bubba is hidden by the teleport. */
    public int teleportHidden() {
        return byteAt(0x1c);
    }

    public void teleportHidden(int v) {
        byteAt(0x1c, v);
    }

    /** Not 0: the teleport does not wait. */
    public int teleportHeld() {
        return byteAt(0x1d);
    }

    public void teleportHeld(int v) {
        byteAt(0x1d, v);
    }

    /** Destination x. */
    public int teleportX() {
        return wordAt(0x1e);
    }

    public void teleportX(int v) {
        wordAt(0x1e, v);
    }

    /** Destination y. */
    public int teleportY() {
        return wordAt(0x20);
    }

    public void teleportY(int v) {
        wordAt(0x20, v);
    }

    /** Two digits of the points to add (0 = the highest ones). */
    public int pointsDigits(int index) {
        return byteAt(index);
    }

    public void pointsDigits(int index, int v) {
        byteAt(index, v);
    }
}
