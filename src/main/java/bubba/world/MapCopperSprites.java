package bubba.world;

import bubba.cpu.GameMemory;

/** The map: two sprites whose control words go to the copper list. */
public final class MapCopperSprites extends MapRecord {

    public static final int ADDRESS = 0x1050;

    MapCopperSprites(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** The first sprite. */
    public int sprite1() {
        return longAt(0x00);
    }

    public void sprite1(int v) {
        longAt(0x00, v);
    }

    /** The second sprite. */
    public int sprite2() {
        return longAt(0x04);
    }

    public void sprite2(int v) {
        longAt(0x04, v);
    }

    /** Place of their control words in the copper list. */
    public int copper() {
        return longAt(0x08);
    }

    public void copper(int v) {
        longAt(0x08, v);
    }
}
