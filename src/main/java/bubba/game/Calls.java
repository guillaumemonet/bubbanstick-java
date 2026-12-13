package bubba.game;

import bubba.cpu.M68k;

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
