package bubba.world;

import bubba.cpu.GameMemory;

/** The map: Bubba walking to the stage. */
public final class MapBubba extends MapRecord {

    public static final int ADDRESS = 0x10d4;

    MapBubba(GameMemory memory) {
        super(memory, ADDRESS, 0x8);
    }

    /** Frames before the next steps. */
    public int timer() {
        return wordAt(0x00);
    }

    public void timer(int v) {
        wordAt(0x00, v);
    }

    /** {@link #walking} and {@link #left}. */
    public int flags() {
        return wordAt(0x02);
    }

    public void flags(int v) {
        wordAt(0x02, v);
    }

    /** $FF once he walks. */
    public int walking() {
        return byteAt(0x02);
    }

    public void walking(int v) {
        byteAt(0x02, v);
    }

    /** $FF: he comes from the right. */
    public int left() {
        return byteAt(0x03);
    }

    public void left(int v) {
        byteAt(0x03, v);
    }

    /** X where he starts. */
    public int x() {
        return wordAt(0x04);
    }

    public void x(int v) {
        wordAt(0x04, v);
    }

    /** Y where he starts. */
    public int y() {
        return wordAt(0x06);
    }

    public void y(int v) {
        wordAt(0x06, v);
    }
}
