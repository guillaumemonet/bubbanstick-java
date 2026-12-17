package bubba.world;

import bubba.cpu.GameMemory;

/** How far the camera can go in the level, the offsets of a shaken screen, and Bubba's. */
public final class CameraLimits extends Record {

    public static final int ADDRESS = 0x108fa;

    public CameraLimits(GameMemory memory) {
        super(memory, ADDRESS, 0x16);
    }

    /** Lowest camera x, 16.16. */
    public int minX() {
        return longAt(0x00);
    }

    public void minX(int v) {
        longAt(0x00, v);
    }

    /** {@link #minX} in pixels. */
    public int minPx() {
        return wordAt(0x00);
    }

    public void minPx(int v) {
        wordAt(0x00, v);
    }

    /** Lowest camera y, 16.16. */
    public int minY() {
        return longAt(0x04);
    }

    public void minY(int v) {
        longAt(0x04, v);
    }

    /** Highest camera x, 16.16. */
    public int maxX() {
        return longAt(0x08);
    }

    public void maxX(int v) {
        longAt(0x08, v);
    }

    /** Highest camera y, 16.16. */
    public int maxY() {
        return longAt(0x0c);
    }

    public void maxY(int v) {
        longAt(0x0c, v);
    }

    /** X offset of the shaken screen (pixels). */
    public int shakeX() {
        return wordAt(0x10);
    }

    public void shakeX(int v) {
        wordAt(0x10, v);
    }

    /** Both offsets. */
    public int shake() {
        return longAt(0x10);
    }

    public void shake(int v) {
        longAt(0x10, v);
    }

    /** Y offset of the shaken screen (pixels). */
    public int shakeY() {
        return wordAt(0x12);
    }

    public void shakeY(int v) {
        wordAt(0x12, v);
    }

    /** Y offset of Bubba's picture (pixels). */
    public int bubbaY() {
        return wordAt(0x14);
    }

    public void bubbaY(int v) {
        wordAt(0x14, v);
    }
}
