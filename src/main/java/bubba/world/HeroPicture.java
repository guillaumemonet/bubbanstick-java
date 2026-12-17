package bubba.world;

import bubba.cpu.GameMemory;

/** The picture of Bubba built last. */
public final class HeroPicture extends Record {

    public static final int ADDRESS = 0x108c2;

    public HeroPicture(GameMemory memory) {
        super(memory, ADDRESS, 0x4);
    }

    /** Its frame number. */
    public int frame() {
        return wordAt(0x00);
    }

    public void frame(int v) {
        wordAt(0x00, v);
    }

    /** $FF: to be built again. */
    public int frameHigh() {
        return byteAt(0x00);
    }

    public void frameHigh(int v) {
        byteAt(0x00, v);
    }

    /** {@link #facing} and the next byte. */
    public int facingWord() {
        return wordAt(0x02);
    }

    public void facingWord(int v) {
        wordAt(0x02, v);
    }

    /** Its side. */
    public int facing() {
        return byteAt(0x02);
    }

    public void facing(int v) {
        byteAt(0x02, v);
    }

    /** $FF when the picture is the one of the last frame. */
    public int same() {
        return byteAt(0x03);
    }

    public void same(int v) {
        byteAt(0x03, v);
    }
}
