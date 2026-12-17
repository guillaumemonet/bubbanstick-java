package bubba.world;

import bubba.cpu.GameMemory;

/** The box of the flying Stix and the marks of his flight. */
public final class StixBox extends Record {

    public static final int ADDRESS = 0xbdca;

    public StixBox(GameMemory memory) {
        super(memory, ADDRESS, 0xe);
    }

    /** Left edge. */
    public int left() {
        return wordAt(0x00);
    }

    public void left(int v) {
        wordAt(0x00, v);
    }

    /** Top edge. */
    public int top() {
        return wordAt(0x02);
    }

    public void top(int v) {
        wordAt(0x02, v);
    }

    /** Right edge. */
    public int right() {
        return wordAt(0x04);
    }

    public void right(int v) {
        wordAt(0x04, v);
    }

    /** Bottom edge. */
    public int bottom() {
        return wordAt(0x06);
    }

    public void bottom(int v) {
        wordAt(0x06, v);
    }

    /** Both last distances. */
    public int lastMoves() {
        return longAt(0x08);
    }

    public void lastMoves(int v) {
        longAt(0x08, v);
    }

    /** X distance to Bubba in the last frame. */
    public int lastDx() {
        return wordAt(0x08);
    }

    public void lastDx(int v) {
        wordAt(0x08, v);
    }

    /** Y distance to Bubba in the last frame. */
    public int lastDy() {
        return wordAt(0x0a);
    }

    public void lastDy(int v) {
        wordAt(0x0a, v);
    }

    /** $FF when something was hit in this frame. */
    public int hit() {
        return byteAt(0x0c);
    }

    public void hit(int v) {
        byteAt(0x0c, v);
    }

    /** The box reaches back to Bubba: first frame of a throw. */
    public int longBox() {
        return byteAt(0x0d);
    }

    public void longBox(int v) {
        byteAt(0x0d, v);
    }
}
