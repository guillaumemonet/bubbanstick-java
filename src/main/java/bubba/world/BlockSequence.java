package bubba.world;

import bubba.cpu.GameMemory;

/** Stage 5: the sequence of blocks that plays. */
public final class BlockSequence extends StageRecord {

    BlockSequence(GameMemory memory) {
        super(memory, 5, 0x12ba0, 0x6);
    }

    /** Position in its script (0 = none). */
    public int script() {
        return longAt(0x00);
    }

    public void script(int v) {
        longAt(0x00, v);
    }

    /** Frames before the next step. */
    public int delay() {
        return byteAt(0x04);
    }

    public void delay(int v) {
        byteAt(0x04, v);
    }

    /** {@link #delay} and the next byte. */
    public int delayWord() {
        return wordAt(0x04);
    }

    public void delayWord(int v) {
        wordAt(0x04, v);
    }
}
