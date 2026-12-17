package bubba.world;

import bubba.cpu.GameMemory;

/** Where Bubba starts again. */
public final class CheckPoint extends Record {

    public static final int ADDRESS = 0x108ee;

    public CheckPoint(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** X, 16.16. */
    public int x() {
        return longAt(0x00);
    }

    public void x(int v) {
        longAt(0x00, v);
    }

    /** Y, 16.16. */
    public int y() {
        return longAt(0x04);
    }

    public void y(int v) {
        longAt(0x04, v);
    }

    /** Cleared at the start of the level. */
    public int used() {
        return byteAt(0x08);
    }

    public void used(int v) {
        byteAt(0x08, v);
    }

    /** Water level to restore. */
    public int waterLevel() {
        return wordAt(0x0a);
    }

    public void waterLevel(int v) {
        wordAt(0x0a, v);
    }
}
