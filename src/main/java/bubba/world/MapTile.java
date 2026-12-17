package bubba.world;

import bubba.cpu.GameMemory;

/** The map: an animated part of its pictures. */
public final class MapTile extends MapRecord {

    public static final int ADDRESS = 0x1b90, SIZE = 0xe;

    MapTile(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** Frames before the next image. */
    public int delay() {
        return byteAt(0x00);
    }

    public void delay(int v) {
        byteAt(0x00, v);
    }

    /** Images of its script. */
    public int frames() {
        return byteAt(0x01);
    }

    public void frames(int v) {
        byteAt(0x01, v);
    }

    /** The next image. */
    public int frame() {
        return byteAt(0x02);
    }

    public void frame(int v) {
        byteAt(0x02, v);
    }

    /** $FF: in the near picture. */
    public int inPicture1() {
        return byteAt(0x03);
    }

    public void inPicture1(int v) {
        byteAt(0x03, v);
    }

    /** Its first image. */
    public int image() {
        return wordAt(0x04);
    }

    public void image(int v) {
        wordAt(0x04, v);
    }

    /** Its place in the picture. */
    public int target() {
        return longAt(0x06);
    }

    public void target(int v) {
        longAt(0x06, v);
    }

    /** Its script: image, delay pairs. */
    public int script() {
        return longAt(0x0a);
    }

    public void script(int v) {
        longAt(0x0a, v);
    }
}
