package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the two groups of objects shown in turn. */
public final class MapCycle extends MapRecord {

    public static final int ADDRESS = 0xf42;

    MapCycle(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** Frames before the next group. */
    public int timer() {
        return wordAt(0x00);
    }

    public void timer(int v) {
        wordAt(0x00, v);
    }

    /** Rotated at each change: its sign tells the group shown. */
    public int groups() {
        return wordAt(0x02);
    }

    public void groups(int v) {
        wordAt(0x02, v);
    }

    /** Address of the first object of the group shown. */
    public int group() {
        return longAt(0x04);
    }

    public void group(int v) {
        longAt(0x04, v);
    }

    /** Address of the first sprite animation of the group shown. */
    public int records() {
        return longAt(0x08);
    }

    public void records(int v) {
        longAt(0x08, v);
    }
}
