package bubba.world;

import bubba.cpu.GameMemory;

/** The map: its pictures. */
public final class MapPictures extends MapRecord {

    public static final int ADDRESS = 0x1b80;

    MapPictures(GameMemory memory) {
        super(memory, ADDRESS, 0xe);
    }

    /** Not 0: no new column blitted. */
    public int still() {
        return byteAt(0x00);
    }

    public void still(int v) {
        byteAt(0x00, v);
    }

    /** Bitmap of the near picture. */
    public int picture1() {
        return longAt(0x02);
    }

    public void picture1(int v) {
        longAt(0x02, v);
    }

    /** Bitmap of the far picture. */
    public int picture2() {
        return longAt(0x06);
    }

    public void picture2(int v) {
        longAt(0x06, v);
    }

    /** The copper list of the lower part. */
    public int lowerList() {
        return longAt(0x0a);
    }

    public void lowerList(int v) {
        longAt(0x0a, v);
    }
}
