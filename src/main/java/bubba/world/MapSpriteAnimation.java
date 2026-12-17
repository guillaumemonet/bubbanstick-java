package bubba.world;

import bubba.cpu.GameMemory;

/** The map: the animation of a sprite. */
public final class MapSpriteAnimation extends MapRecord {

    public static final int ADDRESS = 0x1818, SIZE = 0xe;

    MapSpriteAnimation(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** Its first frame. */
    public int frames() {
        return longAt(0x00);
    }

    public void frames(int v) {
        longAt(0x00, v);
    }

    /** Size of a frame, in bytes. */
    public int frameSize() {
        return wordAt(0x04);
    }

    public void frameSize(int v) {
        wordAt(0x04, v);
    }

    /** Not 0 while it plays. */
    public int running() {
        return byteAt(0x06);
    }

    public void running(int v) {
        byteAt(0x06, v);
    }

    /** Steps of its script. */
    public int steps() {
        return byteAt(0x07);
    }

    public void steps(int v) {
        byteAt(0x07, v);
    }

    /** The next step. */
    public int step() {
        return byteAt(0x08);
    }

    public void step(int v) {
        byteAt(0x08, v);
    }

    /** Frames before the next step. */
    public int delay() {
        return byteAt(0x09);
    }

    public void delay(int v) {
        byteAt(0x09, v);
    }

    /** Its script: frame, delay pairs. */
    public int script() {
        return longAt(0x0a);
    }

    public void script(int v) {
        longAt(0x0a, v);
    }
}
