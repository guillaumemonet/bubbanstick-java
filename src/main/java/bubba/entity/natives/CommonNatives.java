package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.world.Actor;

import java.util.Map;

import static bubba.entity.natives.NativeContext.SET;

/**
 * Native routines the stages share: the same block of code and scripts, loaded at another place
 * in each set ({@code shift} from stage 1), and helpers of the stages' own routines. Addresses
 * in the comments are those of stage 1.
 */
final class CommonNatives {

    /** Counters of the shared block (words). */
    private static final int STEP = 0x10ada, COUNT = 0x10adc, REACHED = 0x10ade;

    private CommonNatives() {
    }

    /** The shared block of stages 1 to 4 ({@code shift} = its distance from stage 1's). */
    static void register(Map<Integer, NativeRoutine> r, int shift) {
        r.put(0x13ed0 - SET + shift, (c, o, a4) -> Stage4Natives.platform(c, o, a4, 0x13f96 + shift));
        r.put(0x13fb2 - SET + shift, CommonNatives::spawnAtBubba);
        r.put(0x13fd0 - SET + shift, (c, o, a4) -> approachBubba(c, o, a4, shift));
        r.put(0x140c4 - SET + shift, (c, o, a4) -> {
            c.ram.write16(COUNT, c.ram.read16(COUNT) + 1);
            return a4;
        });
        r.put(0x14142 - SET + shift, (c, o, a4) -> nextPlace(c, o, a4, shift));
        r.put(0x1449c - SET + shift, (c, o, a4) -> {
            int signal = (byte) c.ram.read8(0x10ad5);
            boolean go = signal > 0 || signal < 0 && c.ram.read16(REACHED) == o.var();
            return go ? 0x1445a + shift : a4;
        });
        r.put(0x14534 - SET + shift, (c, o, a4) -> nextInRow(c, o, a4, shift));
    }

    /** $13FB2: object $1C created at Bubba's x and this object's y. */
    private static int spawnAtBubba(NativeContext c, Actor o, int a4) {
        int x = o.px();
        o.px(c.ram.bubba.px());
        c.spawn(o, 0x1c);
        o.px(x);
        return a4;
    }

    /** $13FD0: highest x speed from the distance to Bubba (table $13FF8); once past him: $13F88. */
    private static int approachBubba(NativeContext c, Actor o, int a4, int shift) {
        int distance = (short) (o.px() - c.ram.bubba.px());
        if (distance < 0) {
            o.animationLoop(0);
            o.varLong(0xffff);
            return 0x13f88 + shift;
        }
        int entry = 0x13ff8 + shift;
        while (distance >= (short) c.ram.read16(entry)) {
            entry += 4;
        }
        limitX(o, c.ram.read16(entry + 2) * 2);
        return a4;
    }

    /** $14142: y = 16, the next x and sprite of the table $1416A; after the last one: $1418A. */
    private static int nextPlace(NativeContext c, Actor o, int a4, int shift) {
        GameMemory m = c.ram;
        o.py(0x10);
        int step = m.read16(STEP);
        if (step == 0x20) {
            return 0x1418a + shift;
        }
        m.write16(STEP, step + 4);
        o.px(m.read16(0x1416a + shift + (short) step));
        o.sprite(m.read16(0x1416c + shift + (short) step));
        return a4;
    }

    /** $14534: the next object of a row (22 pixels apart), $108C0 objects at most, then $1449A. */
    private static int nextInRow(NativeContext c, Actor o, int a4, int shift) {
        GameMemory m = c.ram;
        int n = m.read16(REACHED);
        if ((short) n >= (short) m.read16(0x108c0)) {
            return 0x1449a + shift;
        }
        m.write16(REACHED, n + 1);
        o.var(n + 1);
        o.px(n * 0x16 + 0xb4);
        o.py(0);
        return a4;
    }

    // ------------------------------------------------------------------ helpers

    static void limitX(Actor o, int pixels) {
        o.maxVx(pixels << 16);
        o.minVx(-(pixels << 16));
    }

    static void limitY(Actor o, int pixels) {
        o.maxVy(pixels << 16);
        o.minVy(-(pixels << 16));
    }

    /** Table of (distance, value) words: the value of the first entry whose distance is not below. */
    static int byDistance(GameMemory m, int table, int distance) {
        int d = (short) Math.abs(distance); // -$8000 stays negative, as neg.w
        while (d > (short) m.read16(table)) {
            table += 4;
        }
        return m.read16(table + 2);
    }

    /** |v| of a speed in pixels (word). */
    static int speed(int v) {
        return (short) Math.abs((short) v);
    }

    /** One of four scripts of 12 bytes: left-up, left-down, right-up, right-down. */
    static int quadrant(int scripts, int dx, int dy) {
        return scripts + (dx >= 0 ? 24 : 0) + (dy >= 0 ? 12 : 0);
    }

    /**
     * $13A08 (stage 1), $12E94 (stage 2): +$64 = the box of the object meets Bubba's. The result
     * is false when Bubba's top is exactly at the object's bottom, though +$64 is set: the caller
     * tests the flags of the last comparison (st does not change them).
     */
    static boolean meetsBubba(GameMemory m, Actor o) {
        Actor b = m.bubba;
        int bx = (short) (b.boxX() + b.px()), bx1 = (short) (b.boxWidth() + bx);
        int by = (short) (b.boxY() + b.py()), by1 = (short) (b.boxHeight() + by);
        int x = (short) (o.px() + o.boxX()), x1 = (short) (x + o.boxWidth());
        int y = (short) (o.py() + o.boxY()), y1 = (short) (y + o.boxHeight());
        boolean meets = bx1 >= x && bx <= x1 && by1 >= y && by <= y1;
        o.landed(meets ? 0xff : 0);
        return meets && by != y1;
    }
}
