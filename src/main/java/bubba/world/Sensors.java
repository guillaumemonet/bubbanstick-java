package bubba.world;

import bubba.cpu.GameMemory;

/** What the zones of the level react to in this frame, and the object Bubba pushes. */
public final class Sensors extends Record {

    public static final int ADDRESS = 0x17506;

    /** Bits of {@link #kindsLow}: Bubba, Stix, the box of the thrown Stix, the big objects, the small ones. */
    public static final int BUBBA = 1, STIX = 2, STIX_BOX = 4, BIG_OBJECTS = 8, OBJECTS = 16;

    Sensors(GameMemory memory) {
        super(memory, ADDRESS, 0xe);
    }

    /** Address of the object Bubba is against (0 = none). */
    public int pushed() {
        return longAt(0x00);
    }

    public void pushed(int v) {
        longAt(0x00, v);
    }

    /** What can enter a zone in this frame. */
    public int kinds() {
        return wordAt(0x04);
    }

    public void kinds(int v) {
        wordAt(0x04, v);
    }

    /** Low byte of {@link #kinds}. */
    public int kindsLow() {
        return byteAt(0x05);
    }

    public void kindsLow(int v) {
        byteAt(0x05, v);
    }

    /** Zone entered, from 1. */
    public int zone() {
        return byteAt(0x06);
    }

    public void zone(int v) {
        byteAt(0x06, v);
    }

    /** Sections of the level whose records are in use. */
    public int sections() {
        return wordAt(0x08);
    }

    public void sections(int v) {
        wordAt(0x08, v);
    }

    /** High byte of {@link #sections}. */
    public int sectionsHigh() {
        return byteAt(0x08);
    }

    public void sectionsHigh(int v) {
        byteAt(0x08, v);
    }

    /** X of the point Bubba touches. */
    public int pointX() {
        return wordAt(0x0a);
    }

    public void pointX(int v) {
        wordAt(0x0a, v);
    }

    /** Y of the point Bubba touches. */
    public int pointY() {
        return wordAt(0x0c);
    }

    public void pointY(int v) {
        wordAt(0x0c, v);
    }
}
