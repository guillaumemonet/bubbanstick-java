package bubba.world;

import bubba.cpu.GameMemory;

/**
 * The records of the level (objects to create, zones), sorted along one axis, and the window of
 * those near the camera. Record 0 is a limit before all the others; another one ends the list.
 */
public final class Triggers extends Record {

    public static final int ADDRESS = 0x178c6;

    private static final int RECORDS = 2, LOW = 0x40a, HIGH = 0x40e;

    Triggers(GameMemory memory) {
        super(memory, ADDRESS, 0x412);
    }

    /** Not 0: sorted by x, else by y. */
    public int byX() {
        return wordAt(0);
    }

    public void byX(int v) {
        wordAt(0, v);
    }

    /** The address of a record in the level data. */
    public int record(int index) {
        return longAt(RECORDS + 4 * index);
    }

    public void record(int index, int v) {
        longAt(RECORDS + 4 * index, v);
    }

    /** The first record of the window. */
    public int low() {
        return index(LOW);
    }

    public void low(int index) {
        index(LOW, index);
    }

    /** The last record of the window. */
    public int high() {
        return index(HIGH);
    }

    public void high(int index) {
        index(HIGH, index);
    }

    private int index(int off) {
        return (longAt(off) - ADDRESS - RECORDS) >> 2;
    }

    private void index(int off, int index) {
        longAt(off, ADDRESS + RECORDS + 4 * index);
    }
}
