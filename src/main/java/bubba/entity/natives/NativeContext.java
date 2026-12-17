package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.level.LevelData;

/** What a ported native routine can access: game memory and the level (map, block attributes). */
public final class NativeContext {

    public static final int SET = GameMemory.SET_BASE;
    /** Random generator state of the game (two longs at $10894, routine inlined in many places). */
    private static final int RNG = 0x10894;

    public final GameMemory ram;
    public final LevelData level;
    /** The level is played: the map is read in memory and objects can be created. */
    private final boolean playing;

    private NativeContext(GameMemory ram, LevelData level, boolean playing) {
        this.ram = ram;
        this.level = level;
        this.playing = playing;
    }

    /** A level alone (dev tools): the map of its files, no new object. */
    public NativeContext(GameMemory ram, LevelData level) {
        this(ram, level, false);
    }

    /** The running game. */
    public static NativeContext playing(GameMemory ram, LevelData level) {
        return new NativeContext(ram, level, true);
    }

    /** $107B2: a new object of definition {@code index} at the parent's position; null if none is free. */
    public bubba.world.Actor spawn(bubba.world.Actor parent, int index) {
        return playing ? bubba.game.ObjectLife.spawnChild(ram, parent, index & 0xffff) : null;
    }

    /**
     * The game's random generator: move.l (a0)+,d0 / move.l (a0),d1 / eor.w d0,d1 / ror.w #1,d1 /
     * eor.w d1,d0 / swap d0 / move.l d0,(a0) / move.l d1,-(a0). Returns d0 (32 bits).
     */
    public int random() {
        int d0 = ram.read32(RNG), d1 = ram.read32(RNG + 4);
        d1 = (d1 & 0xffff0000) | ((d1 ^ d0) & 0xffff);
        int w = d1 & 0xffff;
        d1 = (d1 & 0xffff0000) | (((w >>> 1) | (w << 15)) & 0xffff);
        d0 = (d0 & 0xffff0000) | ((d0 ^ d1) & 0xffff);
        d0 = (d0 << 16) | (d0 >>> 16);
        ram.write32(RNG + 4, d0);
        ram.write32(RNG, d1);
        return d0;
    }

    /** Block attribute word of the map cell (bx, by) - what the game reads through L_10888/L_10890. */
    public int cellAttribute(int bx, int by) {
        if (playing) { // the tables in memory, as the game reads them
            int cell = ram.read16(ram.read32(0x10888) + ((by * ram.read16(0x10a48) + 2 * bx) & 0xffffffff));
            return ram.read16(ram.read32(0x10890) + cell);
        }
        return level.attribute(level.block(bx, by));
    }
}
