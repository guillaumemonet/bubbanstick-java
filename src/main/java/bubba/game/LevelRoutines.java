package bubba.game;

import bubba.cpu.GameMemory;
import bubba.entity.natives.NativeContext;
import bubba.entity.natives.NativeRoutine;
import bubba.entity.natives.Natives;
import bubba.level.LevelData;
import bubba.world.Actor;
import bubba.world.BlockAnimation;
import bubba.world.Particle;
import bubba.world.LevelCode;

import java.util.HashMap;
import java.util.Map;

/**
 * The routines of a level that its data names by address, in Java, each kind with its own
 * arguments: object scripts, particles, block animations, and the level's start and respawn
 * routines.
 */
public final class LevelRoutines implements LevelCode {

    /** A script routine after which the script always goes on. */
    @FunctionalInterface
    interface Action {
        void run(GameMemory m, Actor o);
    }

    /** The callback of a particle, once per frame. */
    @FunctionalInterface
    interface ParticleCode {
        void run(GameMemory m, Particle particle);
    }

    /** The callback of a block animation, at each of its steps. */
    @FunctionalInterface
    interface Block {
        void run(GameMemory m, BlockAnimation animation);
    }

    /** A start or respawn routine of the level. */
    @FunctionalInterface
    interface Start {
        void run(GameMemory m);
    }

    final GameMemory memory;
    final NativeContext context;
    final Map<Integer, NativeRoutine> scripts = new HashMap<>();
    final Map<Integer, ParticleCode> particles = new HashMap<>();
    final Map<Integer, Block> blocks = new HashMap<>();
    final Map<Integer, Start> starts = new HashMap<>();

    /** The routines of the level loaded in the memory. */
    public LevelRoutines(GameMemory memory, LevelData level) {
        this.memory = memory;
        this.context = NativeContext.playing(memory, level);
        String fileId = level.fileId();
        for (int offset : Natives.ported(fileId)) {
            script(GameMemory.SET_BASE + offset, Natives.find(fileId, offset));
        }
        script(0xe292, (c, o, next) -> zoneEntered(c.ram, o, next)); // script 0xE286, common to all levels
        SetCode.register(fileId, this);
        LevelNatives.register(fileId, this);
    }

    /**
     * 0xE292: the object waits in its zone (+$54) until it is entered for the first time (bit 7
     * of the zone's first byte; every time with bit 6 of +6): then the script +$50 and the
     * animation +$36.
     */
    private static int zoneEntered(GameMemory m, Actor o, int next) {
        int zone = o.record();
        if ((m.read8(zone + 6) & 0x40) == 0) {
            int v = m.read8(zone);
            m.write8(zone, v | 0x80);
            if ((v & 0x80) != 0) {
                return next;
            }
        }
        o.animation(o.animationReturn());
        return o.behaviourReturn();
    }

    // ------------------------------------------------------------------ registration

    void script(int addr, NativeRoutine routine) {
        scripts.put(addr, routine);
    }

    void action(int addr, Action routine) {
        script(addr, (c, o, next) -> {
            routine.run(c.ram, o);
            return next;
        });
    }

    void particle(int addr, ParticleCode routine) {
        particles.put(addr, routine);
    }

    void block(int addr, Block routine) {
        blocks.put(addr, routine);
    }

    void start(int addr, Start routine) {
        starts.put(addr, routine);
    }

    // ------------------------------------------------------------------ calls

    private static <R> R find(Map<Integer, R> routines, String kind, int addr) {
        R routine = routines.get(addr);
        if (routine == null) {
            throw new IllegalStateException(String.format("no %s routine at $%05X in this level (frame %d)",
                    kind, addr, GameMemory.frame));
        }
        return routine;
    }

    @Override
    public int script(int routine, Actor o, int script) {
        return find(scripts, "script", routine).run(context, o, script);
    }

    @Override
    public void particle(int routine, Particle particle) {
        find(particles, "particle", routine).run(memory, particle);
    }

    @Override
    public void blockAnimation(int routine, BlockAnimation animation) {
        find(blocks, "block animation", routine).run(memory, animation);
    }

    @Override
    public void start(int routine) {
        find(starts, "start", routine).run(memory);
    }
}
