package bubba.world;

import bubba.cpu.GameMemory;

/** Where the map of the level is. */
public final class MapTables extends Record {

    public static final int ADDRESS = 0x10888;

    public MapTables(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** The map: for each cell, the offset of its block in {@link #blocks}. */
    public int cells() {
        return longAt(0x00);
    }

    public void cells(int v) {
        longAt(0x00, v);
    }

    /** Pictures of the blocks. */
    public int graphics() {
        return longAt(0x04);
    }

    public void graphics(int v) {
        longAt(0x04, v);
    }

    /** The blocks: attributes, then pictures. */
    public int blocks() {
        return longAt(0x08);
    }

    public void blocks(int v) {
        longAt(0x08, v);
    }
}
