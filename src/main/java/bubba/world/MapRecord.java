package bubba.world;

import bubba.cpu.GameMemory;

/**
 * State of the map shown before each stage. During the stages, Bubba's sprite is drawn over
 * these addresses (its buffer pointer $8442 is 0 in this memory).
 */
public abstract class MapRecord extends Record {

    MapRecord(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** True while the map is shown. */
    @Override
    public final boolean inUse() {
        return memory.mapWork.shown();
    }
}
