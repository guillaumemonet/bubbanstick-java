package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the next free place of each sprite channel in the sprite buffers. */
public final class MapChannels extends MapRecord {

    public static final int ADDRESS = 0x14a0;

    MapChannels(GameMemory memory) {
        super(memory, ADDRESS, 0x10);
    }

    /** Offset of the next free place of a channel. */
    public int channel(int index) {
        return wordAt(0x0 + 2 * index);
    }

    public void channel(int index, int v) {
        wordAt(0x0 + 2 * index, v);
    }
}
