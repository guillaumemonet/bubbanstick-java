package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Work area of the sort of the objects by layer: 4 lists of $82 bytes (size in bytes, then
 * addresses). An object's layer is half the offset of its list.
 */
public final class LayerSort extends Record {

    public static final int ADDRESS = 0x17cd8;

    private static final int LIST = 0x82;

    LayerSort(GameMemory memory) {
        super(memory, ADDRESS, Actors.SMALL - ADDRESS);
    }

    public void clear() {
        for (int i = 0; i < 4; i++) {
            wordAt(LIST * i, 0);
        }
    }

    public void add(Actor o) {
        int list = 2 * (o.layer() & 0xff);
        int bytes = wordAt(list);
        wordAt(list, bytes + 4);
        longAt(list + 2 + bytes, o.address);
    }

    /** Every object, layer after layer, into the slots of a list. */
    public void copyTo(ObjectList objects) {
        int out = 0;
        for (int i = 0; i < 4; i++) {
            int n = wordAt(LIST * i) / 4;
            for (int j = 0; j < n; j++) {
                objects.slot(out++, longAt(LIST * i + 2 + 4 * j));
            }
        }
    }
}
