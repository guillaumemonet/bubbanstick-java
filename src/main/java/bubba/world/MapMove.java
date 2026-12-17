package bubba.world;

import bubba.cpu.GameMemory;

/** The map: a move of one of its sprites. */
public final class MapMove extends MapRecord {

    public static final int ADDRESS = 0x1a80, SIZE = 0xc;

    MapMove(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** Steps left. */
    public int frames() {
        return wordAt(0x00);
    }

    public void frames(int v) {
        wordAt(0x00, v);
    }

    /** Address of the sprite moved. */
    public int target() {
        return longAt(0x02);
    }

    public void target(int v) {
        longAt(0x02, v);
    }

    /** Its script: dx, dy, delay. */
    public int script() {
        return longAt(0x06);
    }

    public void script(int v) {
        longAt(0x06, v);
    }

    /** The next step. */
    public int step() {
        return byteAt(0x0a);
    }

    public void step(int v) {
        byteAt(0x0a, v);
    }

    /** Frames before the next step. */
    public int delay() {
        return byteAt(0x0b);
    }

    public void delay(int v) {
        byteAt(0x0b, v);
    }
}
