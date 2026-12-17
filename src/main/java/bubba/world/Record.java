package bubba.world;

import bubba.cpu.GameMemory;

/**
 * A part of the game's state taken out of the emulated memory: it owns its bytes, the game
 * memory only forwards the accesses to their former addresses (the reference interpreter, the
 * golden trace). The subclasses give a named property to every field; the bytes and words read
 * are unsigned (cast to {@code byte} / {@code short} for the signed value).
 */
public abstract class Record {

    protected final GameMemory memory;
    /** The address of the record in the level data: its identity. */
    public final int address;
    /** The state; null for a view on the game memory. */
    private final byte[] state;

    Record(GameMemory memory, int address, int size) {
        this.memory = memory;
        this.address = address;
        this.state = size > 0 ? new byte[size] : null;
    }

    final int size() {
        return state.length;
    }

    // ------------------------------------------------------------------ fields by offset

    private boolean holds(int off, int n) {
        return state != null && off >= 0 && off + n <= state.length;
    }

    /**
     * False while its addresses hold something else, used by another part of the game: the
     * record then only keeps its values for when it is used again.
     */
    public boolean inUse() {
        return true;
    }

    /** The byte at an offset (unsigned); outside of the record: the game memory around it. */
    public final int byteAt(int off) {
        return holds(off, 1) ? state[off] & 0xff : memory.read8(address + off);
    }

    public final int wordAt(int off) {
        return holds(off, 2) ? (state[off] & 0xff) << 8 | state[off + 1] & 0xff : byteAt(off) << 8 | byteAt(off + 1);
    }

    public final int longAt(int off) {
        return wordAt(off) << 16 | wordAt(off + 2);
    }

    public final void byteAt(int off, int v) {
        if (holds(off, 1)) {
            if (GameMemory.WATCHING) {
                memory.watched(address + off, state[off], v);
            }
            state[off] = (byte) v;
        } else {
            memory.write8(address + off, v);
        }
    }

    public final void wordAt(int off, int v) {
        byteAt(off, v >> 8);
        byteAt(off + 1, v);
    }

    public final void longAt(int off, int v) {
        wordAt(off, v >>> 16);
        wordAt(off + 2, v);
    }

    /** The whole state copied to / from the memory image {@code ram} (snapshots, level loading). */
    public final void store(byte[] ram) {
        System.arraycopy(state, 0, ram, address, state.length);
    }

    public final void load(byte[] ram) {
        System.arraycopy(ram, address, state, 0, state.length);
    }
}
