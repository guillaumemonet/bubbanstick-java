package bubba.world;

import bubba.cpu.GameMemory;

/**
 * An animation of the pictures of some blocks: copies of pictures onto others, or a routine of
 * the level called at each step.
 */
public final class BlockAnimation extends Record {

    public static final int SIZE = 0x16;

    BlockAnimation(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** Frames before the next step (0 = free). */
    public int timer() {
        return wordAt(0x00);
    }

    public void timer(int v) {
        wordAt(0x00, v);
    }

    /** List of the steps: picture, frames (0 = the last one). */
    public int frames() {
        return longAt(0x02);
    }

    public void frames(int v) {
        longAt(0x02, v);
    }

    /** Offset of the next step in the list. */
    public int index() {
        return wordAt(0x06);
    }

    public void index(int v) {
        wordAt(0x06, v);
    }

    /** Size of a picture, in bytes. */
    public int pictureSize() {
        return wordAt(0x08);
    }

    public void pictureSize(int v) {
        wordAt(0x08, v);
    }

    /** First picture, or minus the address of the routine to call. */
    public int source() {
        return longAt(0x0a);
    }

    public void source(int v) {
        longAt(0x0a, v);
    }

    /** Picture to replace. */
    public int target() {
        return longAt(0x0e);
    }

    public void target(int v) {
        longAt(0x0e, v);
    }

    /** Added to {@link #target} after each step. */
    public int targetStep() {
        return wordAt(0x12);
    }

    public void targetStep(int v) {
        wordAt(0x12, v);
    }

    /** Size of the copy, as the blitter takes it. */
    public int blitSize() {
        return wordAt(0x14);
    }

    public void blitSize(int v) {
        wordAt(0x14, v);
    }

    /** Started again from its first step. */
    public void restart() {
        index(0);
    }
}
