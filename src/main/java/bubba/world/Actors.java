package bubba.world;

import bubba.cpu.GameMemory;

/**
 * The actors of a level: Bubba, Stix, the 32 small objects (pool $17ED8) and the 16 big ones
 * (pool $1A0BA), each with its own state; and the camera. The lists and the script variables of the level data
 * refer to them by address: {@link #at}.
 */
public final class Actors {

    /** The small objects (kind 1) and the big ones (kind 2). */
    public static final int SMALL = 0x17ed8, SMALL_COUNT = 32, BIG = 0x1a0ba, BIG_COUNT = 16;

    private static final int FIRST = Camera.ADDRESS, END = BIG + BIG_COUNT * Actor.SIZE;

    private final GameMemory memory;
    public final Bubba bubba;
    public final Stix stix;
    public final Camera camera;
    public final CameraLimits cameraLimits;
    /** Every record with a state. */
    private final Record[] all = new Record[4 + SMALL_COUNT + BIG_COUNT];
    /** The record that holds the address FIRST + i. */
    private final Record[] owners = new Record[END - FIRST];

    public Actors(GameMemory memory) {
        this.memory = memory;
        bubba = new Bubba(memory);
        stix = new Stix(memory);
        camera = new Camera(memory);
        cameraLimits = new CameraLimits(memory);
        int n = 0;
        all[n++] = bubba;
        all[n++] = stix;
        all[n++] = camera;
        all[n++] = cameraLimits;
        for (int i = 0; i < SMALL_COUNT; i++) {
            all[n++] = new Actor(memory, SMALL + i * Actor.SIZE, Actor.SIZE);
        }
        for (int i = 0; i < BIG_COUNT; i++) {
            all[n++] = new Actor(memory, BIG + i * Actor.SIZE, Actor.SIZE);
        }
        for (Record r : all) {
            int from = r.address - FIRST;
            java.util.Arrays.fill(owners, from, from + r.size(), r);
        }
    }

    /** The record that holds the address, or null. */
    public Record owner(int address) {
        return address >= FIRST && address < END ? owners[address - FIRST] : null;
    }

    /**
     * The actor at an address. For an address that is no actor's (0 = no object, a part of a
     * particle...) a view on the memory there, never null.
     */
    public Actor at(int address) {
        address &= 0xffffff;
        return owner(address) instanceof Actor o && o.address == address ? o : new Actor(memory, address, 0);
    }

    /** Every state copied to the memory image (snapshot). */
    public void store(byte[] ram) {
        for (Record o : all) {
            o.store(ram);
        }
    }

    /** Every state taken from the memory image. */
    public void load(byte[] ram) {
        for (Record o : all) {
            o.load(ram);
        }
    }
}
