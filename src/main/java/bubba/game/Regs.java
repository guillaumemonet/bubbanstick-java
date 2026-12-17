package bubba.game;

import bubba.cpu.GameMemory;

/**
 * 68000 register arithmetic shared by the ports: word and byte writes into a 32-bit register
 * (the upper part is kept, as {@code move.w} / {@code move.b} do), swap, rotate, the stack, and
 * the game's random generator.
 */
final class Regs {

    private Regs() {
    }

    /** {@code move.w v,reg}: the low word replaced. */
    static int sw(int reg, int v) {
        return (reg & 0xffff0000) | (v & 0xffff);
    }

    /** {@code move.b v,reg}: the low byte replaced. */
    static int sb(int reg, int v) {
        return (reg & 0xffffff00) | (v & 0xff);
    }

    static int swap(int v) {
        return (v << 16) | (v >>> 16);
    }

    /** {@code ror.w #1}: the low word rotated right by one bit. */
    static int rorw(int v) {
        int w = v & 0xffff;
        return (v & 0xffff0000) | (((w >>> 1) | (w << 15)) & 0xffff);
    }

    /** One step of the generator ({@link bubba.world.Random#next}), inlined in many routines. */
    static int random(GameMemory m) {
        return m.random.next();
    }
}
