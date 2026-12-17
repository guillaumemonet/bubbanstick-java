package bubba.world;

import bubba.cpu.GameMemory;

/** The variable of stage 1. */
public final class Stage1 extends StageRecord {

    Stage1(GameMemory memory) {
        super(memory, 1, 0x11e3a, 0x1);
    }

    /** $FF and 0 in turn: the lights play one by one, or together. */
    public int lightsApart() {
        return byteAt(0x00);
    }

    public void lightsApart(int v) {
        byteAt(0x00, v);
    }
}
