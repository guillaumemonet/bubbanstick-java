package bubba.world;

import java.util.ArrayList;
import java.util.List;

import bubba.cpu.GameMemory;

/**
 * The actors of a level: Bubba, Stix, the 32 small objects (pool $17ED8) and the 16 big ones
 * (pool $1A0BA), each with its own state; the camera; and the variables of the game, grouped by
 * subject. The lists and the script variables of the level data refer to them by address: {@link #at}.
 */
public final class Actors {

    /** The small objects (kind 1) and the big ones (kind 2). */
    public static final int SMALL = 0x17ed8, SMALL_COUNT = 32, BIG = 0x1a0ba, BIG_COUNT = 16;
    /** The particles. */
    public static final int PARTICLES = 0x1961a, PARTICLE_COUNT = 40;
    /** The animations of blocks. */
    public static final int BLOCK_ANIMATIONS = 0xc752, BLOCK_ANIMATION_COUNT = 20;

    private static final int FIRST = MapScroll.ADDRESS, END = BIG + BIG_COUNT * Actor.SIZE;

    private final GameMemory memory;
    public final Bubba bubba;
    public final Stix stix;
    public final Camera camera;
    public final CameraLimits cameraLimits;
    public final Fade fade;
    public final Keyboard keyboard;
    public final Screen screen;
    public final HeroState heroState;
    public final HeroWork heroWork;
    public final StixBox stixBox;
    public final Motion motion;
    public final MapTables map;
    public final Random random;
    public final Player player;
    public final HeroPicture heroPicture;
    public final LevelEnd levelEnd;
    public final CheckPoint checkPoint;
    public final LevelState level;
    public final Status status;
    public final ScriptVariables script;
    public final LevelClock clock;
    public final Contacts contacts;
    /** Index of the stage, 0-4. */
    public final Variable stage;
    /** The object Stix is stuck in. */
    public final Variable stixCarrier;
    /** Last direction drawn when Bubba is held. */
    public final Variable joyDirection;
    /** Last sound drawn when Bubba is hurt. */
    public final Variable hurtDirection;
    /** Last sound drawn for a bonus. */
    public final Variable bonusDirection;
    /** A big object has just jumped. */
    public final Variable bigJumped;
    /** How Bubba is hurt in this frame (0 = not). */
    public final Variable hurtKind;
    /** Speed of the sliding blocks, 16.16. */
    public final Variable slideSpeed;
    /** The small objects, by layer. */
    public final ObjectList objects;
    /** The big objects. */
    public final ObjectList bigObjects;
    /** The particles. */
    public final ObjectList particles;
    /** The objects that stop the others. */
    public final ObjectList solidObjects;
    /** The objects that hurt Bubba or that he can take. */
    public final ObjectList contactObjects;
    /** The objects to remove at the end of the frame. */
    public final ObjectList removedObjects;
    /** The small objects created in this frame. */
    public final ObjectList newObjects;
    public final Sensors sensors;
    public final Triggers triggers;
    public final LayerSort layerSort;
    /** How many block animations there are. */
    public final Variable blockAnimationCount;
    public final Stage1 stage1;
    public final Stage2 stage2;
    public final Stage3 stage3;
    public final Stage4 stage4;
    public final Wander wander;
    public final Stage5 stage5;
    public final SequenceChoice sequenceChoice;
    public final BlockSequence blockSequence;
    /** The map before each stage. */
    public final MapWork mapWork;
    /** The map of the level, its blocks and their index. */
    public final LevelMap levelMap;
    public final BlockTable blocks;
    public final BlockIndex blockIndex;
    /** Every record with a state. */
    private final java.util.List<Record> all = new java.util.ArrayList<>();
    /** The record that holds the address FIRST + i. */
    private final Record[] owners = new Record[END - FIRST];
    /** The records past the table of owners. */
    private final List<Record> far = new ArrayList<>();

    public Actors(GameMemory memory) {
        this.memory = memory;
        bubba = add(new Bubba(memory));
        stix = add(new Stix(memory));
        camera = add(new Camera(memory));
        cameraLimits = add(new CameraLimits(memory));
        fade = add(new Fade(memory));
        keyboard = add(new Keyboard(memory));
        screen = add(new Screen(memory));
        heroState = add(new HeroState(memory));
        heroWork = add(new HeroWork(memory));
        stixBox = add(new StixBox(memory));
        motion = add(new Motion(memory));
        map = add(new MapTables(memory));
        random = add(new Random(memory));
        player = add(new Player(memory));
        heroPicture = add(new HeroPicture(memory));
        levelEnd = add(new LevelEnd(memory));
        checkPoint = add(new CheckPoint(memory));
        level = add(new LevelState(memory));
        status = add(new Status(memory));
        script = add(new ScriptVariables(memory));
        clock = add(new LevelClock(memory));
        contacts = add(new Contacts(memory));
        stage = add(new Variable(memory, 0x7ef8, 2));
        stixCarrier = add(new Variable(memory, 0xbf14, 4));
        joyDirection = add(new Variable(memory, 0xbd26, 2));
        hurtDirection = add(new Variable(memory, 0xd9c4, 2));
        bonusDirection = add(new Variable(memory, 0xf6e0, 2));
        bigJumped = add(new Variable(memory, 0xdc8e, 1));
        hurtKind = add(new Variable(memory, 0xf774, 2));
        slideSpeed = add(new Variable(memory, 0x1089c, 4));
        objects = add(new ObjectList(memory, 0x17514, 0x82));
        bigObjects = add(new ObjectList(memory, 0x17596, 0x42));
        particles = add(new ObjectList(memory, 0x175d8, 0xa2));
        solidObjects = add(new ObjectList(memory, 0x1767a, 0x46));
        contactObjects = add(new ObjectList(memory, 0x176c0, 0xc2));
        removedObjects = add(new ObjectList(memory, 0x17782, 0xc2));
        newObjects = add(new ObjectList(memory, 0x17844, 0x82));
        sensors = add(new Sensors(memory));
        triggers = add(new Triggers(memory));
        layerSort = add(new LayerSort(memory));
        mapWork = new MapWork(memory, this);
        blockIndex = add(new BlockIndex(memory));
        blocks = add(new BlockTable(memory));
        levelMap = add(new LevelMap(memory));
        blockAnimationCount = add(new Variable(memory, BLOCK_ANIMATIONS - 2, 2));
        stage1 = add(new Stage1(memory));
        stage2 = add(new Stage2(memory));
        stage3 = add(new Stage3(memory));
        stage4 = add(new Stage4(memory));
        wander = add(new Wander(memory));
        stage5 = add(new Stage5(memory));
        sequenceChoice = add(new SequenceChoice(memory));
        blockSequence = add(new BlockSequence(memory));
        for (int i = 0; i < BLOCK_ANIMATION_COUNT; i++) {
            add(new BlockAnimation(memory, BLOCK_ANIMATIONS + i * BlockAnimation.SIZE, BlockAnimation.SIZE));
        }
        for (int i = 0; i < SMALL_COUNT; i++) {
            add(new Actor(memory, SMALL + i * Actor.SIZE, Actor.SIZE));
        }
        for (int i = 0; i < BIG_COUNT; i++) {
            add(new Actor(memory, BIG + i * Actor.SIZE, Actor.SIZE));
        }
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            add(new Particle(memory, PARTICLES + i * Particle.SIZE, Particle.SIZE));
        }
    }

    <R extends Record> R add(R record) {
        all.add(record);
        if (record.address >= END) { // the level's large tables
            far.add(record);
            return record;
        }
        for (int i = record.address - FIRST, end = i + record.size(); i < end; i++) {
            if (owners[i] != null) {
                throw new IllegalStateException(String.format("$%05X belongs to two records", FIRST + i));
            }
            owners[i] = record;
        }
        return record;
    }

    /** The record that holds the address, or null. */
    public Record owner(int address) {
        if (address >= FIRST && address < END) {
            return owners[address - FIRST];
        }
        for (Record r : far) {
            if (address >= r.address && address < r.address + r.size()) {
                return r;
            }
        }
        return null;
    }

    /**
     * The actor at an address. For an address that is no actor's (0 = no object, a part of a
     * particle...) a view on the memory there, never null.
     */
    public Actor at(int address) {
        address &= 0xffffff;
        return owner(address) instanceof Actor o && o.address == address ? o : new Actor(memory, address, 0);
    }

    /** The particle at an address, in the same way. */
    public Particle particle(int address) {
        address &= 0xffffff;
        return owner(address) instanceof Particle p && p.address == address ? p : new Particle(memory, address, 0);
    }

    /** A block animation by its number; -1 or too high: a view on the memory there. */
    public BlockAnimation blockAnimation(int index) {
        int address = BLOCK_ANIMATIONS + index * BlockAnimation.SIZE;
        return owner(address) instanceof BlockAnimation b ? b : new BlockAnimation(memory, address, 0);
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
