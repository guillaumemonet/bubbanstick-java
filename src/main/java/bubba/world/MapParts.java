package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the addresses of the 16 parts of its unpacked data. */
public final class MapParts extends MapRecord {

    public static final int ADDRESS = 0x4f2;

    MapParts(GameMemory memory) {
        super(memory, ADDRESS, 0x40);
    }

    /**
     * The parts used: scripts, colours, images (and their end), sprite frames, arrow, lower
     * picture, sprite buffers.
     */
    public static final int SCRIPTS = 0, COLOURS = 1, IMAGES = 2, IMAGES_END = 5, SPRITE_FRAMES = 7, ARROW = 11,
            LOWER = 14, SPRITE_BUFFERS = 15;

    /** The address of a part. */
    public int part(int index) {
        return longAt(0x0 + 4 * index);
    }

    public void part(int index, int v) {
        longAt(0x0 + 4 * index, v);
    }
}
