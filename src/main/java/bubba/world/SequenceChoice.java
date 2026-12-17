package bubba.world;

import bubba.cpu.GameMemory;

/** Stage 5: the sequence of blocks chosen by the place of Bubba. */
public final class SequenceChoice extends StageRecord {

    SequenceChoice(GameMemory memory) {
        super(memory, 5, 0x12b16, 0x6);
    }

    /** Address of the last one chosen (0 = none). */
    public int chosen() {
        return longAt(0x00);
    }

    public void chosen(int v) {
        longAt(0x00, v);
    }

    /** Frames before it plays again. */
    public int pause() {
        return wordAt(0x04);
    }

    public void pause(int v) {
        wordAt(0x04, v);
    }
}
