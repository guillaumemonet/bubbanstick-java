package bubba.world;

import bubba.cpu.GameMemory;

/** The keys waiting: a ring of 8 bytes. */
public final class Keyboard extends Record {

    public static final int ADDRESS = 0x7ee0;

    public Keyboard(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** Where the next key goes. */
    public int writeIndex() {
        return wordAt(0x00);
    }

    public void writeIndex(int v) {
        wordAt(0x00, v);
    }

    /** The next key to read. */
    public int readIndex() {
        return wordAt(0x02);
    }

    public void readIndex(int v) {
        wordAt(0x02, v);
    }

    /** Both indexes. */
    public int indexes() {
        return longAt(0x00);
    }

    public void indexes(int v) {
        longAt(0x00, v);
    }

    /** The key at an index of the ring. */
    public int key(int index) {
        return byteAt(0x04 + index);
    }

    public void key(int index, int v) {
        byteAt(0x04 + index, v);
    }
}
