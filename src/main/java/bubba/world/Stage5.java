package bubba.world;

import bubba.cpu.GameMemory;

/** The variables of stage 5. */
public final class Stage5 extends StageRecord {

    Stage5(GameMemory memory) {
        super(memory, 5, 0x12d50, 0x12);
    }

    /** Negative: the first gate moves. */
    public int gate1() {
        return byteAt(0x00);
    }

    public void gate1(int v) {
        byteAt(0x00, v);
    }

    /** Negative: the second gate moves. */
    public int gate2() {
        return byteAt(0x01);
    }

    public void gate2(int v) {
        byteAt(0x01, v);
    }

    /** Not 0: the blocks follow the sequences; 1: the end sequence starts. */
    public int special() {
        return byteAt(0x02);
    }

    public void special(int v) {
        byteAt(0x02, v);
    }

    /** Not 0: the pushed block stops. */
    public int blockStopped() {
        return byteAt(0x06);
    }

    public void blockStopped(int v) {
        byteAt(0x06, v);
    }

    /** Not 0: the pictures of the blocks are to be restored. */
    public int restoreBlocks() {
        return byteAt(0x07);
    }

    public void restoreBlocks(int v) {
        byteAt(0x07, v);
    }

    /** Block animation step kept. */
    public int keptBlockStep() {
        return wordAt(0x08);
    }

    public void keptBlockStep(int v) {
        wordAt(0x08, v);
    }

    /** Speed of the sliding blocks kept. */
    public int keptSlideSpeed() {
        return longAt(0x0a);
    }

    public void keptSlideSpeed(int v) {
        longAt(0x0a, v);
    }

    /** Where the sparks start (0 = nowhere). */
    public int spark() {
        return longAt(0x0e);
    }

    public void spark(int v) {
        longAt(0x0e, v);
    }

    /** X of the sparks. */
    public int sparkX() {
        return wordAt(0x0e);
    }

    public void sparkX(int v) {
        wordAt(0x0e, v);
    }

    /** Y of the sparks. */
    public int sparkY() {
        return wordAt(0x10);
    }

    public void sparkY(int v) {
        wordAt(0x10, v);
    }

    /** The numbers of the timed sequences. */
    public static final int SEQUENCE_1 = 3, SEQUENCE_2 = 4, SEQUENCE_3 = 5;

    /** A timed sequence: frames before it starts, $FF once it runs, 0 = not asked. */
    public int timer(int sequence) {
        return byteAt(sequence);
    }

    public void timer(int sequence, int v) {
        byteAt(sequence, v);
    }
}
