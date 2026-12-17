package bubba.world;

import bubba.cpu.GameMemory;

/** What the moves of Bubba and the objects find around them; the positions of the last frame. */
public final class Motion extends Record {

    public static final int ADDRESS = 0xcac2;

    public Motion(GameMemory memory) {
        super(memory, ADDRESS, 0x28);
    }

    /** The slope was already followed in this frame. */
    public int slopeDone() {
        return wordAt(0x00);
    }

    public void slopeDone(int v) {
        wordAt(0x00, v);
    }

    /** High byte of {@link #slopeDone}. */
    public int slopeDoneByte() {
        return byteAt(0x00);
    }

    public void slopeDoneByte(int v) {
        byteAt(0x00, v);
    }

    /** Y probed. */
    public int probeY() {
        return wordAt(0x02);
    }

    public void probeY(int v) {
        wordAt(0x02, v);
    }

    /** Bubba was on the ground in the last frame. */
    public int wasOnGround() {
        return byteAt(0x04);
    }

    public void wasOnGround(int v) {
        byteAt(0x04, v);
    }

    /** Attributes of the blocks under the box. */
    public int attributes() {
        return wordAt(0x06);
    }

    public void attributes(int v) {
        wordAt(0x06, v);
    }

    /** High byte of {@link #attributes}. */
    public int attributesHigh() {
        return byteAt(0x06);
    }

    public void attributesHigh(int v) {
        byteAt(0x06, v);
    }

    /** Low byte of {@link #attributes}. */
    public int attributesLow() {
        return byteAt(0x07);
    }

    public void attributesLow(int v) {
        byteAt(0x07, v);
    }

    /** Top of the carrier. */
    public int carrierTop() {
        return wordAt(0x08);
    }

    public void carrierTop(int v) {
        wordAt(0x08, v);
    }

    /** X speed of the carrier. */
    public int carrierVx() {
        return longAt(0x0a);
    }

    public void carrierVx(int v) {
        longAt(0x0a, v);
    }

    /** Y speed of the carrier. */
    public int carrierVy() {
        return longAt(0x0e);
    }

    public void carrierVy(int v) {
        longAt(0x0e, v);
    }

    /** The carriers are tested too. */
    public int testCarriers() {
        return wordAt(0x12);
    }

    public void testCarriers(int v) {
        wordAt(0x12, v);
    }

    /** High byte of {@link #testCarriers}. */
    public int testCarriersByte() {
        return byteAt(0x12);
    }

    public void testCarriersByte(int v) {
        byteAt(0x12, v);
    }

    /** Y tested. */
    public int testY() {
        return wordAt(0x14);
    }

    public void testY(int v) {
        wordAt(0x14, v);
    }

    /** Attributes of the block under the feet. */
    public int feet() {
        return wordAt(0x16);
    }

    public void feet(int v) {
        wordAt(0x16, v);
    }

    /** High byte of {@link #feet}. */
    public int feetHigh() {
        return byteAt(0x16);
    }

    public void feetHigh(int v) {
        byteAt(0x16, v);
    }

    /** Low byte of {@link #feet}. */
    public int feetLow() {
        return byteAt(0x17);
    }

    public void feetLow(int v) {
        byteAt(0x17, v);
    }

    /** Bubba's x in the last frame, 16.16. */
    public int lastX() {
        return longAt(0x18);
    }

    public void lastX(int v) {
        longAt(0x18, v);
    }

    /** {@link #lastX} in pixels. */
    public int lastPx() {
        return wordAt(0x18);
    }

    public void lastPx(int v) {
        wordAt(0x18, v);
    }

    /** Bubba's y in the last frame, 16.16. */
    public int lastY() {
        return longAt(0x1c);
    }

    public void lastY(int v) {
        longAt(0x1c, v);
    }

    /** Bubba's x two frames ago, 16.16. */
    public int olderX() {
        return longAt(0x20);
    }

    public void olderX(int v) {
        longAt(0x20, v);
    }

    /** Camera x in the last frame, 16.16. */
    public int lastCameraX() {
        return longAt(0x24);
    }

    public void lastCameraX(int v) {
        longAt(0x24, v);
    }
}
