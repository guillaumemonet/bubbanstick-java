package bubba.world;

import bubba.cpu.GameMemory;

/** The map: its scroll (positions in pixels in the high words). */
public final class MapScroll extends MapRecord {

    public static final int ADDRESS = 0x4d4;

    MapScroll(GameMemory memory) {
        super(memory, ADDRESS, 0x1e);
    }

    /** Position of the far picture. */
    public int position() {
        return longAt(0x00);
    }

    public void position(int v) {
        longAt(0x00, v);
    }

    /** Speed. */
    public int speed() {
        return longAt(0x04);
    }

    public void speed(int v) {
        longAt(0x04, v);
    }

    /** Added to the speed, or taken from it after the slowing point. */
    public int acceleration() {
        return longAt(0x08);
    }

    public void acceleration(int v) {
        longAt(0x08, v);
    }

    /** Highest speed. */
    public int maxSpeed() {
        return longAt(0x0c);
    }

    public void maxSpeed(int v) {
        longAt(0x0c, v);
    }

    /** Position where it stops. */
    public int target() {
        return longAt(0x10);
    }

    public void target(int v) {
        longAt(0x10, v);
    }

    /** Position from where it slows down. */
    public int slowAt() {
        return longAt(0x14);
    }

    public void slowAt(int v) {
        longAt(0x14, v);
    }

    /** Position of the near picture (6 times as fast). */
    public int nearScroll() {
        return wordAt(0x18);
    }

    public void nearScroll(int v) {
        wordAt(0x18, v);
    }

    /** Position at the last 16-pixel column crossed. */
    public int lastColumn() {
        return wordAt(0x1a);
    }

    public void lastColumn(int v) {
        wordAt(0x1a, v);
    }

    /** Position of the stage about to start. */
    public int stageTarget() {
        return wordAt(0x1c);
    }

    public void stageTarget(int v) {
        wordAt(0x1c, v);
    }
}
