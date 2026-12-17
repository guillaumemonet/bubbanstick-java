package bubba.game;

import bubba.cpu.M68k;
import bubba.world.Actor;

import java.util.Set;
import java.util.TreeSet;

/**
 * Calls from ported code to other routines of the game: a plain Java call of the routine's
 * port, with the return address pushed like the original JSR (some routines read or change it).
 * A routine without a port still runs on the 68000 interpreter (reported once): none is reached
 * in play any more; the interpreter remains the reference of the verification mode.
 */
public final class Calls {

    private static final int RETURN = 0x00ffffe0;
    /** Routines that had to run on the interpreter (report). */
    public static final Set<Integer> INTERPRETED = new TreeSet<>();

    /**
     * Dev check of the plain Java code (-Dbubba.scramble=true): before a call that passes no
     * register on purpose, every register but the stack pointer gets garbage, so a callee still
     * reading what its caller happened to leave shows up as a difference of the golden trace.
     */
    private static final boolean SCRAMBLE = Boolean.getBoolean("bubba.scramble");
    /** Dev: -Dbubba.scrambleOnly=hex scrambles before that routine only (to find a reader). */
    private static final int ONLY = Integer.parseInt(System.getProperty("bubba.scrambleOnly", "-1"), 16);
    /** Dev: -Dbubba.scrambleRegs=hex mask (bit 0 = d0 .. bit 14 = a6) of the registers scrambled. */
    private static final int REGS = Integer.parseInt(System.getProperty("bubba.scrambleRegs", "7fff"), 16);
    private static int garbage = 0x5a5a1234;

    private Calls() {
    }

    /** Registers d0-d7 / a0-a6 garbage (dev check, see {@link #SCRAMBLE}); then the inputs are set. */
    static void scramble(M68k c) {
        if (SCRAMBLE) {
            for (int i = 0; i < 15; i++) {
                garbage = garbage * 0x41c64e6d + 12345;
                if ((REGS >> i & 1) != 0) {
                    if (i < 8) {
                        c.d[i] = garbage;
                    } else {
                        c.a[i - 8] = garbage;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ routines named by the level data
    // The scripts, particles and block animations name routines by address. Each kind has one
    // typed entry here. A routine of the level in Java ({@link LevelRoutines}) is called directly;
    // the registers are only set for the others (interpreter, verification mode).

    /**
     * A routine called by an animation or behaviour script for the object o; {@code script} =
     * the script position after the operand. Returns where the script goes on.
     */
    static int script(M68k c, int routine, Actor o, int script) {
        if (c.hookAt(routine) instanceof LevelRoutines.ScriptPort port) {
            return port.run(o, script);
        }
        scramble(c);
        c.a[4] = script;
        c.a[5] = o.address;
        call(c, routine);
        return c.a[4];
    }

    /** The callback of a particle (record at {@code particle}), once per frame. */
    static void particle(M68k c, int routine, int particle) {
        if (c.hookAt(routine) instanceof LevelRoutines.ParticlePort port) {
            port.routine().run(c.mem, particle);
            return;
        }
        scramble(c);
        c.a[0] = particle;
        c.a[5] = particle + 6;
        call(c, routine);
    }

    /** The callback of a block animation; {@code entryEnd} = the end of its queue entry. */
    static void blockAnimation(M68k c, int routine, int entryEnd) {
        if (c.hookAt(routine) instanceof LevelRoutines.BlockPort port) {
            port.routine().run(c, entryEnd);
            return;
        }
        scramble(c);
        c.a[0] = entryEnd;
        call(c, routine);
    }

    /** The joystick routine ($833E): may change the joystick byte $8269. */
    static void joystick(M68k c, int routine) {
        scramble(c);
        c.d[0] = c.mem.read8(0x8269);
        c.a[0] = HeroHandlers.STATE;
        c.a[1] = 0x8346;
        c.a[2] = routine;
        call(c, routine);
    }

    /** A call of a routine that takes no register (see {@link #scramble}). */
    static void plain(M68k c, int addr) {
        if (ONLY < 0 || ONLY == addr) {
            scramble(c);
        }
        call(c, addr);
    }

    static void call(M68k c, int addr) {
        M68k.Hook h = Ports.VERIFY ? null : c.hookAt(addr);
        if (h == null) {
            if (!Ports.VERIFY && INTERPRETED.add(addr)) {
                System.err.printf("game routine $%05X has no Java port: run on the 68000 interpreter (frame %d)%n",
                        addr, bubba.cpu.GameMemory.frame);
            }
            c.callNested(addr, 5_000_000, false);
            return;
        }
        c.a[7] -= 4;
        c.mem.write32(c.a[7], RETURN);
        h.run(c);
        c.a[7] += 4;
    }
}
