package bubba.world;

import bubba.cpu.GameMemory;

/** The random generator. */
public final class Random extends Record {

    public static final int ADDRESS = 0x10894;

    public Random(GameMemory memory) {
        super(memory, ADDRESS, 0x8);
    }

    /** The first long: after {@link #next}, 32 more random bits. */
    public int first() {
        return longAt(0x00);
    }

    public void first(int v) {
        longAt(0x00, v);
    }

    /** The second long: the last value of {@link #next}. */
    public int second() {
        return longAt(0x04);
    }

    public void second(int v) {
        longAt(0x04, v);
    }

    /** One of the 4 words of the state. */
    public int word(int index) {
        return wordAt(2 * index);
    }

    public void word(int index, int v) {
        wordAt(2 * index, v);
    }

    /**
     * One step of the generator (0x10894: eor.w, ror.w #1, eor.w, swap): returns the new second
     * long.
     */
    public int next() {
        int a = first(), b = second();
        int w = (b ^ a) & 0xffff;
        b = b & 0xffff0000 | w >>> 1 | (w & 1) << 15;
        a ^= b & 0xffff;
        a = a << 16 | a >>> 16;
        second(a);
        first(b);
        return a;
    }
}
