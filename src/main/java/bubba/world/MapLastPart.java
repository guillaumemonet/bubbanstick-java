package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the last part, after stage 4. */
public final class MapLastPart extends MapRecord {

    public static final int ADDRESS = 0x1212;

    MapLastPart(GameMemory memory) {
        super(memory, ADDRESS, 0x6);
    }

    /** $FF once its colours are set. */
    public int coloursSet() {
        return byteAt(0x00);
    }

    public void coloursSet(int v) {
        byteAt(0x00, v);
    }

    /** Place of its sprites in the copper list. */
    public int copper() {
        return longAt(0x02);
    }

    public void copper(int v) {
        longAt(0x02, v);
    }
}
