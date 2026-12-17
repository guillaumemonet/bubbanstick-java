package bubba.world;

import bubba.cpu.GameMemory;

/** A single value of the game's state: a byte, a word (both unsigned) or a long. */
public final class Variable extends Record {

    public Variable(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    public int get() {
        return switch (size()) {
            case 1 -> byteAt(0);
            case 2 -> wordAt(0);
            default -> longAt(0);
        };
    }

    public void set(int v) {
        switch (size()) {
            case 1 -> byteAt(0, v);
            case 2 -> wordAt(0, v);
            default -> longAt(0, v);
        }
    }
}
