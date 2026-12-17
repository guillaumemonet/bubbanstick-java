package bubba.game;

import bubba.world.Actor;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.entity.natives.NativeContext;

/**
 * More object-script natives of the levels (set code), by level file id. Found with
 * {@link bubba.dev.NativeHunt} (every kind of object visited).
 * <p>
 * The routines are plain Java methods: the object and the script position in, the next script
 * position out ({@link LevelRoutines}).
 */
final class LevelNatives {

    /** The pull target (words): x $10ACE, y $10AD0. */
    private static final int TARGET_X = 0x10ace, TARGET_Y = 0x10ad0;
    /** The map (long pointer), the block attributes (long pointer), the map row size in bytes. */
    private static final int MAP = 0x10888, ATTRS = 0x10890, ROW_BYTES = 0x10a48;
    /** Stage 3: the floors' y (6 words). */
    private static final int FLOORS = 0x14abe;

    private LevelNatives() {
    }

    static void register(String fileId, LevelRoutines r) {
        switch (fileId) {
            case "5" -> stage2(r);
            case "3" -> stage3(r);
            case "6" -> stage5(r);
            default -> {
            }
        }
    }

    private static int absw(int v) {
        int s = (short) v;
        return s < 0 ? -s : s;
    }

    // ------------------------------------------------------------------ shared

    /** $12F70...: Bubba at the object's position, 32 lines lower. */
    private static void bubbaOn(GameMemory g, Actor obj) {
        g.bubba.x(obj.x());
        g.bubba.y(obj.y());
        g.bubba.py(g.bubba.py() + 0x20);
    }

    /** d0 clamped to +-$30 (as moveq then move.w leave it), 0 when d0 = 0. */
    private static int clamp(int d0) {
        int v = (short) d0;
        if (v > 0) {
            return Math.min(v, 0x30);
        }
        return Math.max(v, -0x30);
    }

    private static boolean arrived(int dx, int dy) {
        return (dx & 0xffff) == 0 && (dy & 0xffff) == 0;
    }

    /** The object and Bubba get the speeds towards the target, at most $30 a frame. */
    private static void pullSpeeds(GameMemory g, Actor obj, int dx, int dy) {
        int vx = clamp(dx) << 16, vy = clamp(dy) << 16;
        obj.vx(vx);
        g.bubba.vx(vx);
        obj.vy(vy);
        g.bubba.vy(vy);
    }

    /** Bubba grabbed by the object: the flags $10ACA / $10ACB / $10ABA, the object's +$63. */
    private static void grabHero(GameMemory g, Actor obj) {
        obj.kept(0xff);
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

    private static void stage2(LevelRoutines r) {
        r.script(0x12694, LevelNatives::s2Pull);
        r.action(0x12f5c, (m, o) -> { // $10AD8 = 1, 2, 3, 1...
            int next = (m.read8(0x10ad8) + 1) & 3;
            m.write8(0x10ad8, next == 0 ? 1 : next);
        });
        r.action(0x12f70, (m, o) -> { // Bubba grabbed by the object: camera on it
            grabHero(m, o);
            bubbaOn(m, o);
        });
        r.action(0x130a6, (m, o) -> { // the switch $10AD3 + n set (n = $10AD8)
            int n = (byte) m.read8(0x10ad8);
            if (n != 0) {
                m.write8(0x10ad3 + n, 0xff);
            }
        });
        r.action(0x131a2, (m, o) -> {
            m.write8(0x10ad9, 0xff);
            m.write8(0x12c65, 0);
        });
        r.action(0x13578, LevelNatives::nextFromTable);
    }

    /** $12694: object and Bubba moved together towards the point $10ACE / $10AD0 (max $30). */
    private static int s2Pull(NativeContext c, Actor obj, int next) {
        GameMemory g = c.ram;
        int dx = g.read16(TARGET_X) - obj.px(), dy = g.read16(TARGET_Y) - obj.py();
        if (arrived(dx, dy)) {
            g.write8(0x10aba, 0);
            g.write8(0x10acc, 0);
            g.camera.vx(0);
            next = 0x12680;
        }
        pullSpeeds(g, obj, dx, dy);
        return next;
    }

    /**
     * $13578: the next entry (index byte $12C4F, counting up) of the table $135A6: type +$5C
     * and x speed +$28 (words), y speed -8, +$A0 = (type - 3) * 8 + $48.
     */
    private static void nextFromTable(GameMemory g, Actor obj) {
        int index = g.read8(0x12c4f);
        g.write8(0x12c4f, index + 1);
        int k = (short) ((byte) index << 2);
        int type = (short) g.read16(0x135a6 + k); // movem.w $135A6(pc, d0.w) (shown $135A4)
        int speed = (short) g.read16(0x135a8 + k);
        obj.type(type);
        obj.pvx(speed);
        obj.pvy(0xfff8);
        obj.spriteBase(((type - 3) << 3) + 0x48);
    }

    // ------------------------------------------------------------------ stage 3

    private static void stage3(LevelRoutines r) {
        r.script(0x12530, LevelNatives::s3Pull);
        r.action(0x12758, LevelNatives::cameraOn);
        r.action(0x1277c, (m, o) -> { // Bubba's speed = the object's
            m.bubba.vx(o.vx());
            m.bubba.vy(o.vy());
        });
        r.action(0x13842, (m, o) -> o.flags(o.flags() ^ 4));
        r.action(0x13b66, (m, o) -> {
            m.write8(0x12ea0, 0);
            grabHero(m, o);
            bubbaOn(m, o);
        });
        r.action(0x13f3e, LevelNatives::storeSwitch);
        r.action(0x144a8, (m, o) -> { // the speeds kept in +$50 and +$44
            o.behaviourReturn(o.vx());
            o.varLong(o.vy());
        });
        r.action(0x144b6, (m, o) -> { // bounce: -7/8 of the speed kept in +$44
            int v = -o.varLong();
            o.vy(v - (v >> 3));
        });
        r.script(0x1475e, (c, o, next) -> blockBelowHasBit2(c.ram, o) ? 0x14720 : next);
        r.action(0x14794, LevelNatives::turnToBubba);
        r.action(0x14b26, LevelNatives::rideCarrier);
        r.action(0x14c00, LevelNatives::nextFloor);
        r.script(0x14d10, LevelNatives::callLift);
        r.script(0x14fe6, LevelNatives::landOnIfAbove);
        r.script(0x1502a, LevelNatives::releaseIfLevel);
        r.action(0x15062, LevelNatives::turnIfBehind);
        r.action(0x15198, (m, o) -> o.vx((o.vx() >> 1) & ~0xff));
        r.action(0x151a6, (m, o) -> { // faces as the object +$44, which keeps this one
            Actor other = m.actor(o.varLong());
            o.facing(other.facing());
            o.spriteBase(other.spriteBase());
            other.varLong(o.address);
        });
        r.action(0x15440, (m, o) -> m.write32(0x10aee, o.address));
        r.action(0x1574c, (m, o) -> o.varByte(allSwitchesSet(m) ? 0xff : 0));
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
    private static void s3Release(Actor other) {
        other.facing(0);
        other.spriteBase(0);
        other.sprite(0xffff);
    }

    /** $12530: like stage 2's pull, then the script by $12EA0 when arrived. */
    private static int s3Pull(NativeContext c, Actor obj, int next) {
        GameMemory g = c.ram;
        int dx = g.read16(TARGET_X) - obj.px(), dy = g.read16(TARGET_Y) - obj.py();
        if (arrived(dx, dy)) {
            g.camera.vx(0);
            g.write8(0x10acd, 0);
            int mode = g.read8(0x12ea0);
            if (mode == 0) {
                next = 0x1252e;
                g.write8(0x10aba, 0);
                g.write8(0x10acc, 0);
            } else {
                int v = (byte) (mode - 2);
                next = v < 0 ? 0x125c8 : v == 0 ? 0x12612 : 0x12666;
            }
        }
        pullSpeeds(g, obj, dx, dy);
        return next;
    }

    /** $12758: Bubba and the camera $CADA on the object (y + $10, the camera - $12 when +$44). */
    private static void cameraOn(GameMemory g, Actor obj) {
        g.bubba.x(obj.x());
        g.bubba.y(obj.y());
        g.bubba.py(g.bubba.py() + 0x10);
        g.write32(0xcade, g.bubba.y());
        g.write32(0xcada, g.bubba.x());
        if (obj.varByte() != 0) {
            g.write16(0xcada, g.read16(0xcada) - 0x12);
        }
    }

    /** $13F3E: the byte +$44 into the switch table $12E95 at +$46; +$45 = changed. */
    private static void storeSwitch(GameMemory g, Actor obj) {
        int slot = 0x12e95 + (short) obj.var2();
        int value = obj.varByte();
        boolean same = value == g.read8(slot);
        obj.var1Byte(same ? 0 : 0xff);
        if (!same) {
            g.write8(slot, value);
        }
    }

    /** $1475E: the block under the object (the row below its y - 1) has attribute bit 2. */
    private static boolean blockBelowHasBit2(GameMemory g, Actor obj) {
        int cell = cellOffset(g, obj.px(), obj.py() - 1);
        int tile = g.read16(g.read32(MAP) + cell + (short) g.read16(ROW_BYTES));
        return (g.read8(g.read32(ATTRS) + sw(cell, tile) + 1) & 4) != 0;
    }

    /**
     * $14794: standing on something, with Bubba above and on the side the object faces away
     * from (+$86 / +$30): animation $14834.
     */
    private static void turnToBubba(GameMemory g, Actor obj) {
        boolean above = (short) ((short) g.bubba.py() - (short) obj.py()) < 0;
        if (obj.landed() != 0 && above && (short) ((byte) obj.facing() ^ obj.dx()) < 0) {
            obj.animation(0x14834);
            obj.varLong(0);
        }
    }

    /** $14B26: carried by the object $10AEA (its speeds); its byte +$A2 + (+$46) set. */
    private static void rideCarrier(GameMemory g, Actor obj) {
        Actor carrier = g.actor(g.read32(0x10aea));
        obj.vx(carrier.vx());
        obj.vy(carrier.vy());
        carrier.byteAt((short) obj.var2() + 0xa2, 0xff);
    }

    /** $14C00: the floor of $14ABE above (+$45 negative) or below the object: lift target. */
    private static void nextFloor(GameMemory g, Actor obj) {
        int y = obj.py();
        int floor = (byte) obj.var1Byte() < 0 ? floorAbove(g, y) : floorBelow(g, y);
        if (floor >= 0) {
            setLiftTarget(g, floor);
        }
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
    private static int callLift(NativeContext c, Actor obj, int next) {
        GameMemory g = c.ram;
        int nearest = nearestFloor(g, obj.py());
        Actor lift = g.actor(g.read32(0x10aea));
        if (nearest >= 0 && g.read16(FLOORS + 2 * nearest) == lift.py() && g.read8(0x12ea3) != 0) {
            return 0x14d0a;
        }
        g.write8(0x12ea2, 1);
        g.write16(0x10ada, obj.px());
        g.write16(0x10adc, obj.py());
        return next;
    }

    /**
     * $14FE6: unless the object +$44 is busy (+$64), released and the script $14FB6 when it is
     * 12 above within 12 in x, else the script $14F5A.
     */
    private static int landOnIfAbove(NativeContext c, Actor obj, int next) {
        Actor other = c.ram.actor(obj.varLong());
        if (other.landed() != 0) {
            return next;
        }
        if ((short) absw(other.px() - obj.px()) > 0xc || (short) (other.py() - obj.py()) != -12) {
            return 0x14f5a;
        }
        s3Release(other);
        return 0x14fb6;
    }

    /** The bottom of an object: y + $16 + $1A. */
    private static int bottom(Actor obj) {
        return obj.py() + obj.boxY() + obj.boxHeight();
    }

    /** $1502A: the object +$44 within 12 in x and at the same bottom: released, script $14FE0. */
    private static int releaseIfLevel(NativeContext c, Actor obj, int next) {
        Actor other = c.ram.actor(obj.varLong());
        if ((short) absw(other.px() - obj.px()) > 0xc || (short) (bottom(other) - bottom(obj)) != 0) {
            return next;
        }
        s3Release(other);
        return 0x14fe0;
    }

    /** $15062: turn round (+$A0 bit 15, +$30 negated) when the object +$44 is behind. */
    private static void turnIfBehind(GameMemory g, Actor obj) {
        Actor other = g.actor(obj.varLong());
        int dx = other.px() - obj.px();
        if ((short) ((byte) obj.facing() ^ dx) < 0) {
            obj.spriteBase(obj.spriteBase() ^ 0x8000);
            obj.facing(-obj.facing());
        }
    }

    // ------------------------------------------------------------------ stage 5

    private static void stage5(LevelRoutines r) {
        Stage5Boss.register(r);
        r.particle(0x1249a, (m, p) -> setGate(m, p, 0x12d50, true));
        r.particle(0x124aa, (m, p) -> setGate(m, p, 0x12d50, false));
        r.particle(0x124f0, (m, p) -> setGate(m, p, 0x12d51, true));
        r.particle(0x12500, (m, p) -> setGate(m, p, 0x12d51, false));
        r.particle(0x12610, (m, p) -> { // the particle's position kept at $12D5E
            m.write16(0x12d5e, m.read16(p + 0x38));
            m.write16(0x12d60, m.read16(p + 0x3c));
            m.write32(p + 2, 0);
        });
        r.action(0x13300, LevelNatives::pushBlock);
        r.action(0x13536, (m, o) -> o.carrierRef(o.vy()));
        r.action(0x1353e, (m, o) -> o.vy(o.carrierRef()));
        r.action(0x135b4, (m, o) -> o.boxX(-o.boxX()));
        r.action(0x135ba, (m, o) -> o.facing(m.actor(o.varLong()).facing()));
        r.action(0x135c6, (m, o) -> { // the speeds of the object +$44
            Actor other = m.actor(o.varLong());
            o.vx(other.vx());
            o.vy(other.vy());
        });
        r.action(0x14188, LevelNatives::saveTurnPoint);
        r.action(0x1419e, (m, o) -> o.varLong(o.carrierRef()));
        r.action(0x144ee, (m, o) -> { // stops, behaviour $1476C, the last one kept
            o.behaviourReturn(o.behaviour());
            o.behaviour(0x1476c);
            o.vx(0);
        });
        r.action(0x14502, (m, o) -> o.behaviour(o.behaviourReturn()));
        r.action(0x14938, (m, o) -> m.write32(0x10aea, o.address)); // the boss parts
        r.action(0x14aa2, (m, o) -> m.write32(0x10aee, o.address));
        r.action(0x14dd0, (m, o) -> m.write32(0x10af2, o.address));
        r.action(0x14dde, (m, o) -> m.write32(0x10af6, o.address));
        r.action(0x14dec, (m, o) -> m.write32(0x10afa, o.address));
        r.action(0x14e1e, LevelNatives::gatherParts);
        r.action(0x14940, (m, o) -> { // turns round
            o.spriteBase(o.spriteBase() ^ 0x8000);
            o.facing(~o.facing());
        });
        r.action(0x1374e, (m, o) -> o.varByte(~o.varByte()));
        r.action(0x13b26, (m, o) -> o.spriteBase(o.spriteBase() ^ 0x8000));
        r.action(0x13b50, (m, o) -> o.varLong(o.carrierRef()));
        r.script(0x13b58, LevelNatives::moveCarried);
        r.action(0x13c5a, (m, o) -> { // drop the carried object
            Actor carried = m.actor(o.varLong());
            if (carried.exists()) {
                carried.kept(0xff);
                o.varLong(0);
            }
        });
        r.action(0x16b40, (m, o) -> {
            o.px(o.var());
            o.py(o.var2());
        });
        r.action(0x16db8, (m, o) -> o.var(random(m)));
    }

    /** $14188: +$48 = the long +$44, +$44 = x, +$46 = the old word +$4A. */
    private static void saveTurnPoint(GameMemory g, Actor obj) {
        int old = obj.carrierRefLow();
        obj.carrierRef(obj.varLong());
        obj.var(obj.px());
        obj.var2(old);
    }

    /** $14E1E: this object is the brain ($10AFE); the 5 parts $10AEA.. put on it. */
    private static void gatherParts(GameMemory g, Actor obj) {
        g.write32(0x10afe, obj.address);
        obj.kept(0xff);
        for (int i = 0; i < 5; i++) {
            Actor part = g.actor(g.read32(0x10aea + 4 * i));
            part.px(obj.px());
            part.py(obj.py());
            part.kept(0xff);
        }
    }

    /** $13B58: the carried object +$44 at this one's speed (position = start + speed); else $12602. */
    private static int moveCarried(NativeContext c, Actor obj, int next) {
        Actor carried = c.ram.actor(obj.varLong());
        if (!carried.exists()) {
            return 0x12602;
        }
        int vx = obj.vx(), vy = obj.vy();
        carried.vx(vx);
        carried.vy(vy);
        carried.x(vx + carried.lastX());
        carried.y(vy + carried.lastY());
        return next;
    }

    /**
     * $1249A / $124AA / $124F0 / $12500: a gate (particle p) opens or closes with the flag byte
     * (negative = go: speed 7 when opening, else 0, and the motion $16DB4, no callback).
     */
    private static void setGate(GameMemory g, int p, int flag, boolean opening) {
        if ((byte) g.read8(flag) < 0) {
            g.write16(p + 0x40, opening ? 7 : 0);
            g.write32(p + 0x14, 0x16db4);
            g.write32(p + 2, 0);
        }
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
    private static boolean blocked(GameMemory g, Actor obj, Cell cell) {
        int mask = (short) obj.pvy() >= 0 ? 0x13 : 0x11;
        return (mask & g.read16(g.read32(ATTRS) + cell.index())) != 0;
    }

    /**
     * $13300: a block pushed by its speed: stopped against the map vertically then horizontally
     * (+$9F / +$9E set), its image +$A swapped between $1A6 and $1A4 at each stop.
     */
    private static void pushBlock(GameMemory g, Actor obj) {
        obj.mapHits(0);
        int image = obj.sprite();
        int other = image == 0x1a6 ? 0x1a4 : 0x1a6;
        boolean stopY = g.read8(0x12d56) != 0;
        if (!stopY) {
            stopY = blocked(g, obj, probe(g, obj.px() - obj.pvx(), obj.py()));
        }
        if (stopY) {
            g.write8(0x12d56, 0);
            obj.py(obj.py() - obj.pvy());
            obj.pvy(0);
            int t = image;
            image = other;
            other = t;
            obj.floorHit(0xff);
        }
        if (blocked(g, obj, probe(g, obj.px(), obj.py() - obj.pvy()))) {
            obj.px(obj.px() - obj.pvx());
            obj.pvx(0);
            image = other;
            obj.wallHit(0xff);
        }
        obj.sprite(image);
    }
}
