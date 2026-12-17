package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the place of each of the 69 lines of the lower part in its copper list. */
public final class MapLines extends MapRecord {

    public static final int ADDRESS = 0x1af6;

    MapLines(GameMemory memory) {
        super(memory, ADDRESS, 0x8a);
    }

    /** Offset of a line from the start of the lower list. */
    public int line(int index) {
        return wordAt(0x0 + 2 * index);
    }

    public void line(int index, int v) {
        wordAt(0x0 + 2 * index, v);
    }
}
