package bubba.world;

import bubba.cpu.GameMemory;

/** Frame counter, map parts and section of the check point. */
public final class LevelClock extends Record {

    public static final int ADDRESS = 0x10b0a;

    public LevelClock(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** Frames since the start. */
    public int frames() {
        return wordAt(0x00);
    }

    public void frames(int v) {
        wordAt(0x00, v);
    }

    /** Stage 2: map of the first part. */
    public int firstMap() {
        return longAt(0x02);
    }

    public void firstMap(int v) {
        longAt(0x02, v);
    }

    /** Stage 2: map of the second part. */
    public int secondMap() {
        return longAt(0x06);
    }

    public void secondMap(int v) {
        longAt(0x06, v);
    }

    /** Section of the check point. */
    public int section() {
        return wordAt(0x0a);
    }

    public void section(int v) {
        wordAt(0x0a, v);
    }
}
