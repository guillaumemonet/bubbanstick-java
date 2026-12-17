package bubba.world;

import bubba.cpu.GameMemory;

/**
 * The map of the level: one word per cell, the offset of its block's entry in the
 * {@link BlockTable}, row by row. Stage 2 has two parts, {@code map.cells()} pointing at the one
 * in use. The game finds cells by their address; an address outside of the map reads the
 * game memory there, as the original does.
 */
public final class LevelMap extends Record {

    public static final int ADDRESS = 0xa6000, SIZE = 0xa002;

    LevelMap(GameMemory memory) {
        super(memory, ADDRESS, SIZE);
    }

    /** The map screen unpacks its pictures over it. */
    @Override
    public boolean inUse() {
        return !memory.mapWork.shown();
    }

    /** The cell at an address: the offset of its block's entry. */
    public int cellAt(int address) {
        return wordAt(address - ADDRESS);
    }

    public void cellAt(int address, int v) {
        wordAt(address - ADDRESS, v);
    }
}
