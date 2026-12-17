package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.level.LevelData;

/** What a ported native routine can access: game memory and the level (map, block attributes). */
public final class NativeContext {

    public static final int SET = GameMemory.SET_BASE;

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

    /** One step of the game's random generator ({@link bubba.world.Random#next}). */
    public int random() {
        return ram.random.next();
    }

    /** Block attribute word of the map cell (bx, by) - what the game reads through L_10888/L_10890. */
    public int cellAttribute(int bx, int by) {
        if (playing) { // the tables in memory, as the game reads them
            int cell = ram.levelMap.cellAt(ram.map.cells() + ((by * ram.level.rowBytes() + 2 * bx) & 0xffffffff));
            return ram.blocks.attributes(cell);
        }
        return level.attribute(level.block(bx, by));
    }
}
