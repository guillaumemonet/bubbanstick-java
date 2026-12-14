package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * More object-script natives of the levels (set code), by level file id. Found with
 * {@link bubba.dev.NativeHunt} (every kind of object visited).
 * <p>
 * The routines are plain Java methods on the game memory; at each hook address a thin adapter
 * reads the input registers, calls them and leaves every register (d0-d7/a0-a6) with the final
 * value the original routine gives it.
 */
final class LevelNatives {

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
    /** Bubba's record. */
    private static final int H = 0x10910;
    /** Bubba's x (16.16) at $10912, his y at $10916, his speeds at $10938 / $1093C. */
    private static final int HERO_X = 0x10912, HERO_Y = 0x10916, HERO_SPEED = 0x10938;
    /** The pull target (words): x $10ACE, y $10AD0. */
    private static final int TARGET_X = 0x10ace, TARGET_Y = 0x10ad0;
    /** The map (long pointer), the block attributes (long pointer), the map row size in bytes. */
    private static final int MAP = 0x10888, ATTRS = 0x10890, ROW_BYTES = 0x10a48;
    /** Stage 3: the floors' y (6 words). */
    private static final int FLOORS = 0x14abe;
    /** Returned by the methods choosing the next script when the script goes on (a4 unchanged). */
    private static final int KEEP = 0;

    private LevelNatives() {
    }

    private static void add(Map<Integer, Ports.Port> m, int addr, M68k.Hook h) {
        m.put(addr, new Ports.Port() {
            @Override
            public void run(M68k c) {
                h.run(c);
            }

            @Override
            public int[] outputs() {
                return ALL;
            }
        });
    }

    static void register(String fileId, Map<Integer, Ports.Port> m) {
        switch (fileId) {
            case "5" -> stage2(m);
            case "3" -> stage3(m);
            case "6" -> stage5(m);
            default -> {
            }
        }
    }

    /** a4 = the next script, unless {@link #KEEP}. */
    private static void jump(M68k c, int script) {
        if (script != KEEP) {
            c.a[4] = script;
        }
    }

    private static int absw(int v) {
        int s = (short) v;
        return s < 0 ? -s : s;
    }

    // ------------------------------------------------------------------ shared

    /** $12F86 / $12F70...: the long pair at {@code dest} = the object's position, y + $20. */
    private static void follow(GameMemory g, int dest, int obj) {
        g.write32(dest, g.read32(obj + 2));
        g.write32(dest + 4, g.read32(obj + 6));
        g.write16(dest + 4, g.read16(dest + 4) + 0x20);
    }

    /** d0 clamped to +-$30 (as moveq then move.w leave it), 0 when d0 = 0. */
    private static int clamp(int d0) {
        int v = (short) d0;
        if (v > 0) {
            return Math.min(v, 0x30);
        }
        return Math.max(v, -0x30);
    }

    /**
     * $12694 / $12530 adapter: the object and Bubba pulled towards the target; d0 = the y
     * distance (stage 3 arrived: the $12EA0 byte, minus 2 when set), d1 / d2 = the speeds,
     * d3 = the x distance, a0 = Bubba's record.
     */
    private static void pull(M68k c, boolean stage3) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        int dx = g.read16(TARGET_X) - g.read16(obj + 2);
        int dy = g.read16(TARGET_Y) - g.read16(obj + 6);
        int next = stage3 ? s3Pull(g, obj, dx, dy) : s2Pull(g, obj, dx, dy);
        c.d[0] = sw(c.d[0], dy);
        if (stage3 && arrived(dx, dy)) {
            int mode = g.read8(0x12ea0);
            c.d[0] = sb(c.d[0], mode);
            if (mode != 0) {
                c.d[0] = sb(c.d[0], mode - 2);
            }
        }
        c.d[1] = clamp(dx) << 16;
        c.d[2] = clamp(dy) << 16;
        c.d[3] = sw(c.d[3], dx);
        c.a[0] = H;
        jump(c, next);
    }

    private static boolean arrived(int dx, int dy) {
        return (dx & 0xffff) == 0 && (dy & 0xffff) == 0;
    }

    /** The object and Bubba get the speeds towards the target, at most $30 a frame. */
    private static void pullSpeeds(GameMemory g, int obj, int dx, int dy) {
        int vx = clamp(dx) << 16, vy = clamp(dy) << 16;
        g.write32(obj + 0x28, vx);
        g.write32(H + 0x28, vx);
        g.write32(obj + 0x2c, vy);
        g.write32(H + 0x2c, vy);
    }

    /** Bubba grabbed by the object: the flags $10ACA / $10ACB / $10ABA, the object's +$63. */
    private static void grabHero(GameMemory g, int obj) {
        g.write8(obj + 0x63, 0xff);
        g.write8(0x10aca, 0xff);
        g.write8(0x10acb, 1);
        g.write8(0x10aba, 0xff);
    }

    /** The map cell (x, y): the row (mulu by the row size) with the column added to its low word. */
    private static int cellOffset(GameMemory g, int x, int y) {
        int row = (((short) y >> 4) & 0xffff) * g.read16(ROW_BYTES);
        return sw(row, row + columnOffset(x));
    }

    /** The column's offset in a map row: (x >> 4) * 2, a word. */
    private static int columnOffset(int x) {
        return (((short) x >> 4) * 2) & 0xffff;
    }

    // ------------------------------------------------------------------ stage 2

    private static void stage2(Map<Integer, Ports.Port> m) {
        add(m, 0x12694, c -> pull(c, false));
        add(m, 0x12f5c, c -> { // $10AD8 = 1, 2, 3, 1...
            int next = (c.mem.read8(0x10ad8) + 1) & 3;
            c.mem.write8(0x10ad8, next == 0 ? 1 : next);
            c.d[0] = next == 0 ? 1 : sw(c.d[0], next);
            c.a[0] = 0x10ad8;
        });
        add(m, 0x12f70, c -> { // Bubba grabbed by the object: camera on it
            grabHero(c.mem, c.a[5]);
            follow(c.mem, HERO_X, c.a[5]);
            c.a[0] = HERO_X + 4;
        });
        add(m, 0x12f86, c -> {
            follow(c.mem, c.a[0], c.a[5]);
            c.a[0] += 4;
        });
        add(m, 0x130a6, c -> { // the switch $10AD3 + n set (n = $10AD8)
            GameMemory g = c.mem;
            int n = g.read8(0x10ad8);
            c.d[0] = sb(c.d[0], n);
            if (n != 0) {
                g.write8(0x10ad3 + (byte) n, 0xff);
                c.d[0] = sw(c.d[0], (byte) n);
                c.a[0] = 0x10ad3;
            }
        });
        add(m, 0x131a2, c -> {
            c.mem.write8(0x10ad9, 0xff);
            c.mem.write8(0x10ad9 + 0x218c, 0);
            c.a[0] = 0x10ad9;
        });
        add(m, 0x13578, c -> { // next object of the table $135A6: type, x speed
            GameMemory g = c.mem;
            int obj = c.a[5];
            nextFromTable(g, obj);
            c.d[0] = sw((short) g.read16(obj + 0x5c), g.read16(obj + 0xa0));
            c.d[1] = (short) g.read16(obj + 0x28);
            c.a[0] = 0x12c4f;
        });
    }

    /** $12694: object and Bubba moved together towards the point $10ACE / $10AD0 (max $30). */
    private static int s2Pull(GameMemory g, int obj, int dx, int dy) {
        int next = KEEP;
        if (arrived(dx, dy)) {
            g.write8(H + 0x1aa, 0);
            g.write8(H + 0x1bc, 0);
            g.write32(H - 0x3e, 0);
            next = 0x12680;
        }
        pullSpeeds(g, obj, dx, dy);
        return next;
    }

    /**
     * $13578: the next entry (index byte $12C4F, counting up) of the table $135A6: type +$5C
     * and x speed +$28 (words), y speed -8, +$A0 = (type - 3) * 8 + $48.
     */
    private static void nextFromTable(GameMemory g, int obj) {
        int index = g.read8(0x12c4f);
        g.write8(0x12c4f, index + 1);
        int k = (short) ((byte) index << 2);
        int type = (short) g.read16(0x135a6 + k); // movem.w $135A6(pc, d0.w) (shown $135A4)
        int speed = (short) g.read16(0x135a8 + k);
        g.write16(obj + 0x5c, type);
        g.write16(obj + 0x28, speed);
        g.write16(obj + 0x2c, 0xfff8);
        g.write16(obj + 0xa0, ((type - 3) << 3) + 0x48);
    }

    // ------------------------------------------------------------------ stage 3

    private static void stage3(Map<Integer, Ports.Port> m) {
        add(m, 0x12530, c -> pull(c, true));
        add(m, 0x12758, c -> { // camera on the object (y + $10, - $12 when +$44)
            cameraOn(c.mem, c.a[5]);
            c.a[0] = HERO_X;
            c.a[1] = 0xcada;
        });
        add(m, 0x1277c, c -> { // Bubba's speed = the object's
            GameMemory g = c.mem;
            g.write32(HERO_SPEED, g.read32(c.a[5] + 0x28));
            g.write32(HERO_SPEED + 4, g.read32(c.a[5] + 0x2c));
            c.a[0] = HERO_SPEED + 8;
        });
        add(m, 0x13842, c -> c.mem.write16(c.a[5] + 0x82, c.mem.read16(c.a[5] + 0x82) ^ 4));
        add(m, 0x13b66, c -> {
            GameMemory g = c.mem;
            g.write8(0x10aca + 0x23d6, 0);
            grabHero(g, c.a[5]);
            follow(g, HERO_X, c.a[5]);
            c.d[0] = 1;
            c.a[0] = HERO_X + 4;
        });
        add(m, 0x13f3e, c -> { // byte +$44 stored in the switch table $12E95 (+$45 = changed)
            GameMemory g = c.mem;
            int obj = c.a[5];
            c.a[0] = 0x12e95 + (short) g.read16(obj + 0x46);
            c.d[0] = sb(c.d[0], g.read8(obj + 0x44));
            storeSwitch(g, obj);
        });
        add(m, 0x144a8, c -> {
            GameMemory g = c.mem;
            g.write32(c.a[5] + 0x50, g.read32(c.a[5] + 0x28));
            g.write32(c.a[5] + 0x44, g.read32(c.a[5] + 0x2c));
        });
        add(m, 0x144b6, c -> { // bounce: -7/8 of the speed kept in +$44
            c.d[1] = -c.mem.read32(c.a[5] + 0x44) >> 3;
            c.d[0] = bounce(c.mem, c.a[5]);
        });
        add(m, 0x1475e, c -> { // block under the object with attribute bit 2: script $14720
            GameMemory g = c.mem;
            int obj = c.a[5];
            int x = g.read16(obj + 2);
            int cell = cellOffset(g, x, g.read16(obj + 6) - 1);
            int map = g.read32(MAP);
            int below = map + cell + (short) g.read16(ROW_BYTES);
            c.a[0] = below;
            c.a[1] = g.read32(ATTRS);
            c.a[2] = map + cell;
            c.d[1] = sw(cell, g.read16(below));
            c.d[2] = sw(c.d[2], columnOffset(x));
            if (blockBelowHasBit2(g, obj)) {
                c.a[4] = 0x14720;
            }
        });
        add(m, 0x14794, c -> { // Bubba below and behind: script $14834
            GameMemory g = c.mem;
            int obj = c.a[5];
            if (g.read8(obj + 0x64) == 0) {
                return;
            }
            int above = (short) g.read16(HERO_Y) - (short) g.read16(obj + 6);
            c.d[0] = sw(c.d[0], above);
            if (above >= 0) {
                return;
            }
            int side = g.read16(obj + 0x86);
            c.d[0] = sw(c.d[0], side);
            c.d[1] = sw(c.d[1], (byte) g.read8(obj + 0x30) ^ side);
            if (chaseWhenBehind(g, obj)) {
                c.a[0] = 0x14834;
            }
        });
        add(m, 0x14b26, c -> c.a[0] = rideCarrier(c.mem, c.a[5]));
        add(m, 0x14c00, LevelNatives::nextFloor);
        add(m, 0x14d10, LevelNatives::callLift);
        add(m, 0x14fe6, c -> {
            GameMemory g = c.mem;
            int obj = c.a[5];
            int other = g.read32(obj + 0x44);
            c.a[0] = other;
            if (g.read8(other + 0x64) == 0) {
                int dx = absw(g.read16(other + 2) - g.read16(obj + 2));
                c.d[0] = sw(c.d[0], dx);
                if ((short) dx <= 0xc) {
                    c.d[0] = sw(c.d[0], g.read16(other + 6) - g.read16(obj + 6));
                }
            }
            jump(c, landOnIfAbove(g, obj, other));
        });
        add(m, 0x1502a, c -> {
            GameMemory g = c.mem;
            int obj = c.a[5];
            int other = g.read32(obj + 0x44);
            c.a[0] = other;
            int dx = absw(g.read16(other + 2) - g.read16(obj + 2));
            c.d[0] = sw(c.d[0], dx);
            if ((short) dx <= 0xc) {
                c.d[0] = sw(c.d[0], bottom(g, other) - bottom(g, obj));
            }
            jump(c, releaseIfLevel(g, obj, other));
        });
        add(m, 0x15062, c -> { // turn round when the object +$44 is behind
            GameMemory g = c.mem;
            int obj = c.a[5];
            int other = g.read32(obj + 0x44);
            int dx = g.read16(other + 2) - g.read16(obj + 2);
            c.a[0] = other;
            c.d[0] = sw(c.d[0], dx);
            c.d[1] = sw(c.d[1], (byte) g.read8(obj + 0x30) ^ dx);
            turnIfBehind(g, obj, other);
        });
        add(m, 0x15198, c -> {
            c.d[0] = (c.mem.read32(c.a[5] + 0x28) >> 1) & ~0xff;
            c.mem.write32(c.a[5] + 0x28, c.d[0]);
        });
        add(m, 0x151a6, c -> {
            GameMemory g = c.mem;
            int obj = c.a[5];
            int other = g.read32(obj + 0x44);
            g.write8(obj + 0x30, g.read8(other + 0x30));
            g.write16(obj + 0xa0, g.read16(other + 0xa0));
            g.write32(other + 0x44, obj);
            c.a[0] = other;
        });
        add(m, 0x15440, c -> {
            c.mem.write32(0x10aee, c.a[5]);
            c.a[0] = 0x10aee;
        });
        add(m, 0x1574c, c -> { // +$44 = all six switches $12E96.. set
            GameMemory g = c.mem;
            int and = g.read8(SWITCHES);
            int read = 0;
            do {
                read++;
                and &= g.read8(SWITCHES + read);
            } while (and != 0 && read < 6);
            c.d[0] = sb(c.d[0], and);
            c.d[1] = and != 0 ? 0xffff : 6 - read; // moveq #5 then dbra
            c.a[0] = SWITCHES + 1 + read;
            g.write8(c.a[5] + 0x44, allSwitchesSet(g) ? 0xff : 0);
        });
    }

    /** Stage 3: the switches (bytes). */
    private static final int SWITCHES = 0x12e96;

    private static boolean allSwitchesSet(GameMemory g) {
        int and = 0xff;
        for (int i = 0; i < 7 && and != 0; i++) {
            and &= g.read8(SWITCHES + i);
        }
        return and != 0;
    }

    /** $15014. */
    private static void s3Release(GameMemory g, int other) {
        g.write8(other + 0x30, 0);
        g.write16(other + 0xa0, 0);
        g.write16(other + 0xa, 0xffff);
    }

    /** $12530: like stage 2's pull, then the script by $12EA0 when arrived. */
    private static int s3Pull(GameMemory g, int obj, int dx, int dy) {
        int next = KEEP;
        if (arrived(dx, dy)) {
            g.write32(H - 0x3e, 0);
            g.write8(H + 0x1bd, 0);
            int mode = g.read8(0x12ea0);
            if (mode == 0) {
                next = 0x1252e;
                g.write8(H + 0x1aa, 0);
                g.write8(H + 0x1bc, 0);
            } else {
                int v = (byte) (mode - 2);
                next = v < 0 ? 0x125c8 : v == 0 ? 0x12612 : 0x12666;
            }
        }
        pullSpeeds(g, obj, dx, dy);
        return next;
    }

    /** $12758: Bubba and the camera $CADA on the object (y + $10, the camera - $12 when +$44). */
    private static void cameraOn(GameMemory g, int obj) {
        g.write32(HERO_X, g.read32(obj + 2));
        g.write32(HERO_Y, g.read32(obj + 6));
        g.write16(HERO_Y, g.read16(HERO_Y) + 0x10);
        g.write32(0xcade, g.read32(HERO_Y));
        g.write32(0xcada, g.read32(HERO_X));
        if (g.read8(obj + 0x44) != 0) {
            g.write16(0xcada, g.read16(0xcada) - 0x12);
        }
    }

    /** $13F3E: the byte +$44 into the switch table $12E95 at +$46; +$45 = changed. */
    private static void storeSwitch(GameMemory g, int obj) {
        int slot = 0x12e95 + (short) g.read16(obj + 0x46);
        int value = g.read8(obj + 0x44);
        boolean same = value == g.read8(slot);
        g.write8(obj + 0x45, same ? 0 : 0xff);
        if (!same) {
            g.write8(slot, value);
        }
    }

    /** $144B6: y speed = -7/8 of +$44; returns it. */
    private static int bounce(GameMemory g, int obj) {
        int v = -g.read32(obj + 0x44);
        int speed = v - (v >> 3);
        g.write32(obj + 0x2c, speed);
        return speed;
    }

    /** $1475E: the block under the object (the row below its y - 1) has attribute bit 2. */
    private static boolean blockBelowHasBit2(GameMemory g, int obj) {
        int cell = cellOffset(g, g.read16(obj + 2), g.read16(obj + 6) - 1);
        int tile = g.read16(g.read32(MAP) + cell + (short) g.read16(ROW_BYTES));
        return (g.read8(g.read32(ATTRS) + sw(cell, tile) + 1) & 4) != 0;
    }

    /** $14794: Bubba is on the side the object faces away from (+$86 / +$30): script $14834. */
    private static boolean chaseWhenBehind(GameMemory g, int obj) {
        int side = g.read16(obj + 0x86);
        if ((short) ((byte) g.read8(obj + 0x30) ^ side) >= 0) {
            return false;
        }
        g.write32(obj + 0xc, 0x14834);
        g.write32(obj + 0x44, 0);
        return true;
    }

    /** $14B26: carried by the object $10AEA (its speeds); its byte +$A2 + (+$46) set. */
    private static int rideCarrier(GameMemory g, int obj) {
        int carrier = g.read32(0x10aea);
        g.write32(obj + 0x28, g.read32(carrier + 0x28));
        g.write32(obj + 0x2c, g.read32(carrier + 0x2c));
        int slot = carrier + (short) g.read16(obj + 0x46);
        g.write8(slot + 0xa2, 0xff);
        return slot;
    }

    /** $14C00: the floor of $14ABE above (+$45 set) or below the object: lift target. */
    private static void nextFloor(M68k c) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        int y = g.read16(obj + 6);
        boolean down = (g.read8(obj + 0x45) & 0x80) == 0;
        int floor = down ? floorBelow(g, y) : floorAbove(g, y);
        c.d[1] = sw(c.d[1], y);
        if (floor < 0) {
            c.d[0] = 0xffff; // moveq #5 then dbra
            c.a[0] = down ? FLOORS + 12 : FLOORS + 2;
            return;
        }
        setLiftTarget(g, floor);
        c.d[0] = down ? 5 - floor : floor;
        c.a[0] = FLOORS + 2 * floor;
        c.a[1] = 0x10ada;
    }

    /** The first floor of $14ABE lower than y (greater y), or -1. */
    private static int floorBelow(GameMemory g, int y) {
        for (int i = 0; i < 6; i++) {
            if ((short) y < (short) g.read16(FLOORS + 2 * i)) {
                return i;
            }
        }
        return -1;
    }

    /** The last floor of $14ABE higher than y (smaller y), or -1. */
    private static int floorAbove(GameMemory g, int y) {
        for (int i = 5; i >= 0; i--) {
            if ((short) y > (short) g.read16(FLOORS + 2 * i)) {
                return i;
            }
        }
        return -1;
    }

    /** $14C00: $10ADC = the floor's y, $10ADA = its entry in the table $14ACA, $12EA2 set. */
    private static void setLiftTarget(GameMemory g, int floor) {
        int entry = FLOORS + 2 * floor;
        g.write16(0x10adc, g.read16(entry));
        g.write16(0x10ada, g.read16(entry + 0xc));
        g.write8(0x10ada + 0x23c8, 0xff);
    }

    /** $14AD6: the floor of $14ABE nearest to y (the first of the nearest), or -1. */
    private static int nearestFloor(GameMemory g, int y) {
        int best = -1, bestDistance = 0xffff;
        for (int i = 0; i < 6; i++) {
            int distance = absw(y - g.read16(FLOORS + 2 * i)) & 0xffff;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    /**
     * $14D10: the lift ($10AEA) called to the object's floor, unless it is there with $12EA3
     * set (then the script $14D0A).
     */
    private static void callLift(M68k c) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        int y = g.read16(obj + 6);
        c.d[0] = sw(c.d[0], y);
        // the registers as $14AD6 leaves them
        int nearest = nearestFloor(g, y);
        c.d[1] = 0xffff; // moveq #5 then dbra
        if (nearest >= 0) {
            int floorY = g.read16(FLOORS + 2 * nearest);
            c.d[2] = 0xffff0000 | (absw(y - floorY) & 0xffff);
            c.d[3] = sw(c.d[3], floorY);
        } else {
            c.d[2] = 0xffffffff;
        }
        c.d[4] = sw(c.d[4], absw(y - g.read16(FLOORS + 10)));
        int lift = g.read32(0x10aea);
        if ((c.d[3] & 0xffff) == g.read16(lift + 6)) {
            int waiting = g.read8(0x12ea3);
            c.d[0] = sb(c.d[0], waiting);
            if (waiting != 0) {
                c.a[0] = lift;
                c.a[4] = 0x14d0a;
                return;
            }
        }
        g.write8(0x12ea2, 1);
        g.write16(0x10ada, g.read16(obj + 2));
        g.write16(0x10adc, g.read16(obj + 6));
        c.a[0] = 0x10ade;
    }

    /**
     * $14FE6: unless the object +$44 is busy (+$64), released and the script $14FB6 when it is
     * 12 above within 12 in x, else the script $14F5A.
     */
    private static int landOnIfAbove(GameMemory g, int obj, int other) {
        if (g.read8(other + 0x64) != 0) {
            return KEEP;
        }
        if ((short) absw(g.read16(other + 2) - g.read16(obj + 2)) > 0xc) {
            return 0x14f5a;
        }
        if (((g.read16(other + 6) - g.read16(obj + 6)) & 0xffff) != 0xfff4) {
            return 0x14f5a;
        }
        s3Release(g, other);
        return 0x14fb6;
    }

    /** The bottom of an object: y + $16 + $1A. */
    private static int bottom(GameMemory g, int obj) {
        return g.read16(obj + 6) + g.read16(obj + 0x16) + g.read16(obj + 0x1a);
    }

    /** $1502A: the object +$44 within 12 in x and at the same bottom: released, script $14FE0. */
    private static int releaseIfLevel(GameMemory g, int obj, int other) {
        if ((short) absw(g.read16(other + 2) - g.read16(obj + 2)) > 0xc) {
            return KEEP;
        }
        if (((bottom(g, other) - bottom(g, obj)) & 0xffff) != 0) {
            return KEEP;
        }
        s3Release(g, other);
        return 0x14fe0;
    }

    /** $15062: turn round (+$A0 bit 15, +$30 negated) when the object +$44 is behind. */
    private static void turnIfBehind(GameMemory g, int obj, int other) {
        int dx = g.read16(other + 2) - g.read16(obj + 2);
        if ((short) ((byte) g.read8(obj + 0x30) ^ dx) < 0) {
            g.write16(obj + 0xa0, g.read16(obj + 0xa0) ^ 0x8000);
            g.write8(obj + 0x30, -g.read8(obj + 0x30));
        }
    }

    // ------------------------------------------------------------------ stage 5

    private static void stage5(Map<Integer, Ports.Port> m) {
        Stage5Boss.register(m);
        add(m, 0x1249a, c -> gate(c, 0x12d50, true));
        add(m, 0x124aa, c -> gate(c, 0x12d50, false));
        add(m, 0x124f0, c -> gate(c, 0x12d51, true));
        add(m, 0x12500, c -> gate(c, 0x12d51, false));
        add(m, 0x13300, LevelNatives::pushBlockAdapter);
        add(m, 0x13536, c -> c.mem.write32(c.a[5] + 0x48, c.mem.read32(c.a[5] + 0x2c)));
        add(m, 0x1353e, c -> c.mem.write32(c.a[5] + 0x2c, c.mem.read32(c.a[5] + 0x48)));
        add(m, 0x135b4, c -> c.mem.write16(c.a[5] + 0x14, -c.mem.read16(c.a[5] + 0x14)));
        add(m, 0x135ba, c -> {
            int other = c.mem.read32(c.a[5] + 0x44);
            c.mem.write8(c.a[5] + 0x30, c.mem.read8(other + 0x30));
            c.a[0] = other;
        });
        add(m, 0x135c6, c -> {
            GameMemory g = c.mem;
            int other = g.read32(c.a[5] + 0x44);
            g.write32(c.a[5] + 0x28, g.read32(other + 0x28));
            g.write32(c.a[5] + 0x2c, g.read32(other + 0x2c));
            c.a[0] = other;
        });
        add(m, 0x14188, c -> c.d[0] = sw(c.d[0], saveTurnPoint(c.mem, c.a[5])));
        add(m, 0x1419e, c -> c.mem.write32(c.a[5] + 0x44, c.mem.read32(c.a[5] + 0x48)));
        add(m, 0x144ee, c -> {
            GameMemory g = c.mem;
            int obj = c.a[5];
            g.write32(obj + 0x50, g.read32(obj + 0x10));
            g.write32(obj + 0x10, 0x1476c);
            g.write32(obj + 0x28, 0);
            c.a[0] = 0x1476c;
        });
        add(m, 0x14502, c -> c.mem.write32(c.a[5] + 0x10, c.mem.read32(c.a[5] + 0x50)));
        add(m, 0x14938, c -> registerPart(c, 0x10aea));
        add(m, 0x14940, c -> {
            GameMemory g = c.mem;
            g.write16(c.a[5] + 0xa0, g.read16(c.a[5] + 0xa0) ^ 0x8000);
            g.write8(c.a[5] + 0x30, ~g.read8(c.a[5] + 0x30));
        });
        add(m, 0x14aa2, c -> registerPart(c, 0x10aee));
        add(m, 0x14dd0, c -> registerPart(c, 0x10af2));
        add(m, 0x14dde, c -> registerPart(c, 0x10af6));
        add(m, 0x14dec, c -> registerPart(c, 0x10afa));
        add(m, 0x14e1e, c -> { // the 5 parts $10AEA.. put on this object
            gatherParts(c.mem, c.a[5]);
            c.a[0] = 0x10afe;
            c.a[1] = c.mem.read32(0x10afa);
            c.d[0] = 0xffff; // moveq #4 then dbra
        });
        add(m, 0x14e46, LevelNatives::s5Sequencer);
        add(m, 0x1374e, c -> c.mem.write8(c.a[5] + 0x44, ~c.mem.read8(c.a[5] + 0x44)));
        add(m, 0x13b26, c -> c.mem.write16(c.a[5] + 0xa0, c.mem.read16(c.a[5] + 0xa0) ^ 0x8000));
        add(m, 0x13b50, c -> c.mem.write32(c.a[5] + 0x44, c.mem.read32(c.a[5] + 0x48)));
        add(m, 0x13b58, c -> { // the carried object +$44 moves with this one
            GameMemory g = c.mem;
            int carried = g.read32(c.a[5] + 0x44);
            if (carried == 0) {
                c.d[0] = 0;
            } else { // the new position, computed before the writes (as the registers hold it)
                c.a[0] = carried;
                c.d[0] = g.read32(c.a[5] + 0x28) + g.read32(carried + 0x20);
                c.d[1] = g.read32(c.a[5] + 0x2c) + g.read32(carried + 0x24);
            }
            jump(c, moveCarried(g, c.a[5]));
        });
        add(m, 0x13c5a, c -> { // drop the carried object
            GameMemory g = c.mem;
            int carried = g.read32(c.a[5] + 0x44);
            c.d[0] = carried;
            if (carried != 0) {
                g.write8(carried + 0x63, 0xff);
                g.write32(c.a[5] + 0x44, 0);
                c.a[0] = carried;
            }
        });
        add(m, 0x12610, c -> { // the object's particle position kept at $12D5E
            GameMemory g = c.mem;
            int rec = c.a[0];
            g.write16(0x12d5e, g.read16(rec + 0x38));
            g.write16(0x12d60, g.read16(rec + 0x3c));
            g.write32(rec + 2, 0);
            c.a[1] = 0x12d62;
        });
        add(m, 0x16b40, c -> {
            GameMemory g = c.mem;
            g.write16(c.a[5] + 2, g.read16(c.a[5] + 0x44));
            g.write16(c.a[5] + 6, g.read16(c.a[5] + 0x46));
        });
        add(m, 0x16db8, c -> { // +$44 = random
            c.d[0] = random(c.mem);
            c.d[1] = c.mem.read32(RND);
            c.a[0] = RND;
            c.mem.write16(c.a[5] + 0x44, c.d[0]);
        });
    }

    /** $14938...: the object's address kept at {@code ptr} (a boss part). */
    private static void registerPart(M68k c, int ptr) {
        c.mem.write32(ptr, c.a[5]);
        c.a[0] = ptr;
    }

    /** $14188: +$48 = the long +$44, +$44 = x, +$46 = the old word +$4A (returned). */
    private static int saveTurnPoint(GameMemory g, int obj) {
        int old = g.read16(obj + 0x4a);
        g.write32(obj + 0x48, g.read32(obj + 0x44));
        g.write16(obj + 0x44, g.read16(obj + 2));
        g.write16(obj + 0x46, old);
        return old;
    }

    /** $14E1E: this object is the brain ($10AFE); the 5 parts $10AEA.. put on it. */
    private static void gatherParts(GameMemory g, int obj) {
        g.write32(0x10afe, obj);
        g.write8(obj + 0x63, 0xff);
        for (int i = 0; i < 5; i++) {
            int part = g.read32(0x10aea + 4 * i);
            g.write16(part + 2, g.read16(obj + 2));
            g.write16(part + 6, g.read16(obj + 6));
            g.write8(part + 0x63, 0xff);
        }
    }

    /** $13B58: the carried object +$44 at this one's speed (position = start + speed); else $12602. */
    private static int moveCarried(GameMemory g, int obj) {
        int carried = g.read32(obj + 0x44);
        if (carried == 0) {
            return 0x12602;
        }
        int vx = g.read32(obj + 0x28), vy = g.read32(obj + 0x2c);
        g.write32(carried + 0x28, vx);
        g.write32(carried + 0x2c, vy);
        g.write32(carried + 2, vx + g.read32(carried + 0x20));
        g.write32(carried + 6, vy + g.read32(carried + 0x24));
        return KEEP;
    }

    /**
     * $14E46: stage 5 event dispatcher by $10ADA (a table of bra.w). Cases 0 (nothing) and 1
     * (the object $10AEA given two scripts, then $10ADA cleared) are ported; the others (the end
     * sequence) still run on the interpreter.
     */
    private static void s5Sequencer(M68k c) {
        GameMemory g = c.mem;
        c.d[0] = sw(c.d[0], g.read16(0x10ada));
        int entry = 0x14e4e + (short) c.d[0];
        int target = entry + 2 + (short) g.read16(entry + 2);
        switch (target) {
            case 0x14e9a -> {
            }
            case 0x14ea4 -> {
                c.a[1] = startPart0(g);
                c.a[0] = 0x10ada;
            }
            default -> Calls.call(c, target);
        }
    }

    /** $14EA4: the object $10AEA given the scripts $14F82 / $14FD0, $10ADA cleared. */
    private static int startPart0(GameMemory g) {
        int part0 = g.read32(0x10aea);
        g.write32(part0 + 0xc, 0x14f82);
        g.write32(part0 + 0x10, 0x14fd0);
        g.write16(0x10ada, 0);
        return part0;
    }

    /** $1249A / $124AA / $124F0 / $12500 adapter: d0.b = the flag, a1 = $16DB4 when set going. */
    private static void gate(M68k c, int flag, boolean opening) {
        int f = c.mem.read8(flag);
        c.d[0] = sb(c.d[0], f);
        if (setGate(c.mem, c.a[0], f, opening)) {
            c.a[1] = 0x16db4;
        }
    }

    /**
     * $1249A...: a gate (rec = its record) opens or closes with the flag byte (negative = go:
     * speed 7 when opening, else 0, and the script $16DB4, at rest).
     */
    private static boolean setGate(GameMemory g, int rec, int flag, boolean opening) {
        if ((flag & 0x80) == 0) {
            return false;
        }
        g.write16(rec + 0x40, opening ? 7 : 0);
        g.write32(rec + 0x14, 0x16db4);
        g.write32(rec + 2, 0);
        return true;
    }

    /** The map cell probed by $13368: its offset (the row product's upper word kept) and tile. */
    private record Cell(int offset, int tile) {
        /** The tile with the row product's upper word, as d1 holds it (attributes index). */
        int index() {
            return sw(offset, tile);
        }
    }

    /** $13368: the map cell at (x, y). */
    private static Cell probe(GameMemory g, int x, int y) {
        int offset = cellOffset(g, x, y);
        return new Cell(offset, g.read16(g.read32(MAP) + offset));
    }

    /** $13368: the cell's attributes $11 (or $13 when the object goes down or stays) not 0. */
    private static boolean blocked(GameMemory g, int obj, Cell cell) {
        int mask = (short) g.read16(obj + 0x2c) >= 0 ? 0x13 : 0x11;
        return (mask & g.read16(g.read32(ATTRS) + cell.index())) != 0;
    }

    /** $13300 adapter. */
    private static void pushBlockAdapter(M68k c) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        int image = g.read16(obj + 0xa);
        int vx = g.read16(obj + 0x28);
        Cell last = pushBlock(g, obj);
        boolean stoppedY = g.read8(obj + 0x9f) != 0, stoppedX = g.read8(obj + 0x9e) != 0;
        int d2 = sw(c.d[2], image), d3 = sw(c.d[3], image == 0x1a6 ? 0x1a4 : 0x1a6);
        if (stoppedY != stoppedX) { // exg d2,d3 at each stop
            int t = d2;
            d2 = d3;
            d3 = t;
        }
        c.d[2] = d2;
        c.d[3] = d3;
        c.d[0] = stoppedX ? vx : 0;
        c.d[1] = last.index();
        c.a[0] = g.read32(MAP);
        c.a[1] = g.read32(ATTRS);
    }

    /**
     * $13300: a block pushed by its speed: stopped against the map vertically then horizontally
     * (+$9F / +$9E set), its image +$A swapped between $1A6 and $1A4 at each stop. Returns the
     * last cell probed.
     */
    private static Cell pushBlock(GameMemory g, int obj) {
        g.write16(obj + 0x9e, 0);
        int image = g.read16(obj + 0xa);
        int other = image == 0x1a6 ? 0x1a4 : 0x1a6;
        boolean stopY = g.read8(0x12d56) != 0;
        if (!stopY) {
            stopY = blocked(g, obj, probe(g, g.read16(obj + 2) - g.read16(obj + 0x28), g.read16(obj + 6)));
        }
        if (stopY) {
            g.write8(0x12d56, 0);
            g.write16(obj + 6, g.read16(obj + 6) - g.read16(obj + 0x2c));
            g.write16(obj + 0x2c, 0);
            int t = image;
            image = other;
            other = t;
            g.write8(obj + 0x9f, 0xff);
        }
        Cell cell = probe(g, g.read16(obj + 2), g.read16(obj + 6) - g.read16(obj + 0x2c));
        if (blocked(g, obj, cell)) {
            g.write16(obj + 2, g.read16(obj + 2) - g.read16(obj + 0x28));
            g.write16(obj + 0x28, 0);
            int t = image;
            image = other;
            other = t;
            g.write8(obj + 0x9e, 0xff);
        }
        g.write16(obj + 0xa, image);
        return cell;
    }
}
