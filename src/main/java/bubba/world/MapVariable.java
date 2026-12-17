package bubba.world;

import bubba.cpu.GameMemory;

/** A single value of the map's state: a word or a long. */
public final class MapVariable extends MapRecord {

    MapVariable(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    public int get() {
        return size() == 2 ? wordAt(0) : longAt(0);
    }

    public void set(int v) {
        if (size() == 2) {
            wordAt(0, v);
        } else {
            longAt(0, v);
        }
    }
}
