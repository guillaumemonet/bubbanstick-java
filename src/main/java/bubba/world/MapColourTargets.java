package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the places of the colour changes in the copper list. */
public final class MapColourTargets extends MapRecord {

    public static final int ADDRESS = 0x1808;

    MapColourTargets(GameMemory memory) {
        super(memory, ADDRESS, 0x10);
    }

    /** Place of a colour change. */
    public int target(int index) {
        return longAt(0x0 + 4 * index);
    }

    public void target(int index, int v) {
        longAt(0x0 + 4 * index, v);
    }
}
