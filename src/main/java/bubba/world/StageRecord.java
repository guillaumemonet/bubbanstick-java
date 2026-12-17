package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Variables of a single stage. In the other stages their addresses hold scripts and tables of
 * the level, read through the game memory.
 */
public abstract class StageRecord extends Record {

    /** The stage, 1-5. */
    private final int stage;

    StageRecord(GameMemory memory, int stage, int address, int size) {
        super(memory, address, size);
        this.stage = stage;
    }

    /** True when the record holds the variables of the stage being played. */
    @Override
    public final boolean inUse() {
        return memory.stage.get() == stage - 1;
    }
}
