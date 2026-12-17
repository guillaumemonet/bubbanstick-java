package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.world.Actor;

import java.util.Map;

import static bubba.entity.natives.NativeContext.SET;

/**
 * Native routines of stage 3 (set3.bin), ported from the 68k code. Addresses are offsets in
 * set3.bin (loaded at $108EE); see Stage1Natives for the conventions. Absolute addresses of game
 * variables ($10912 hero x, $10916 hero y, $10B0A frame counter...) are kept as in the original.
 */
final class Stage3Natives {

    private Stage3Natives() {
    }


    static void register(Map<Integer, NativeRoutine> r) {
        r.put(0x4a9a, (c, o, a4) -> copyMotionTo(c, o, a4, 1));
        r.put(0x4d0e, (c, o, a4) -> copyMotionTo(c, o, a4, 2));
        r.put(0x22b2, Stage3Natives::walkerWatch);
        r.put(0x14726 - SET, Stage3Natives::turnOnWall);
        r.put(0x15834 - SET, (c, o, a4) -> a4); // $15834: rts
        CommonNatives.register(r, 0x19a0);
        r.put(0x22e2, Stage3Natives::walkerStep);
        r.put(0x2830, Stage3Natives::bobInit);
        r.put(0x285e, Stage3Natives::bobVelocity);
        r.put(0x2898, Stage3Natives::cycleSprite);
        r.put(0x2b6a, Stage3Natives::heroInside);
        r.put(0x2f74, Stage3Natives::randomOffsets);
        r.put(0x2ffc, Stage3Natives::chaseLimits);
        r.put(0x35b0, Stage3Natives::stateSprite);
        r.put(0x368c, Stage3Natives::readState);
        r.put(0x369a, (c, o, a4) -> {
            o.sprite(((o.var2() + 0x85) * 2) & 0xffff); // $369A: sprite = ($46 + $85) * 2
            return a4;
        });
        r.put(0x36f2, Stage3Natives::sinkStep);
        r.put(0x3748, (c, o, a4) -> {
            o.behaviourReturn(SWITCHED); // $3748: +$50 = pointer to the flag byte $10AD9
            return a4;
        });
        r.put(0x37d8, (c, o, a4) -> {
            o.varByte(flag(c.ram, o.behaviourReturn())); // $37D8: $44 = (+$50).b
            return a4;
        });
        r.put(0x37e2, (c, o, a4) -> {
            flag(c.ram, o.behaviourReturn(), 0); // $37E2: clr.b (+$50)
            return a4;
        });
        r.put(0x37ea, Stage3Natives::flagCount);
        r.put(0x407e, (c, o, a4) -> {
            c.ram.script.object(0, o.address); // $407E: register this object at $10AEA
            return a4;
        });
        r.put(0x413e, Stage3Natives::liftToFloor);
        r.put(0x4464, (c, o, a4) -> {
            o.behaviourReturn(LAST_SWITCH); // $4464: +$50 = pointer to the flag byte $12E9D
            return a4;
        });
        r.put(0x45b0, Stage3Natives::heroOnTop);
        r.put(0x45ec, (c, o, a4) -> {
            o.varLong(o.address); // $45EC: +$44.l = own address
            return a4;
        });
        r.put(0x45f2, (c, o, a4) -> {
            o.spriteBase(o.spriteBase() ^ 0x8000); // $45F2: flip sprite base and direction
            o.facing(-o.facing());
            return a4;
        });
        r.put(0x4918, (c, o, a4) -> {
            o.varByte((c.ram.clock.frames() & 0x3f) != 0 ? 0xff : 0); // $4918: sne
            return a4;
        });
        r.put(0x496c, (c, o, a4) -> {
            o.varByte((c.ram.clock.frames() & 0x7f) != 0x1e ? 0xff : 0); // $496C: sne
            return a4;
        });
        r.put(0x4f0e, (c, o, a4) -> {
            o.var(c.random()); // $4F0E: $44 = random word
            return a4;
        });
    }

    // ---------------------------------------------------------------- walker (same as stage 1)

    /**
     * $22B2 (idle walker): is Bubba close? (-124 < dy < 80, -160 < dx < 160) - if so face him
     * (+$30 = dx < 0) and go to $2246, else stay in the idle loop $223A.
     */
    static int walkerWatch(NativeContext c, Actor o, int a4) {
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -124 || dy >= 0x50 || dx <= -160 || dx >= 0xa0) {
            return SET + 0x223a;
        }
        o.facing(dx < 0 ? 0xff : 0);
        return SET + 0x2246;
    }

    /**
     * $22E2 (walking): back to idle when Bubba is far, turn around on a wall hit, when Bubba is
     * close behind, at the edge of a platform or in front of a wall. The map test mirrors the
     * original pointer arithmetic exactly (map L_10888, block table L_10890, row bytes $10A48).
     */
    static int walkerStep(NativeContext c, Actor o, int a4) {
        if (o.landed() == 0 || o.var2Byte() != 0) {
            return walkExit(o);
        }
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -164 || dy >= 0x78 || dx <= -256 || dx >= 0x100) { // $2310
            o.vx(0);
            o.vy(0);
            setAnim(o, SET + 0x21de);
            return SET + 0x223a;
        }
        if (o.wallHit() != 0) { // $232E: hit a wall, turn around
            o.facing(~o.facing());
            return walkExit(o);
        }
        int face = (byte) o.facing();
        if (((face ^ dx) & 0x8000) != 0) { // $233C: Bubba behind
            int ad = dx < 0 ? (short) -dx : dx;
            if (ad <= 0x58 && dy < 0x28) {
                return turn(o);
            }
        }
        // $235C: only in the half of the block facing the walking direction
        int xl = o.px() & 15;
        if (face < 0 ? xl - 8 >= 0 : xl - 8 < 0) {
            return walkExit(o);
        }
        GameMemory m = c.ram;
        int d0 = (short) (face << 2);
        int rowBytes = m.level.rowBytes();
        int mul = (((short) (o.py() - 1) >> 4) & 0xffff) * rowBytes;
        int d1 = (mul & 0xffff0000) | ((mul + 2 * ((short) o.px() >> 4)) & 0xffff);
        int hi = d1 & 0xffff0000;
        int a0 = m.map.cells() + d1;
        int a2 = a0;
        a0 += (short) rowBytes;
        if ((m.blocks.attributesLow(hi | m.levelMap.cellAt(a0)) & 4) != 0) { // special block below
            return (byte) o.facing() < 0 ? SET + 0x2276 : SET + 0x2294;
        }
        if ((m.blocks.attributes(hi | m.levelMap.cellAt(a0 + 2 + d0)) & 0x13) == 0) {
            return turn(o); // no ground ahead
        }
        for (int k = 0; k < 4; k++) { // dbne d3 loop
            int cell = hi | m.levelMap.cellAt(a2);
            a2 += 2 + d0;
            if ((m.blocks.attributes(cell) & 0x11) != 0) {
                return turn(o); // wall ahead
            }
        }
        return walkExit(o);
    }

    /** $23C6: start turning (+$46 = $FF, anim $21EE). */
    private static int turn(Actor o) {
        o.var2Byte(0xff);
        setAnim(o, SET + 0x21ee);
        return walkExit(o);
    }

    /** $23D2. */
    private static int walkExit(Actor o) {
        return (byte) o.facing() < 0 ? SET + 0x225e : SET + 0x226a;
    }

    /** $2320. */
    private static void setAnim(Actor o, int script) {
        o.animation(script);
        o.animationTimer(0);
        o.animationLoop(0);
    }

    // ---------------------------------------------------------------- bobbing objects

    /**
     * $2830: centre +$44 = y - $60; phase +$46 += ((frame counter $10B0A mod $60) & ~1) * 2,
     * wrapped below $C0.
     */
    static int bobInit(NativeContext c, Actor o, int a4) {
        o.var(o.py() - 0x60);
        int d0 = (c.ram.clock.frames() % 0x60) & 0xfffe;
        d0 = (short) (d0 * 2 + o.var2());
        if (d0 >= 0xc0) {
            d0 -= 0xc0;
        }
        o.var2(d0);
        return a4;
    }

    /** $285E: vertical velocity +$2C = ((centre - y) * 2 + phase) as 16.16, halved. */
    static int bobVelocity(NativeContext c, Actor o, int a4) {
        int d0 = (short) ((o.var() - o.py()) * 2 + o.var2());
        o.vy((d0 << 16) >> 1);
        return a4;
    }

    /**
     * $2898: animation cycle on +$46 (0..$BE step 2): sprite from the (limit, frame) table $28EC
     * (frame < 0 = sprite as is, else ($92 + frame) * 2), +$82 = 2 while $40 <= phase < $80;
     * script jumps to $2884 at phase $38 and $288E at phase $80.
     */
    static int cycleSprite(NativeContext c, Actor o, int a4) {
        int d0 = (short) o.var2();
        int d1 = (short) lookup(c.ram, SET + 0x28ec, d0, true);
        o.sprite(d1 < 0 ? d1 : (d1 + 0x92) * 2);
        o.flags(d0 >= 0x40 && d0 < 0x80 ? 2 : 0);
        d0 = (short) (d0 + 2);
        if (d0 == 0xc0) {
            d0 = 0;
        }
        o.var2(d0);
        if (d0 == 0x38) {
            a4 = SET + 0x2884;
        }
        if (d0 == 0x80) {
            a4 = SET + 0x288e;
        }
        return a4;
    }

    /**
     * Table of (key, value) word pairs: value of the first pair with key >= d (bgt loop) or
     * key > d (bge loop), keys compared signed.
     */
    private static int lookup(GameMemory m, int a, int d, boolean ge) {
        for (int guard = 0; guard < 100_000; guard++, a += 4) {
            int k = (short) m.read16(a);
            if (ge ? d >= k : d > k) {
                continue;
            }
            return m.read16(a + 2);
        }
        throw new IllegalStateException("table loop");
    }

    // ---------------------------------------------------------------- misc

    /**
     * $2B6A: +$44 = $FF when bit 1 of $1750B is set and the point ($1098A, $1098E) is inside the
     * object's box (x-8-15 .. x-8 horizontally, above y+$16, within +$1A).
     */
    static int heroInside(NativeContext c, Actor o, int a4) {
        o.varByte(0);
        if ((c.ram.sensors.kindsLow() & 2) == 0) {
            return a4;
        }
        int a = (short) (o.px() - 8), b = (short) c.ram.stix.px();
        if (a > b) { // sub.w / bgt: signed compare
            return a4;
        }
        if ((short) (a - b + 15) < 0) {
            return a4;
        }
        int d0 = (short) (o.py() + o.boxY() - c.ram.stix.py());
        if (d0 >= 0) {
            return a4;
        }
        o.varByte((short) (d0 - o.boxHeight()) < 0 ? 0xff : 0);
        return a4;
    }

    /** $2F74: random offsets: +$44 / +$46 = top nibble of each RNG word, signed (-8..7). */
    static int randomOffsets(NativeContext c, Actor o, int a4) {
        int d0 = c.random();
        int d1 = c.ram.random.first();
        o.var((short) (d1 & 0xf000) >> 12);
        o.var2((short) (d0 & 0xf000) >> 12);
        return a4;
    }

    /**
     * $2FFC: chase Bubba with an offset (+$44, +$46 - $3C): speed limits +$8C/$90 and +$94/$98
     * from the distance tables $308C / $3090 plus Bubba's speed ($10938 / $1093C); script by the
     * direction ($2FCC, $2FD8, $2FE4, $2FF0).
     */
    static int chaseLimits(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int d0 = (short) (m.bubba.px() + o.var() - o.px());
        int d2 = lookup(m, SET + 0x308c, d0 < 0 ? (short) -d0 : d0, false);
        int d3 = (short) m.bubba.pvx();
        d2 = ((d2 + (d3 < 0 ? -d3 : d3)) & 0xffff) << 16;
        o.maxVx(d2);
        o.minVx(-d2);
        int d1 = (short) (m.bubba.py() - 0x3c + o.var2() - o.py());
        d2 = lookup(m, SET + 0x3090, d1 < 0 ? (short) -d1 : d1, false);
        d3 = (short) m.bubba.pvy();
        d2 = ((d2 + (d3 < 0 ? -d3 : d3)) & 0xffff) << 16;
        o.maxVy(d2);
        o.minVy(-d2);
        if (d0 >= 0) {
            return d1 < 0 ? SET + 0x2fe4 : SET + 0x2ff0;
        }
        return d1 < 0 ? SET + 0x2fcc : SET + 0x2fd8;
    }

    /** $35B0: +$44 = state[$46] != 0; sprite $F8 (off) or $FA (on). */
    static int stateSprite(NativeContext c, Actor o, int a4) {
        boolean on = c.ram.stage3.switchAt((short) o.var2()) != 0;
        o.varByte(on ? 0xff : 0);
        o.sprite(on ? 0xfa : 0xf8);
        return a4;
    }

    /** $368C: +$44 = state[$46]. */
    static int readState(NativeContext c, Actor o, int a4) {
        o.varByte(c.ram.stage3.switchAt((short) o.var2()));
        return a4;
    }

    /**
     * $36F2: sinking object: depth +$45 -= vy ($2D); clamp it to 0 .. $47-8 moving y by the
     * excess; sprite = ($6A - (($47 - depth) - 1) / 16) * 2 when $47 - depth >= 8.
     */
    static int sinkStep(NativeContext c, Actor o, int a4) {
        int d0 = (byte) (o.var1Byte() - o.pvyLow());
        o.var1Byte(d0);
        boolean move = false;
        if (d0 < 0) {
            o.var1Byte(0);
            move = true;
        } else {
            d0 = (byte) (d0 - o.var3Byte());
            if (d0 >= -8) {
                o.var1Byte(o.var3Byte() - 8);
                d0 = (byte) (d0 + 8);
                move = true;
            }
        }
        if (move) { // $371C
            o.py(o.py() + d0);
            o.vy(0);
        }
        d0 = (byte) (o.var3Byte() - o.var1Byte());
        if (d0 >= 8) {
            int d1 = (0x6a - (((d0 - 1) & 0xffff) >>> 4)) * 2;
            o.sprite(d1 & 0xffff);
        }
        return a4;
    }

    /** $37EA: +$44 = (+$50).b; increment it while negative, except the flag at $12E9D. */
    static int flagCount(NativeContext c, Actor o, int a4) {
        int a0 = o.behaviourReturn();
        int b = flag(c.ram, a0);
        o.varByte(b);
        if ((b & 0x80) != 0 && a0 != LAST_SWITCH) {
            flag(c.ram, a0, b + 1);
        }
        return a4;
    }

    /**
     * $413E: lift: nearest floor level to $10ADC in the table $41D0 ($41E8); at that level:
     * script $40B8 and +$44 = ($10ADA < x); else script $40AC (going down) / $40A0 (up) with
     * vertical limits +$94/$98 from the distance table $4198 (max 4 once when +$62 is set).
     */
    static int liftToFloor(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int d0 = m.script.count();
        int best = 0xffff, d3 = 0;
        for (int i = 0; i < 6; i++) { // $41E8
            int t = m.read16(SET + 0x41d0 + 2 * i);
            int d4 = (d0 - t) & 0xffff;
            if ((d4 & 0x8000) != 0) {
                d4 = -d4 & 0xffff;
            }
            if (d4 < best) {
                best = d4;
                d3 = t;
            }
        }
        d3 = (short) (d3 - o.py());
        if (d3 == 0) { // $4186
            o.varByte((short) (m.script.step() - o.px()) < 0 ? 0xff : 0);
            return SET + 0x40b8;
        }
        a4 = SET + 0x40ac;
        if (d3 < 0) {
            d3 = (short) -d3;
            a4 = SET + 0x40a0;
        }
        int d2 = lookup(m, SET + 0x4198, d3, false);
        if ((short) d2 > 4 && o.ridden() != 0) {
            o.ridden(0);
            d2 = 4;
        }
        d2 = (d2 & 0xffff) << 16;
        o.maxVy(d2);
        o.minVy(-d2);
        return a4;
    }

    /**
     * $45B0: +$44 = $FF when Bubba stands exactly on top of the object (hero y = y + $16 + $1A),
     * within $B4 pixels horizontally and in front of it (same sign as the facing +$30).
     */
    static int heroOnTop(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int d0 = (m.bubba.py() - o.py() - o.boxY() - o.boxHeight()) & 0xffff;
        if (d0 != 0) {
            o.varByte(0);
            return a4;
        }
        d0 = (short) (m.bubba.px() - o.px());
        int d1 = d0 < 0 ? (short) -d0 : d0;
        if (d1 > 0xb4 || ((((byte) o.facing()) ^ d0) & 0x8000) != 0) {
            o.varByte(0);
            return a4;
        }
        o.varByte(0xff);
        return a4;
    }

    /**
     * $4A9A / $4D0E: copy this object's x (long +$02) and x velocity (long +$28) into the object
     * whose structure pointer is the long at $10AEE / $10AF2 (movea.l / move.l / move.l).
     */
    static int copyMotionTo(NativeContext c, Actor o, int a4, int index) {
        Actor other = c.ram.actor(c.ram.script.object(index));
        other.x(o.x());
        other.vx(o.vx());
        return a4;
    }

    /** $14726: wall hit ahead (+$50 = the speed kept): turns around (2 pixels a frame if it was 0). */
    static int turnOnWall(NativeContext c, Actor o, int a4) {
        if (((byte) o.wallHit() ^ (short) o.behaviourReturnHigh()) < 0) {
            return a4;
        }
        int v = -o.behaviourReturn();
        if (v == 0) {
            o.facing(1);
            o.spriteBase(0);
            v = 0x20000;
        }
        o.vx(v);
        o.facing(-o.facing());
        o.spriteBase(o.spriteBase() ^ 0x8000);
        return a4;
    }

    /**
     * The addresses that stand for the flags {@link bubba.world.ScriptVariables#switched} and
     * {@link bubba.world.Stage3#lastSwitch}.
     */
    private static final int SWITCHED = 0x10ad9, LAST_SWITCH = 0x12e9d;

    /** The flag an object points to with +$50: one of those two, or a byte of the level. */
    private static int flag(GameMemory m, int address) {
        return switch (address) {
            case SWITCHED -> m.script.switched();
            case LAST_SWITCH -> m.stage3.lastSwitch();
            default -> m.read8(address);
        };
    }

    private static void flag(GameMemory m, int address, int v) {
        switch (address) {
            case SWITCHED -> m.script.switched(v);
            case LAST_SWITCH -> m.stage3.lastSwitch(v);
            default -> m.write8(address, v);
        }
    }
}
