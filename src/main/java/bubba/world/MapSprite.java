package bubba.world;

import bubba.cpu.GameMemory;

/** The map: one of its sprites. */
public final class MapSprite extends MapRecord {

    public static final int ADDRESS = 0x18d0, SIZE = 0x12;

    MapSprite(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** {@link #x} and {@link #y}. */
    public int position() {
        return longAt(0x00);
    }

    public void position(int v) {
        longAt(0x00, v);
    }

    /** X. */
    public int x() {
        return wordAt(0x00);
    }

    public void x(int v) {
        wordAt(0x00, v);
    }

    /** Y. */
    public int y() {
        return wordAt(0x02);
    }

    public void y(int v) {
        wordAt(0x02, v);
    }

    /** Height, in lines. */
    public int height() {
        return wordAt(0x04);
    }

    public void height(int v) {
        wordAt(0x04, v);
    }

    /** Negative: animated; bit 15: attached to the next one; low byte negative: on the near picture. */
    public int flags() {
        return longAt(0x06);
    }

    public void flags(int v) {
        longAt(0x06, v);
    }

    /** Its sprite data. */
    public int control1() {
        return longAt(0x0a);
    }

    public void control1(int v) {
        longAt(0x0a, v);
    }

    /** The sprite data of the attached one. */
    public int control2() {
        return longAt(0x0e);
    }

    public void control2(int v) {
        longAt(0x0e, v);
    }
}
