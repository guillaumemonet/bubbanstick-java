package bubba.cpu;

import bubba.engine.Assets;
import bubba.world.Actor;
import bubba.world.Actors;
import bubba.world.BlockAnimation;
import bubba.world.BlockIndex;
import bubba.world.BlockSequence;
import bubba.world.BlockTable;
import bubba.world.Bubba;
import bubba.world.Camera;
import bubba.world.CameraLimits;
import bubba.world.CheckPoint;
import bubba.world.Contacts;
import bubba.world.Fade;
import bubba.world.HeroPicture;
import bubba.world.HeroState;
import bubba.world.HeroWork;
import bubba.world.Keyboard;
import bubba.world.LayerSort;
import bubba.world.LevelClock;
import bubba.world.LevelEnd;
import bubba.world.LevelMap;
import bubba.world.LevelState;
import bubba.world.MapTables;
import bubba.world.MapWork;
import bubba.world.Motion;
import bubba.world.ObjectList;
import bubba.world.Particle;
import bubba.world.Player;
import bubba.world.Random;
import bubba.world.Record;
import bubba.world.Screen;
import bubba.world.ScriptVariables;
import bubba.world.Sensors;
import bubba.world.SequenceChoice;
import bubba.world.Stage1;
import bubba.world.Stage2;
import bubba.world.Stage3;
import bubba.world.Stage4;
import bubba.world.Stage5;
import bubba.world.Status;
import bubba.world.Stix;
import bubba.world.StixBox;
import bubba.world.Triggers;
import bubba.world.Variable;
import bubba.world.Wander;

/**
 * The game's address space, rebuilt like the original: decrunched code hunk at 0, chip hunk at
 * $60000 (relocated), the level's set*.bin at $108EE, object structures in the original pools,
 * level tables (map, block table) from $80000 (see LevelMemory).
 * Bubba, Stix, the objects and the camera are not in it: they are Java objects ({@link #bubba}, {@link #stix},
 * {@link #actor}, {@link #camera}), and the accesses to their former addresses are forwarded to them.
 * Custom chip / CIA registers ($BFxxxx, $DFFxxx) read as 0 and ignore writes.
 */
public final class GameMemory {

    public static final int SIZE = 0x100000;
    public static final int SET_BASE = 0x108ee;
    public static final int STACK_TOP = 0xffff0;

    private final byte[] ram = new byte[SIZE];

    private final Actors actors = new Actors(this);
    public final Bubba bubba = actors.bubba;
    public final Stix stix = actors.stix;
    public final Camera camera = actors.camera;
    public final CameraLimits cameraLimits = actors.cameraLimits;
    public final Fade fade = actors.fade;
    public final Keyboard keyboard = actors.keyboard;
    public final Screen screen = actors.screen;
    public final HeroState heroState = actors.heroState;
    public final HeroWork heroWork = actors.heroWork;
    public final StixBox stixBox = actors.stixBox;
    public final Motion motion = actors.motion;
    public final MapTables map = actors.map;
    public final Random random = actors.random;
    public final Player player = actors.player;
    public final HeroPicture heroPicture = actors.heroPicture;
    public final LevelEnd levelEnd = actors.levelEnd;
    public final CheckPoint checkPoint = actors.checkPoint;
    public final LevelState level = actors.level;
    public final Status status = actors.status;
    public final ScriptVariables script = actors.script;
    public final LevelClock clock = actors.clock;
    /** The small objects, by layer. */
    public final ObjectList objects = actors.objects;
    /** The big objects. */
    public final ObjectList bigObjects = actors.bigObjects;
    /** The particles. */
    public final ObjectList particles = actors.particles;
    /** The objects that stop the others. */
    public final ObjectList solidObjects = actors.solidObjects;
    /** The objects that hurt Bubba or that he can take. */
    public final ObjectList contactObjects = actors.contactObjects;
    /** The objects to remove at the end of the frame. */
    public final ObjectList removedObjects = actors.removedObjects;
    /** The small objects created in this frame. */
    public final ObjectList newObjects = actors.newObjects;
    public final Sensors sensors = actors.sensors;
    public final Triggers triggers = actors.triggers;
    public final LayerSort layerSort = actors.layerSort;
    /** The map before each stage. */
    public final MapWork mapWork = actors.mapWork;
    /** The map of the level, its blocks and their index. */
    public final LevelMap levelMap = actors.levelMap;
    public final BlockTable blocks = actors.blocks;
    public final BlockIndex blockIndex = actors.blockIndex;
    /** How many block animations there are. */
    public final Variable blockAnimationCount = actors.blockAnimationCount;
    public final Stage1 stage1 = actors.stage1;
    public final Stage2 stage2 = actors.stage2;
    public final Stage3 stage3 = actors.stage3;
    public final Stage4 stage4 = actors.stage4;
    public final Wander wander = actors.wander;
    public final Stage5 stage5 = actors.stage5;
    public final SequenceChoice sequenceChoice = actors.sequenceChoice;
    public final BlockSequence blockSequence = actors.blockSequence;
    public final Contacts contacts = actors.contacts;
    /** Index of the stage, 0-4. */
    public final Variable stage = actors.stage;
    /** The object Stix is stuck in. */
    public final Variable stixCarrier = actors.stixCarrier;
    /** Last direction drawn when Bubba is held. */
    public final Variable joyDirection = actors.joyDirection;
    /** Last sound drawn when Bubba is hurt. */
    public final Variable hurtDirection = actors.hurtDirection;
    /** Last sound drawn for a bonus. */
    public final Variable bonusDirection = actors.bonusDirection;
    /** A big object has just jumped. */
    public final Variable bigJumped = actors.bigJumped;
    /** How Bubba is hurt in this frame (0 = not). */
    public final Variable hurtKind = actors.hurtKind;
    /** Speed of the sliding blocks, 16.16. */
    public final Variable slideSpeed = actors.slideSpeed;

    /** The routines of the level loaded, which its data names by address. */
    public bubba.world.LevelCode levelCode;

    /** The actor at an address kept in the level data (lists, script variables): see {@link Actors#at}. */
    public Actor actor(int address) {
        return actors.at(address);
    }

    /** A block animation by its number: see {@link Actors#blockAnimation}. */
    public BlockAnimation blockAnimation(int index) {
        return actors.blockAnimation(index);
    }

    /** The particle at an address: see {@link Actors#particle}. */
    public Particle particle(int address) {
        return actors.particle(address);
    }

    /**
     * Dev (-Dbubba.leaks=true): who still reaches the actors through the memory; the game code
     * must not. Reported by {@link #leaks()}.
     */
    private static final boolean LEAKS = Boolean.getBoolean("bubba.leaks");
    private static final java.util.Map<String, Integer> LEAK_SITES = new java.util.TreeMap<>();

    private static void leak() {
        StackWalker.getInstance().walk(s -> s.filter(f -> !f.getClassName().equals(GameMemory.class.getName())
                && !f.getClassName().startsWith("bubba.world.")).findFirst())
                .ifPresent(f -> LEAK_SITES.merge(f.getClassName() + ":" + f.getLineNumber(), 1, Integer::sum));
    }

    /**
     * The variables the scripts name by address ("poke", "+$44 = data"): a variable of the level,
     * a word of a script, or a field of Bubba, Stix or an object.
     */
    public int peek8(int addr) {
        Record o = actors.owner(addr & 0xffffff);
        return o != null ? o.byteAt((addr & 0xffffff) - o.address) : read8(addr);
    }

    public int peek16(int addr) {
        return peek8(addr) << 8 | peek8(addr + 1);
    }

    public void poke8(int addr, int v) {
        Record o = actors.owner(addr & 0xffffff);
        if (o != null) {
            o.byteAt((addr & 0xffffff) - o.address, v);
        } else {
            write8(addr, v);
        }
    }

    public void poke16(int addr, int v) {
        poke8(addr, v >> 8);
        poke8(addr + 1, v);
    }

    /** The places of the code that reached an actor through the memory, with their counts. */
    public static java.util.Map<String, Integer> leaks() {
        return LEAK_SITES;
    }

    /**
     * Dev spy (-Dbubba.watch=108e9,10ad5, gradlew run -Pwatch): every change of these bytes is
     * printed with the frame, the 68000 PC (when the interpreter runs) and the Java callers.
     */
    private static final java.util.BitSet WATCH = watchList(System.getProperty("bubba.watch"));
    /** True when the spy is on. */
    public static final boolean WATCHING = WATCH != null;

    /** A byte of an actor changes (for the spy). */
    public void watched(int addr, int old, int v) {
        if (WATCH != null && WATCH.get(addr) && (byte) old != (byte) v) {
            report(addr, old & 0xff, v);
        }
    }

    /** Program counter of the interpreter, for the spy. */
    public static java.util.function.IntSupplier pcSource = () -> -1;
    /** Frame number, for the spy and the reports. */
    public static int frame;

    /** Where the game's sound requests go (0x7BC8 / 0x7BCA): see {@code bubba.game.Sound}. */
    public interface SoundOut {
        /**
         * Sound n, period added, volume added (0x7BCA only: {@code withVolume}), made at (x, y)
         * (the object's +2 / +6 words: volume and side from Bubba's distance).
         */
        void play(int n, int period, int volume, boolean withVolume, int x, int y);
    }

    /** The sound output of this game (none: requests dropped). */
    public SoundOut sound;

    private static java.util.BitSet watchList(String list) {
        if (list == null || list.isBlank()) {
            return null;
        }
        java.util.BitSet set = new java.util.BitSet();
        for (String a : list.split("[,; ]+")) {
            set.set(Integer.parseInt(a.replace("$", ""), 16) & 0xfffff);
        }
        System.err.println("[spy] watching " + list);
        return set;
    }

    private static void report(int addr, int old, int v) {
        StringBuilder sb = new StringBuilder(String.format(
                "[spy] frame %d: $%05X %02X -> %02X, pc $%05X", frame, addr, old, v & 0xff, pcSource.getAsInt()));
        int shown = 0;
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            String c = e.getClassName();
            if (c.startsWith("bubba.") && !c.equals(GameMemory.class.getName()) && shown++ < 8) {
                sb.append("\n        at ").append(c.substring(6)).append('.').append(e.getMethodName())
                        .append(':').append(e.getLineNumber());
            }
        }
        System.err.println(sb);
    }

    /**
     * Block graphics copied by the blitter (0xC6B4): the bitmaps are not in this memory (the
     * renderer has them as images), so a blit of graphics slot s onto slot d is kept as
     * {@code blockGfx[d] = blockGfx[s]} (slot = (address - $80000) / $80, identity at start).
     */
    public final int[] blockGfx = new int[0x1a000 / 0x80];

    {
        for (int i = 0; i < blockGfx.length; i++) {
            blockGfx[i] = i;
        }
    }

    public GameMemory(Assets assets) {
        byte[] img = assets.bytes("game/memory.bin");
        System.arraycopy(img, 0, ram, 0, Math.min(img.length, SIZE));
        actors.load(ram);
    }

    /** Copy a level memory image (set*.bin) to $108EE, as the loader does. */
    public void loadSet(byte[] set) {
        actors.store(ram);
        System.arraycopy(set, 0, ram, SET_BASE, set.length);
        actors.load(ram);
    }

    private static boolean mapped(int addr) {
        return addr >= 0 && addr < SIZE;
    }

    public int read8(int addr) {
        addr &= 0xffffff;
        if (!mapped(addr)) {
            return 0;
        }
        Record o = actors.owner(addr);
        if (o != null) {
            if (LEAKS && o.inUse()) {
                leak();
            }
            return o.byteAt(addr - o.address);
        }
        return ram[addr] & 0xff;
    }

    public int read16(int addr) {
        return (read8(addr) << 8) | read8(addr + 1);
    }

    public int read32(int addr) {
        return (read16(addr) << 16) | read16(addr + 2);
    }

    /** The blitter, for the screens whose code uses it directly (null: custom chip writes ignored). */
    private Blitter blitter;

    public void enableBlitter() {
        if (blitter == null) {
            blitter = new Blitter(this);
        }
    }

    public void write8(int addr, int v) {
        addr &= 0xffffff;
        if (blitter != null && (addr & 0xfffe00) == 0xdff000) {
            blitter.write8(addr & 0x1ff, v);
            return;
        }
        if (mapped(addr)) {
            Record o = actors.owner(addr);
            if (o != null) {
                if (LEAKS && o.inUse()) {
                    leak();
                }
                o.byteAt(addr - o.address, v);
                return;
            }
            if (WATCH != null && WATCH.get(addr) && ram[addr] != (byte) v) {
                report(addr, ram[addr] & 0xff, v);
            }
            ram[addr] = (byte) v;
        }
    }

    public void write16(int addr, int v) {
        write8(addr, v >> 8);
        write8(addr + 1, v);
    }

    public void write32(int addr, int v) {
        write16(addr, v >>> 16);
        write16(addr + 2, v);
    }

    public byte[] snapshot() {
        actors.store(ram);
        return ram.clone();
    }

    public void restore(byte[] snap) {
        System.arraycopy(snap, 0, ram, 0, SIZE);
        actors.load(ram);
    }

    /** First address (below the stack area) where this memory differs from {@code other}, or -1. */
    public int firstDifference(byte[] other) {
        actors.store(ram);
        for (int i = 0; i < STACK_TOP - 0x1000; i++) {
            if (ram[i] != other[i]) {
                return i;
            }
        }
        return -1;
    }

    public void clear(int addr, int len) {
        for (int i = 0; i < len; i++) {
            write8(addr + i, 0);
        }
    }
}
