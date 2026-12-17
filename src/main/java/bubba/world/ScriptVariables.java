package bubba.world;

import bubba.cpu.GameMemory;

/** Variables of the scripts of the level, cleared at each start; most of them have a meaning of their own in each level. */
public final class ScriptVariables extends Record {

    public static final int ADDRESS = 0x10ad2;

    public ScriptVariables(GameMemory memory) {
        super(memory, ADDRESS, 0x38);
    }

    /** 2: the jump of joy ends. */
    public int joyEnd() {
        return byteAt(0x00);
    }

    public void joyEnd(int v) {
        byteAt(0x00, v);
    }

    /** Stage 4: 4 clocks; stage 5: choices of the boss. */
    public int clock() {
        return longAt(0x02);
    }

    public void clock(int v) {
        longAt(0x02, v);
    }

    /** First byte of {@link #clock}. */
    public int clockHigh() {
        return byteAt(0x02);
    }

    public void clockHigh(int v) {
        byteAt(0x02, v);
    }

    /** How Bubba leaves (0 = not yet). */
    public int leave() {
        return byteAt(0x03);
    }

    public void leave(int v) {
        byteAt(0x03, v);
    }

    /** $FF once Bubba has left; stage 5: phase of the boss. */
    public int left() {
        return byteAt(0x04);
    }

    public void left(int v) {
        byteAt(0x04, v);
    }

    /** Stage 2: switch chosen, 1-3. */
    public int choice() {
        return byteAt(0x06);
    }

    public void choice(int v) {
        byteAt(0x06, v);
    }

    /** A switch was used. */
    public int switched() {
        return byteAt(0x07);
    }

    public void switched(int v) {
        byteAt(0x07, v);
    }

    /** Step of the sequence. */
    public int step() {
        return wordAt(0x08);
    }

    public void step(int v) {
        wordAt(0x08, v);
    }

    /** Counter. */
    public int count() {
        return wordAt(0x0a);
    }

    public void count(int v) {
        wordAt(0x0a, v);
    }

    /** Step reached. */
    public int reached() {
        return wordAt(0x0c);
    }

    public void reached(int v) {
        wordAt(0x0c, v);
    }

    /** Stage 5: x kept. */
    public int savedPx() {
        return wordAt(0x0c);
    }

    public void savedPx(int v) {
        wordAt(0x0c, v);
    }

    /** Stage 5: y kept. */
    public int savedPy() {
        return wordAt(0x0e);
    }

    public void savedPy(int v) {
        wordAt(0x0e, v);
    }

    /** Stage 4: first zone. */
    public int zone1() {
        return byteAt(0x16);
    }

    public void zone1(int v) {
        byteAt(0x16, v);
    }

    /** Stage 4: second zone. */
    public int zone2() {
        return byteAt(0x17);
    }

    public void zone2(int v) {
        byteAt(0x17, v);
    }

    /** Everything cleared. */
    public void clear() {
        for (int i = 0; i < size(); i++) {
            byteAt(i, 0);
        }
    }

    /** A switch of the level, from 1. */
    public void switchOn(int index) {
        byteAt(0x01 + index, 0xff);
    }

    /** One of the 4 clocks of {@link #clock}. */
    public int clockByte(int index) {
        return byteAt(0x02 + index);
    }

    public void clockByte(int index, int v) {
        byteAt(0x02 + index, v);
    }

    /** One of the words from {@link #step} on. */
    public int word(int index) {
        return wordAt(0x08 + 2 * index);
    }

    public void word(int index, int v) {
        wordAt(0x08 + 2 * index, v);
    }

    /** The address of an object kept by the scripts (stage 5: 0-4 the parts of the boss, 5 its brain). */
    public int object(int index) {
        return longAt(0x18 + 4 * index);
    }

    public void object(int index, int v) {
        longAt(0x18 + 4 * index, v);
    }
}
