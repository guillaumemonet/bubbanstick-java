package bubba.world;

import bubba.cpu.GameMemory;

/** Stage 4: the small random moves. */
public final class Wander extends StageRecord {

    Wander(GameMemory memory) {
        super(memory, 4, 0x12f8c, 0x2);
    }

    /** Moves done. */
    public int count() {
        return byteAt(0x00);
    }

    public void count(int v) {
        byteAt(0x00, v);
    }

    /** The last move. */
    public int last() {
        return byteAt(0x01);
    }

    public void last(int v) {
        byteAt(0x01, v);
    }
}
