package bubba.world;

import bubba.cpu.GameMemory;

/**
 * The blocks of the level, by the offset of their entry: the attribute word, the addresses of
 * the pictures of the block animation's columns, and for a slope the height of each of its 16
 * columns (15 - height). Offsets outside of the table read the game memory there, as the
 * original does.
 */
public final class BlockTable extends Record {

    public static final int ADDRESS = 0x9a000, SIZE = 0xa000;
    /** Offset of the slope's heights in an entry (after 16 pictures). */
    private static final int PROFILE = 0x42;

    BlockTable(GameMemory memory) {
        super(memory, ADDRESS, SIZE);
    }

    /** The map screen unpacks its pictures over it. */
    @Override
    public boolean inUse() {
        return !memory.mapWork.shown();
    }

    /** The attributes of the block of an entry: 1 wall, 2 ground, 4 special, 8 slope, $10 top... */
    public int attributes(int entry) {
        return wordAt(entry);
    }

    public void attributes(int entry, int v) {
        wordAt(entry, v);
    }

    /** The low byte of {@link #attributes}. */
    public int attributesLow(int entry) {
        return byteAt(entry + 1);
    }

    /** The address of a picture: {@code offset} = an entry + 2 + 4 * the column of the animation. */
    public int picture(int offset) {
        return longAt(offset);
    }

    public void picture(int offset, int v) {
        longAt(offset, v);
    }

    /** A slope: 15 - its height at a column, {@code offset} = an entry + the column (0-15). */
    public int profile(int offset) {
        return byteAt(offset + PROFILE);
    }

    public void profile(int offset, int v) {
        byteAt(offset + PROFILE, v);
    }
}
