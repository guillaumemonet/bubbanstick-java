package bubba.world;

import bubba.cpu.GameMemory;

/** The level: size, water, animated blocks. */
public final class LevelState extends Record {

    public static final int ADDRESS = 0x10a42;

    public LevelState(GameMemory memory) {
        super(memory, ADDRESS, 0x26);
    }

    /** Part of the level. */
    public int section() {
        return wordAt(0x00);
    }

    public void section(int v) {
        wordAt(0x00, v);
    }

    /** High byte of {@link #section}. */
    public int sectionHigh() {
        return byteAt(0x00);
    }

    public void sectionHigh(int v) {
        byteAt(0x00, v);
    }

    /** Low byte of {@link #section}. */
    public int sectionLow() {
        return byteAt(0x01);
    }

    public void sectionLow(int v) {
        byteAt(0x01, v);
    }

    /** Height in blocks. */
    public int rows() {
        return wordAt(0x04);
    }

    public void rows(int v) {
        wordAt(0x04, v);
    }

    /** Bytes of a map row. */
    public int rowBytes() {
        return wordAt(0x06);
    }

    public void rowBytes(int v) {
        wordAt(0x06, v);
    }

    /** {@link #width} and {@link #height}. */
    public int dimensions() {
        return longAt(0x08);
    }

    public void dimensions(int v) {
        longAt(0x08, v);
    }

    /** Width in blocks. */
    public int width() {
        return wordAt(0x08);
    }

    public void width(int v) {
        wordAt(0x08, v);
    }

    /** Height in blocks. */
    public int height() {
        return wordAt(0x0a);
    }

    public void height(int v) {
        wordAt(0x0a, v);
    }

    /** Cells of the map. */
    public int cellCount() {
        return wordAt(0x0c);
    }

    public void cellCount(int v) {
        wordAt(0x0c, v);
    }

    /** Water level, 16.16 (y; negative: no water). */
    public int water() {
        return longAt(0x0e);
    }

    public void water(int v) {
        longAt(0x0e, v);
    }

    /** {@link #water} in pixels. */
    public int waterPy() {
        return wordAt(0x0e);
    }

    public void waterPy(int v) {
        wordAt(0x0e, v);
    }

    /** Level the water goes to, 16.16. */
    public int waterGoal() {
        return longAt(0x12);
    }

    public void waterGoal(int v) {
        longAt(0x12, v);
    }

    /** {@link #waterGoal} in pixels. */
    public int waterGoalPy() {
        return wordAt(0x12);
    }

    public void waterGoalPy(int v) {
        wordAt(0x12, v);
    }

    /** Speed of the water, 16.16. */
    public int waterSpeed() {
        return longAt(0x16);
    }

    public void waterSpeed(int v) {
        longAt(0x16, v);
    }

    /** {@link #waterSpeed} in pixels. */
    public int waterSpeedPx() {
        return wordAt(0x16);
    }

    public void waterSpeedPx(int v) {
        wordAt(0x16, v);
    }

    /** 1 when it goes down, -1 when it goes up. */
    public int waterMove() {
        return byteAt(0x1a);
    }

    public void waterMove(int v) {
        byteAt(0x1a, v);
    }

    /** {@link #waterMove} and {@link #wavePhase}. */
    public int waterMoveWord() {
        return wordAt(0x1a);
    }

    public void waterMoveWord(int v) {
        wordAt(0x1a, v);
    }

    /** Phase of the waves. */
    public int wavePhase() {
        return byteAt(0x1b);
    }

    public void wavePhase(int v) {
        byteAt(0x1b, v);
    }

    /** Line of the surface, 16.16. */
    public int surface() {
        return longAt(0x1c);
    }

    public void surface(int v) {
        longAt(0x1c, v);
    }

    /** Line of the surface with the waves (pixels). */
    public int surfacePy() {
        return wordAt(0x1c);
    }

    public void surfacePy(int v) {
        wordAt(0x1c, v);
    }

    /** {@link #blockRange} and {@link #blockStep}. */
    public int blockFrames() {
        return longAt(0x1e);
    }

    public void blockFrames(int v) {
        longAt(0x1e, v);
    }

    /** Length of the animation of the blocks. */
    public int blockRange() {
        return wordAt(0x1e);
    }

    public void blockRange(int v) {
        wordAt(0x1e, v);
    }

    /** Its step. */
    public int blockStep() {
        return wordAt(0x20);
    }

    public void blockStep(int v) {
        wordAt(0x20, v);
    }

    /** Its position. */
    public int blockPhase() {
        return wordAt(0x22);
    }

    public void blockPhase(int v) {
        wordAt(0x22, v);
    }

    /** $FF once the protection was checked. */
    public int checked() {
        return byteAt(0x24);
    }

    public void checked(int v) {
        byteAt(0x24, v);
    }

    /** Side Bubba is pushed to. */
    public int push() {
        return byteAt(0x25);
    }

    public void push(int v) {
        byteAt(0x25, v);
    }
}
