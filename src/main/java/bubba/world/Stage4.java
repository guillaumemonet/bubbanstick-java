package bubba.world;

import bubba.cpu.GameMemory;

/** The variables of stage 4. */
public final class Stage4 extends StageRecord {

    Stage4(GameMemory memory) {
        super(memory, 4, 0x125f6, 0x2);
    }

    /** Counter of an action done one time out of 4. */
    public int fourth() {
        return byteAt(0x00);
    }

    public void fourth(int v) {
        byteAt(0x00, v);
    }

    /** Calls before the sound of the current can start again. */
    public int currentWait() {
        return byteAt(0x01);
    }

    public void currentWait(int v) {
        byteAt(0x01, v);
    }
}
