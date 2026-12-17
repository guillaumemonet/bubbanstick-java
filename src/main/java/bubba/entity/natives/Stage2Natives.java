package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.world.Actor;

import java.util.Map;

import static bubba.entity.natives.NativeContext.SET;

/**
 * Native routines of stage 2 (set2.bin), ported from the 68k code. Addresses are offsets in the
 * stage's set*.bin (loaded at $108EE); see Stage1Natives for the conventions.
 */
final class Stage2Natives {

    /** Level variables of set2.bin (absolute addresses). */
    private static final int FRAME_COUNTER = SET + 0x21c;  // word, cycles (used for blinking)
    private static final int OBJECT_LIST = SET + 0x1be;    // long -> word count, then object pointers
    private static final int ROW_BYTES = SET + 0x15a;      // $10A48: bytes per map row
    private static final int MAP_PTR = 0x10888;            // (L_10888) map, cells = block table offsets
    private static final int BLOCKS_PTR = 0x10890;         // (L_10890) block table, attribute word at +0

    private Stage2Natives() {
    }

    static void register(Map<Integer, NativeRoutine> r) {
        r.put(0x21dc, Stage2Natives::walkerWatch);
        r.put(0x220c, Stage2Natives::walkerStep);
        r.put(0x3638, Stage2Natives::blinkCountdown);
        r.put(0x364a, Stage2Natives::blink);
        r.put(0x36d8, Stage2Natives::verticalCrawler);
        r.put(0x38a8, Stage2Natives::grabObject);
        r.put(0x3abe, Stage2Natives::blinkDC);
        r.put(0x5174, Stage2Natives::heldByHero);
        r.put(0x538c, Stage2Natives::flag2369Is4);
        r.put(0x54a4, Stage2Natives::savePosition);
        r.put(0x5504, Stage2Natives::restorePosition);
        r.put(0x551c, Stage2Natives::storeXInTable);
        r.put(0x5618, Stage2Natives::random44);
        r.put(0x12da2 - SET, (c, o, a4) -> {
            o.facing(c.ram.read8(0x12c64));
            return a4;
        });
        r.put(0x12daa - SET, Stage1Natives::ySpeedFromVar);
        r.put(0x12dea - SET, Stage2Natives::chaseBubba);
        r.put(0x133dc - SET, (c, o, a4) -> {
            if (o.ridden() != 0) {
                c.ram.write8(0x10a67, o.facing());
            }
            return a4;
        });
        r.put(0x13522 - SET, (c, o, a4) -> {
            boolean free = (o.mark69() | o.landed()) == 0;
            o.mark69(0);
            return free ? 0x13510 : a4;
        });
        r.put(0x139f6 - SET, (c, o, a4) -> {
            o.sprite((c.ram.read8(CHOICE) + 0x6f) * 2);
            return a4;
        });
        r.put(0x13a10 - SET, (c, o, a4) -> { // the next of 5 choices
            int v = (byte) (c.ram.read8(CHOICE) + 1);
            c.ram.write8(CHOICE, v >= 5 ? 0 : v);
            return a4;
        });
        r.put(0x13b36 - SET, (c, o, a4) -> {
            c.ram.write8(CHOSEN, c.ram.read8(CHOICE));
            return a4;
        });
        r.put(0x13b94 - SET, Stage2Natives::catchBubba);
        r.put(0x13c1a - SET, Stage2Natives::carryBubbaAway);
        r.put(0x13c50 - SET, Stage2Natives::carryStep);
        r.put(0x13d6e - SET, (c, o, a4) -> {
            o.var(o.px());
            o.var2(o.py() - 0x18);
            return a4;
        });
        r.put(0x13db2 - SET, Stage2Natives::flyToTarget);
        r.put(0x13e42 - SET, (c, o, a4) -> {
            c.ram.write8(0x12c52, c.ram.read8(0x12c52) + 1);
            return a4;
        });
        r.put(0x140b2 - SET, (c, o, a4) -> {
            o.varByte(-o.varByte());
            return a4;
        });
        r.put(0x141d2 - SET, (c, o, a4) -> { // the object +$44 disappears
            Actor other = c.ram.actor(o.varLong());
            other.sprite(0xffff);
            other.animation(VANISH);
            return a4;
        });
        r.put(0x14298 - SET, Stage2Natives::drawDoor);
        r.put(0x144c8 - SET, (c, o, a4) -> {
            c.ram.write32(0x1112a, o.address);
            c.ram.write8(0x1112e, o.varByte());
            return a4;
        });
        r.put(0x14522 - SET, Stage2Natives::anotherDelay);
        r.put(0x14a3c - SET, (c, o, a4) -> {
            o.varLong(o.vy());
            return a4;
        });
        r.put(0x14a44 - SET, Stage2Natives::bounce);
        r.put(0x14aae - SET, (c, o, a4) -> o.varLong());
        r.put(0x14ab4 - SET, (c, o, a4) -> touchedWhileCaught(c, o, a4, 0x14ad8));
        r.put(0x14ef2 - SET, (c, o, a4) -> touchedWhileCaught(c, o, a4, 0x14f9c));
        r.put(0x153cc - SET, (c, o, a4) -> touchedWhileCaught(c, o, a4, 0x153f0));
        r.put(0x15700 - SET, (c, o, a4) -> touchedWhileCaught(c, o, a4, 0x15724));
        r.put(0x14b8a - SET, Stage2Natives::createOnce);
        r.put(0x14e52 - SET, Stage2Natives::removeType7E);
        r.put(0x14e80 - SET, (c, o, a4) -> {
            o.vx(-o.animationReturn());
            return a4;
        });
        r.put(0x14e98 - SET, (c, o, a4) -> {
            o.animationReturn(o.vx());
            o.varLong(o.vy());
            return a4;
        });
        r.put(0x14ea6 - SET, (c, o, a4) -> { // bounces at half the speed kept in +$44
            if (o.floorHit() != 0) {
                o.vy(-((o.varLong() >> 1) & 0xffff0000));
            }
            return a4;
        });
        r.put(0x14ebc - SET, Stage2Natives::stixAbove);
        r.put(0x14ffc - SET, (c, o, a4) -> { // Bubba's speed, his carrier's included
            o.var(c.ram.bubba.pvx() + (c.ram.bubba.carryX() >>> 16));
            return a4;
        });
        r.put(0x1500a - SET, (c, o, a4) -> { // +$44 set one time out of 3
            int n = (byte) c.ram.read8(0x12c50) - 1;
            o.varByte(n <= 0 ? 0xff : 0);
            c.ram.write8(0x12c50, n <= 0 ? 3 : n);
            return a4;
        });
        r.put(0x1529e - SET, (c, o, a4) -> {
            o.varLong(o.vx());
            o.animationReturn(o.vy());
            return a4;
        });
        r.put(0x152ac - SET, (c, o, a4) -> { // bounces at the speeds kept by $1529E
            if (o.wallHit() != 0) {
                o.vx(-o.varLong());
            }
            if (o.floorHit() != 0) {
                o.vy(-o.animationReturn());
            }
            return a4;
        });
        r.put(0x152ce - SET, Stage2Natives::aimAtBubba);
        r.put(0x1538c - SET, (c, o, a4) -> {
            o.vx(((short) o.pvx() >> 1) << 16);
            return a4;
        });
        r.put(0x15452 - SET, (c, o, a4) -> {
            o.px(o.var());
            o.py(o.var2());
            return a4;
        });
        r.put(0x15e9c - SET, Stage2Natives::pushes);
        CommonNatives.register(r, 0x20aa);
    }

    // ------------------------------------------------------------------ type 16: walker

    /**
     * $21DC (type 16, idle): Bubba close (-124 < $88 < 80, -160 < $86 < 160)? face him
     * (+$30 = $86 < 0) and go to the walking script $2170, else stay in the idle loop $2164.
     */
    static int walkerWatch(NativeContext c, Actor o, int a4) {
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -124 || dy >= 80 || dx <= -160 || dx >= 160) {
            return SET + 0x2164;
        }
        o.facing(dx < 0 ? 0xff : 0);                       // tst.w / smi
        return SET + 0x2170;
    }

    /**
     * $220C (type 16, walking): same logic as stage 1's $1940 (back to idle when Bubba is far,
     * turn around on a wall hit, when Bubba is close behind, at a platform edge or in front of
     * a wall), with stage 2 script addresses. The map is read from memory with the exact 68k
     * register arithmetic (word add after mulu, d1.l index keeping the upper word).
     */
    static int walkerStep(NativeContext c, Actor o, int a4) {
        if (o.landed() == 0 || o.var2Byte() != 0) {
            return walkExit(o);                                    // $22FC
        }
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -164 || dy >= 120 || dx <= -256 || dx >= 256) { // $223A: far
            o.vx(0);
            o.vy(0);
            setAnim(o, SET + 0x2108);
            return SET + 0x2164;
        }
        if (o.wallHit() != 0) {                                // $225E: wall hit
            o.facing(~o.facing());
            return walkExit(o);
        }
        int face = (byte) o.facing();
        // $2266: Bubba behind, |dx| <= $58 (neg.w of $8000 stays negative) and dy < 40
        if ((((short) face ^ dx) & 0x8000) != 0) {
            int ad = (short) (dx < 0 ? -dx : dx);
            if (ad <= 0x58 && dy < 0x28) {
                return turn(o);
            }
        }
        // $2286: test only in the half of the block facing the walking direction
        int xl = (o.px() & 15) - 8;
        if (face < 0 ? xl >= 0 : xl < 0) {
            return walkExit(o);
        }
        GameMemory m = c.ram;
        int d0 = (short) (face * 4);                               // ext.w + asl.w #2: 0 or -4
        int rb = m.read16(ROW_BYTES);
        int d1 = cellOffset(m, o.px(), (o.py() - 1) & 0xffff);
        int a0 = m.read32(MAP_PTR) + d1;
        int a1 = m.read32(BLOCKS_PTR);
        int a2 = a0;
        a0 += (short) rb;                                          // row below
        d1 = (d1 & 0xffff0000) | m.read16(a0);
        if ((m.read8(a1 + d1 + 1) & 4) != 0) {                     // $230C: special block below
            return face < 0 ? SET + 0x21a0 : SET + 0x21be;
        }
        d1 = (d1 & 0xffff0000) | m.read16(a0 + 2 + d0);
        if ((m.read16(a1 + d1) & 0x13) == 0) {
            return turn(o);                                        // no ground ahead
        }
        for (int k = 0; k < 4; k++) {                              // $22E0 dbne loop
            d1 = (d1 & 0xffff0000) | m.read16(a2);
            a2 += 2 + d0;
            if ((m.read16(a1 + d1) & 0x11) != 0) {
                return turn(o);                                    // wall ahead
            }
        }
        return walkExit(o);
    }

    /** $22F0: st $46, anim $2118, then exit. */
    private static int turn(Actor o) {
        o.var2Byte(0xff);
        setAnim(o, SET + 0x2118);
        return walkExit(o);
    }

    /** $22FC: walking script left $2188 / right $2194. */
    private static int walkExit(Actor o) {
        return (byte) o.facing() < 0 ? SET + 0x2188 : SET + 0x2194;
    }

    /** $224A: +$0C = animation script, clear +$34 / +$32. */
    private static void setAnim(Actor o, int script) {
        o.animation(script);
        o.animationTimer(0);
        o.animationLoop(0);
    }

    /**
     * Map byte offset of the cell holding pixel (x, y) as the 68k computes it: (y asr 4) mulu
     * row bytes, then add.w of (x asr 4) * 2 into the low word only.
     */
    private static int cellOffset(GameMemory m, int xWord, int yWord) {
        int row = ((short) yWord >> 4) & 0xffff;
        int d1 = (int) ((long) row * m.read16(ROW_BYTES));        // mulu.w
        int col = (((short) xWord >> 4) * 2) & 0xffff;
        return (d1 & 0xffff0000) | ((d1 + col) & 0xffff);
    }

    // ------------------------------------------------------------------ blinking sprites

    /**
     * $3638 (type 95, anim): +$44 = (+$44 >= 10 signed) ? $FF : 0; when below 10, clear the
     * level byte $2370; then the blink of $364A.
     */
    static int blinkCountdown(NativeContext c, Actor o, int a4) {
        boolean ge = (byte) o.varByte() >= 10;
        o.varByte(ge ? 0xff : 0);
        if (!ge) {
            c.ram.write8(SET + 0x2370, 0);
        }
        return blink(c, o, a4);
    }

    /**
     * $364A (types 97-111, anim): sprite +$0A = +$46, except when +$44 is set: then hidden ($FFFF)
     * during the first half of each 32-frame cycle of the counter $21C.
     */
    static int blink(NativeContext c, Actor o, int a4) {
        if (o.varByte() != 0 && (c.ram.read16(FRAME_COUNTER) & 0x1f) < 0x10) {
            o.sprite(0xffff);
        } else {
            o.sprite(o.var2());
        }
        return a4;
    }

    /** $3ABE (types 121-124, anim): sprite +$0A = $DC or hidden ($FFFF) when (counter & 31) < 10. */
    static int blinkDC(NativeContext c, Actor o, int a4) {
        o.sprite((c.ram.read16(FRAME_COUNTER) & 0x1f) < 10 ? 0xffff : 0xdc);
        return a4;
    }

    // ------------------------------------------------------------------ types 112-115

    /**
     * $36D8 (types 112-115, behaviour): crawler moving vertically (+$44 < 0 = up, else down) and
     * facing +$45. Probes the map cell ahead (x +-16, or +-24 when going up) at the leading edge
     * (y + $16 [+ $1A] +- 1); +$2C = direction (1 / -1). When that cell is empty (attribute & $13
     * going down, & $11 going up), or when one of the two cells beyond it (in the moving
     * direction's opposite) is a wall (& $11), the horizontal direction +$45 is negated.
     */
    static int verticalCrawler(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int d0 = (byte) o.var1Byte() < 0 ? -16 : 16;
        boolean up = (byte) o.varByte() < 0;
        if (up) {
            d0 += d0 >> 1;
        }
        d0 = (d0 + o.px()) & 0xffff;
        int d1 = o.py() + o.boxY();
        int d2;
        if (!up) {
            d1 += o.boxHeight();
            d2 = 1;
        } else {
            d2 = -1;
        }
        d1 = (d1 + d2) & 0xffff;
        o.pvy(d2);
        // $373A
        int off = cellOffset(m, d0, d1);
        int a0 = m.read32(MAP_PTR) + off;
        d1 = (off & 0xffff0000) | m.read16(a0);
        int a1 = m.read32(BLOCKS_PTR);
        int mask = (short) o.pvy() < 0 ? 0x11 : 0x13;
        if ((m.read16(a1 + d1) & mask) != 0) {
            int d3 = (short) m.read16(ROW_BYTES);
            if (d2 >= 0) {
                d3 = (short) -d3;
            }
            boolean wall = false;
            for (int k = 0; k < 2 && !wall; k++) {                 // $3722 dbne d4 (2 cells)
                d1 = (d1 & 0xffff0000) | m.read16(a0 + d3);
                d3 = (short) (d3 + d3);
                wall = (m.read16(a1 + d1) & 0x11) != 0;
            }
            if (!wall) {
                return a4;
            }
        }
        o.var1Byte(-o.var1Byte());                        // $3734 neg.b
        return a4;
    }

    // ------------------------------------------------------------------ type 116

    /**
     * $38A8 (type 116, anim): look in the object list ($1BE) for the first object of type $A6;
     * when it stands exactly at (x $833, y $2A0), keep it in +$44, stop it (+$54, +$10 = 0),
     * set +$63 and go to $381A.
     */
    static int grabObject(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int a0 = m.read32(OBJECT_LIST);
        int n = m.read16(a0);
        // n = 0 makes the 68k compare a stale a1: treated as "not found" (never happens in game)
        int a1 = 0;
        boolean found = false;
        for (int k = 0; k < n; k++) {
            a1 = m.read32(a0 + 2 + 4 * k);
            if (m.read16(a1 + 0x5c) == 0xa6) {
                found = true;
                break;
            }
        }
        if (!found || m.read16(a1 + 2) != 0x833 || m.read16(a1 + 6) != 0x2a0) {
            return a4;
        }
        o.varLong(a1);
        m.write32(a1 + 0x54, 0);
        m.write32(a1 + 0x10, 0);
        o.kept(0xff);
        return SET + 0x381a;
    }

    // ------------------------------------------------------------------ other types

    /** $5174 (type 146): +$44 = $FF when bit 6 of $1750B is set and (long $17506) is this object. */
    static int heldByHero(NativeContext c, Actor o, int a4) {
        boolean held = (c.ram.read8(0x1750b) & 0x40) != 0 && c.ram.read32(0x17506) == o.address;
        o.varByte(held ? 0xff : 0);
        return a4;
    }

    /** $538C (type 154): +$63 = (level byte $2369 == 4) ? $FF : 0. */
    static int flag2369Is4(NativeContext c, Actor o, int a4) {
        o.kept(c.ram.read8(SET + 0x2369) == 4 ? 0xff : 0);
        return a4;
    }

    /** $54A4 (type 157): save the position (+$44 = x, +$46 = y). */
    static int savePosition(NativeContext c, Actor o, int a4) {
        o.var(o.px());
        o.var2(o.py());
        return a4;
    }

    /** $5504 (type 157): back to the saved position, +$9D = 2, timer +$3A = 0. */
    static int restorePosition(NativeContext c, Actor o, int a4) {
        o.px(o.var());
        o.py(o.var2());
        o.strength(2);
        o.timer(0);
        return a4;
    }

    /** $551C (type 133 behaviour, 169 anim): level table word at $1EC + (signed) +$46 = x. */
    static int storeXInTable(NativeContext c, Actor o, int a4) {
        c.ram.write16(SET + 0x1ec + (short) o.var2(), o.px());
        return a4;
    }

    /** $5618 (types 31, 127-129, 135, 143, 144, 160, 190): +$44 = random word. */
    static int random44(NativeContext c, Actor o, int a4) {
        o.var(c.random());
        return a4;
    }

    // ------------------------------------------------------------------ routines named by rare scripts

    /** Byte 0-4 that turns, and the one kept when chosen. */
    private static final int CHOICE = 0x12c55, CHOSEN = 0x12c57;
    /** Bubba caught (byte), by this object (long), carried to (x, y) (words). */
    private static final int CAUGHT = 0x1112f, CATCHER = 0x11130, CARRY_X = 0x11134, CARRY_Y = 0x11136;
    /** Animation script of an object that disappears. */
    private static final int VANISH = 0x14e8c;

    /**
     * $12DEA: the object chases Bubba: y speed limits from the distance (table $12E78) and his
     * speed, one of 4 scripts by direction. When it reaches him: object $BA created once ($12C54).
     */
    static int chaseBubba(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        bubba.world.Bubba b = m.bubba;
        if (m.read8(CAUGHT) == 0 && m.read8(0x12c54) == 0) {
            if (m.read16(0xbda4) == 0x34) { // Bubba is dying
                o.landed(0);
            } else if (CommonNatives.meetsBubba(m, o)) {
                b.timer(5);
                if (c.spawn(o, 0xba) != null) {
                    m.write8(0x12c54, 0xff);
                }
            }
        }
        int dx = (short) (b.px() - o.px());
        int dy = (short) (b.py() + o.var2() - o.py());
        CommonNatives.limitY(o, CommonNatives.byDistance(m, 0x12e78, dy) + CommonNatives.speed(b.pvy()));
        return CommonNatives.quadrant(0x12dba, dx, dy);
    }

    /** $13B94: Bubba caught by the object, to be carried to the place chosen (table $13BAC). */
    static int catchBubba(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        m.write8(CAUGHT, 0xff);
        m.write32(CATCHER, o.address);
        m.write32(CARRY_X, m.read32(0x13bac + 4 * m.read8(CHOSEN)));
        m.write8(0x11138, 0);
        return a4;
    }

    /** $13C1A: Bubba caught, to be carried to the next x of the table $13C46 (5 places), y $190. */
    static int carryBubbaAway(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        m.write8(0x12c65, 0xff);
        m.write8(CAUGHT, 0xff);
        m.write32(CATCHER, o.address);
        int place = m.read8(0x12c4e);
        if (place != 8) {
            m.write8(0x12c4e, place + 2);
        }
        m.write16(CARRY_X, m.read16(0x13c46 + place));
        m.write16(CARRY_Y, 0x190);
        m.write8(0x11138, 0xff);
        return a4;
    }

    /** $13C50: Bubba and the object move to the target, 32 pixels a frame at most; there: $13BFE. */
    static int carryStep(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int dx = (short) (m.read16(CARRY_X) - m.bubba.px());
        int dy = (short) (m.read16(CARRY_Y) - m.bubba.py());
        if (dx == 0 && dy == 0) {
            m.write8(CAUGHT, 0);
            m.camera.vx(0);
            a4 = 0x13bfe;
        }
        int vx = Math.max(-32, Math.min(32, dx)) << 16, vy = Math.max(-32, Math.min(32, dy)) << 16;
        o.vx(vx);
        m.bubba.vx(vx);
        o.vy(vy);
        m.bubba.vy(vy);
        return a4;
    }

    /** $13DB2: to the point (+$44, +$46): speed limits (x: 8, y: table $13E10), script by direction. */
    static int flyToTarget(NativeContext c, Actor o, int a4) {
        int dx = (short) (o.var() - o.px()), dy = (short) (o.var2() - o.py());
        CommonNatives.limitX(o, 8);
        CommonNatives.limitY(o, CommonNatives.byDistance(c.ram, 0x13e10, dy));
        return CommonNatives.quadrant(0x13d82, dx, dy);
    }

    /** $14298: door n (+$44, from 1): its flag cleared, its 2 x 5 blocks (table $142DC) put on the map. */
    static int drawDoor(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int door = (short) (o.var() - 1);
        m.write8(0x12c4a + door, 0);
        int offset = (door << 2) & 0xffff;
        int cell = m.read32(MAP_PTR) + ((offset + 0x5f30) & 0xffff);
        int block = 0x142dc + (short) (offset * 5);
        for (int row = 0; row < 5; row++) {
            for (int i = 0; i < 2; i++) {
                m.write16(cell, m.read16(0x10b20 + (short) (m.read16(block) * 2)));
                block += 2;
                cell += 2;
            }
            cell += 0x118;
        }
        return a4;
    }

    /** $14522: +$44 = a random value of the table $14512, not the last one (its index in +$46). */
    static int anotherDelay(NativeContext c, Actor o, int a4) {
        int r = c.random() & 0xffff;
        int index;
        do {
            index = r & 0x0e;
            r = ((r >>> 5) | (r << 11)) & 0xffff;
            r ^= 0xff;
        } while (index == o.var2());
        o.var2(index);
        o.var(c.ram.read16(0x14512 + index));
        return a4;
    }

    /**
     * $14A44: on a wall, the script of the other direction; on the ground, a bounce at 3/4 of the
     * speed +$44 (at least 3 pixels up), the script kept in +$44 and $14AA4 run. Bubba's +$71 set:
     * the script is kept in +$50 and $14A96 runs.
     */
    static int bounce(NativeContext c, Actor o, int a4) {
        int wall = (byte) o.wallHit();
        if (wall != 0) {
            a4 = wall < 0 ? 0x149b2 : 0x14a06;
        }
        if (o.floorHit() != 0) {
            int v = -o.varLong();
            v = (v - (v >> 2)) & 0xffff0000;
            o.vy(v > 0xfffd0000 && v < 0 ? 0xfffd0000 : v);
            o.varLong(a4);
            a4 = 0x14aa4;
        }
        if (c.ram.bubba.mark71() != 0) {
            o.behaviourReturn(a4);
            a4 = 0x14a96;
        }
        return a4;
    }

    /** $14AB4...: touched (+$66, fading) while Bubba is caught: +$44 = his target, to {@code script}. */
    private static int touchedWhileCaught(NativeContext c, Actor o, int a4, int script) {
        GameMemory m = c.ram;
        if (o.touched() == 0) {
            return a4;
        }
        o.touched(o.touched() >> 2);
        if ((byte) m.read8(CAUGHT) >= 0 || m.read8(0x12c56) != 0) {
            return a4;
        }
        o.varLong(m.read32(CARRY_X));
        return script;
    }

    /** $14B8A: the object +$48 created once (flags $12C58) at (+$44, +$46), with an object $9E on it. */
    static int createOnce(NativeContext c, Actor o, int a4) {
        o.landed(0);
        int type = o.wordAt(0x48);
        int flag = 0x12c58 + (short) (type - 0xa2);
        if (c.ram.read8(flag) != 0) {
            return a4;
        }
        Actor child = c.spawn(o, type);
        if (child != null) {
            c.ram.write8(flag, 0xff);
            o.landed(0xff);
            child.px(o.var());
            child.py(o.var2());
            c.spawn(child, 0x9e);
        }
        return a4;
    }

    /**
     * $14E52: the first object of type $7E in the list ($10AAC) disappears, $12C53 set. (An
     * empty list, where the original writes to a leftover address, does nothing.)
     */
    static int removeType7E(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int list = m.read32(0x10aac);
        int n = m.read16(list);
        for (int i = 0; i < n; i++) {
            Actor other = m.actor(m.read32(list + 2 + 4 * i));
            if (other.type() == 0x7e) {
                other.sprite(0xffff);
                other.record(0);
                m.write8(0x12c53, 0xff);
                other.animation(VANISH);
                break;
            }
        }
        return a4;
    }

    /** $14EBC: +$44 = Stix (out: $1750B bit 1) is in the object's box, 8 pixels around its x. */
    static int stixAbove(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        o.varByte(0);
        if ((m.read8(0x1750b) & 2) == 0) {
            return a4;
        }
        int dx = (short) (o.px() - 8) - (short) m.stix.px();
        if (dx > 0 || (short) (dx + 0x0f) < 0) {
            return a4;
        }
        int top = (short) (o.py() + o.boxY() - m.stix.py());
        if (top < 0) {
            o.varByte((short) (top - o.boxHeight()) < 0 ? 0xff : 0);
        }
        return a4;
    }

    /** $152CE: speed towards a point 36 pixels beside Bubba, 12 frames away, 16 pixels at most. */
    static int aimAtBubba(NativeContext c, Actor o, int a4) {
        int side = (short) o.dx() < 0 ? 0x240000 : -0x240000;
        o.vx(aim(c.ram.bubba.x() + side - o.x()));
        o.vy(aim(c.ram.bubba.y() - 0x240000 - o.y()));
        return a4;
    }

    private static int aim(int distance) {
        int v = ((short) (distance >> 12) / 12) << 12;
        return Math.max(-0xfffff, Math.min(0xfffff, v));
    }

    /** $15E9C: four pushes ($10ADA: x positions, 0 = none) towards them, then cleared. */
    static int pushes(NativeContext c, Actor o, int a4) {
        for (int i = 0; i < 4; i++) {
            int x = c.ram.read16(0x10ada + 2 * i);
            if (x != 0) {
                o.vx(o.vx() + ((short) x > (short) o.px() ? 0x528 : -0x528));
            }
            c.ram.write16(0x10ada + 2 * i, 0);
        }
        return a4;
    }
}
