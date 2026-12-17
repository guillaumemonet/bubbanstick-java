package bubba.world;

import bubba.cpu.GameMemory;

/**
 * A list of objects or particles: a count, then the address of each one. The slots after the
 * last one keep their old value, as in the original.
 */
public final class ObjectList extends Record {

    ObjectList(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** How many there are. */
    public int count() {
        return wordAt(0);
    }

    public void count(int v) {
        wordAt(0, v);
    }

    /** The address kept in a slot. */
    public int slot(int index) {
        return longAt(2 + 4 * index);
    }

    public void slot(int index, int v) {
        longAt(2 + 4 * index, v);
    }

    /** The object in a slot. */
    public Actor get(int index) {
        return memory.actor(slot(index));
    }

    public void add(Record o) {
        int n = count();
        count(n + 1);
        slot(n, o.address);
    }

    /** One less: returns the address that was in the last slot. */
    public int removeLast() {
        int n = (count() - 1) & 0xffff;
        count(n);
        return slot(n);
    }

    /** The slot that holds o takes another address; o has to be in the list. */
    public void replace(Record o, int by) {
        int i = 0;
        while (slot(i) != o.address) {
            i++;
        }
        slot(i, by);
    }

    /** The last one takes the place of o. Nothing but the count changes when o is not there. */
    public void remove(Record o) {
        int last = removeLast();
        for (int i = 0, n = count(); i <= n; i++) {
            if (slot(i) == o.address) {
                slot(i, last);
                return;
            }
        }
    }
}
