package bubba.world;

import bubba.cpu.GameMemory;

/** The palette fade in progress. */
public final class Fade extends Record {

    public static final int ADDRESS = 0x42a2;

    public Fade(GameMemory memory) {
        super(memory, ADDRESS, 0x12);
    }

    /** Address of the list of colours. */
    public int list() {
        return longAt(0x00);
    }

    public void list(int v) {
        longAt(0x00, v);
    }

    /** Components still moving. */
    public int mask() {
        return longAt(0x04);
    }

    public void mask(int v) {
        longAt(0x04, v);
    }

    /** The high word of {@link #mask}. */
    public int mask16() {
        return wordAt(0x04);
    }

    public void mask16(int v) {
        wordAt(0x04, v);
    }

    /** Steps left (0 = no fade). */
    public int steps() {
        return wordAt(0x06);
    }

    public void steps(int v) {
        wordAt(0x06, v);
    }

    /** Colour to reach. */
    public int target() {
        return wordAt(0x08);
    }

    public void target(int v) {
        wordAt(0x08, v);
    }

    /** Which fade runs (address of its original routine). */
    public int routine() {
        return longAt(0x0a);
    }

    public void routine(int v) {
        longAt(0x0a, v);
    }

    /** Colours to reach, one by one. */
    public int table() {
        return longAt(0x0e);
    }

    public void table(int v) {
        longAt(0x0e, v);
    }
}
