package bubba.world;

import bubba.cpu.GameMemory;

/** The map: places in its copper list, after the fixed colour splits. */
public final class MapSplits extends MapRecord {

    public static final int ADDRESS = 0xe56;

    MapSplits(GameMemory memory) {
        super(memory, ADDRESS, 0x14);
    }

    /** The places used: the lower list, the sprites, the colours of the last part, the lower part. */
    public static final int LIST = 1, SPRITES = 2, LAST_COLOURS = 3, LOWER = 4;

    /** The place after a fixed split. */
    public int split(int index) {
        return longAt(0x0 + 4 * index);
    }

    public void split(int index, int v) {
        longAt(0x0 + 4 * index, v);
    }
}
