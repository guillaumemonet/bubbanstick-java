package bubba.world;

import bubba.cpu.GameMemory;

/** The offset of each block's entry in the {@link BlockTable} (768 blocks at most). */
public final class BlockIndex extends Record {

    public static final int ADDRESS = 0x10b20, SIZE = 0x600;

    BlockIndex(GameMemory memory) {
        super(memory, ADDRESS, SIZE);
    }

    /** The entry of a block. */
    public int entry(int block) {
        return wordAt(2 * block);
    }

    /** The entry of a block, by twice its number. */
    public int entryAt(int offset) {
        return wordAt(offset);
    }

    public void entryAt(int offset, int v) {
        wordAt(offset, v);
    }
}
