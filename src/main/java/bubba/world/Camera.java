package bubba.world;

import bubba.cpu.GameMemory;

/** The camera: the window's corner, its speed, and how far Bubba can go. */
public final class Camera extends Record {

    public static final int ADDRESS = 0x108c6;

    public Camera(GameMemory memory) {
        super(memory, ADDRESS, 0x1c);
    }

    /** X of the last frame (pixels). */
    public int lastPx() {
        return wordAt(0x00);
    }

    public void lastPx(int v) {
        wordAt(0x00, v);
    }

    /** Y of the last frame (pixels). */
    public int lastPy() {
        return wordAt(0x02);
    }

    public void lastPy(int v) {
        wordAt(0x02, v);
    }

    /** {@link #x} in pixels. */
    public int px() {
        return wordAt(0x04);
    }

    public void px(int v) {
        wordAt(0x04, v);
    }

    /** Left edge of the window, 16.16. */
    public int x() {
        return longAt(0x04);
    }

    public void x(int v) {
        longAt(0x04, v);
    }

    /** {@link #y} in pixels. */
    public int py() {
        return wordAt(0x08);
    }

    public void py(int v) {
        wordAt(0x08, v);
    }

    /** Bubba's y - 144, 16.16. */
    public int y() {
        return longAt(0x08);
    }

    public void y(int v) {
        longAt(0x08, v);
    }

    /** X speed, 16.16. */
    public int vx() {
        return longAt(0x0c);
    }

    public void vx(int v) {
        longAt(0x0c, v);
    }

    /** Y move of the frame (pixels). */
    public int dy() {
        return wordAt(0x10);
    }

    public void dy(int v) {
        wordAt(0x10, v);
    }

    /** {@link #dy} and the next word. */
    public int dyLong() {
        return longAt(0x10);
    }

    public void dyLong(int v) {
        longAt(0x10, v);
    }

    /** Highest x of Bubba, 16.16. */
    public int bubbaMaxX() {
        return longAt(0x14);
    }

    public void bubbaMaxX(int v) {
        longAt(0x14, v);
    }

    /** Highest y of Bubba, 16.16. */
    public int bubbaMaxY() {
        return longAt(0x18);
    }

    public void bubbaMaxY(int v) {
        longAt(0x18, v);
    }
}
