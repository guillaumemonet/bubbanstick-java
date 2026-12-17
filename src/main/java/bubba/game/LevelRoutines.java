package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.entity.natives.NativeContext;
import bubba.entity.natives.NativeRoutine;
import bubba.world.Actor;

import java.util.HashMap;
import java.util.Map;

/**
 * The routines of a level that its data names by address, in Java, each kind with its own
 * arguments: object scripts, particles, block animations, and the level's start and respawn
 * routines. The game calls them directly ({@link Calls}); each one is also a {@link Ports.Port},
 * which reads its arguments in the registers, for the original code (verification, dev tools).
 */
final class LevelRoutines {

    /** A script routine after which the script always goes on. */
    @FunctionalInterface
    interface Action {
        void run(GameMemory m, Actor o);
    }

    /** The callback of a particle (address of its record), once per frame. */
    @FunctionalInterface
    interface Particle {
        void run(GameMemory m, int particle);
    }

    /** The callback of a block animation; {@code entryEnd} = the end of its queue entry. */
    @FunctionalInterface
    interface Block {
        void run(M68k c, int entryEnd);
    }

    /** A start or respawn routine of the level. */
    @FunctionalInterface
    interface Start {
        void run(GameMemory m);
    }

    /** A script routine: object in a5, script position in a4 (in and out). */
    static final class ScriptPort implements Ports.Port {
        private final NativeContext context;
        private final NativeRoutine routine;

        ScriptPort(NativeContext context, NativeRoutine routine) {
            this.context = context;
            this.routine = routine;
        }

        int run(Actor o, int script) {
            return routine.run(context, o, script);
        }

        @Override
        public void run(M68k c) {
            c.a[4] = run(c.mem.actor(c.a[5]), c.a[4]);
        }

        @Override
        public int[] outputs() {
            return new int[]{12};
        }
    }

    /** A particle's callback: its record in a0. */
    record ParticlePort(Particle routine) implements Ports.Port {
        @Override
        public void run(M68k c) {
            routine.run(c.mem, c.a[0]);
        }
    }

    /** A block animation's callback: the end of its queue entry in a0. */
    record BlockPort(Block routine) implements Ports.Port {
        @Override
        public void run(M68k c) {
            routine.run(c, c.a[0]);
        }
    }

    private final NativeContext context;
    private final Map<Integer, Ports.Port> ports = new HashMap<>();

    private LevelRoutines(NativeContext context) {
        this.context = context;
    }

    /** The routines of the level with this file id ("1", "5", "3", "4", "6"), by address. */
    static Map<Integer, Ports.Port> forLevel(String fileId, NativeContext context) {
        LevelRoutines r = new LevelRoutines(context);
        for (int offset : bubba.entity.natives.Natives.ported(fileId)) {
            r.script(GameMemory.SET_BASE + offset, bubba.entity.natives.Natives.find(fileId, offset));
        }
        SetCode.register(fileId, r);
        LevelNatives.register(fileId, r);
        return r.ports;
    }

    void script(int addr, NativeRoutine routine) {
        ports.put(addr, new ScriptPort(context, routine));
    }

    void action(int addr, Action routine) {
        script(addr, (c, o, next) -> {
            routine.run(c.ram, o);
            return next;
        });
    }

    void particle(int addr, Particle routine) {
        ports.put(addr, new ParticlePort(routine));
    }

    void block(int addr, Block routine) {
        ports.put(addr, new BlockPort(routine));
    }

    void start(int addr, Start routine) {
        ports.put(addr, c -> routine.run(c.mem));
    }
}
