package bubba.entity.natives;

import bubba.cpu.GameMemory;
import bubba.world.Actor;

import java.util.Map;

import static bubba.entity.natives.NativeContext.SET;

/**
 * Native routines of stage 4 (set4.bin), ported from the 68k code. Addresses are offsets in
 * set4.bin (loaded at $108EE); see Stage1Natives for the conventions.
 * Stage 4 is the water level: $10A50 = water surface y, $10A5E = second level line (long, y.w:frac).
 */
final class Stage4Natives {

    /** Water surface y (word). */
    private static final int WATER = 0x10a50;
    /** Second reference line (long: y word + fraction). */
    private static final int LINE = 0x10a5e;

    private Stage4Natives() {
    }

    static void register(Map<Integer, NativeRoutine> r) {
        r.put(0x2060, Stage4Natives::aboveWater44);
        CommonNatives.register(r, 0x88a);
        r.put(0x12d44 - SET, (c, o, a4) -> { // the water rises
            c.ram.write16(0x10a54, c.ram.read16(0x10a54) - 1);
            c.ram.write32(0x10a58, 0x8000);
            return a4;
        });
        r.put(0x12d64 - SET, (c, o, a4) -> { // Bubba is blown up; $12D5C from 8 particles on
            c.ram.bubba.vy(c.ram.bubba.vy() - 0x8000);
            return (short) c.ram.read16(0x175d8) >= 8 ? 0x12d5c : a4;
        });
        r.put(0x12f26 - SET, Stage4Natives::wander);
        r.put(0x12fd8 - SET, Stage4Natives::turnCounters);
        r.put(0x13522 - SET, Stage4Natives::stixInside);
        r.put(0x13e9e - SET, (c, o, a4) -> {
            if (o.zone() != 1) {
                c.ram.write8(0x10ae8, o.zone());
            }
            return a4;
        });
        r.put(0x13eb0 - SET, (c, o, a4) -> {
            c.ram.write8(0x10ae9, o.zone());
            return a4;
        });
        r.put(0x13f00 - SET, (c, o, a4) -> randomFace(c, o, a4, 0x11e, 0x11e, 0x13f40));
        r.put(0x13f6c - SET, (c, o, a4) -> randomFace(c, o, a4, 0x144, 0x148, 0x13fac));
        r.put(0x14110 - SET, (c, o, a4) -> floatAt(o, a4, c.ram.read32(LINE) + 0x200000));
        r.put(0x143fc - SET, (c, o, a4) -> floatAt(o, a4, c.ram.read32(LINE) + 0x200000));
        r.put(0x14646 - SET, (c, o, a4) -> floatAt(o, a4, 0x23d0000));
        r.put(0x144ce - SET, Stage4Natives::driftLeft);
        r.put(0x1459e - SET, Stage4Natives::driftLeft);
        r.put(0x14496 - SET, (c, o, a4) -> { // can be hit, once
            o.strength(1);
            o.timer(0);
            return a4;
        });
        r.put(0x2eca, Stage4Natives::leaveWater);
        r.put(0x18b4, Stage4Natives::aboveLine);
        r.put(0x18cc, Stage4Natives::belowLine);
        r.put(0x1b0a, Stage4Natives::walkerWatch);
        r.put(0x1b3a, Stage4Natives::walkerStep);
        r.put(0x1f2c, Stage4Natives::everyFourth);
        r.put(0x1f8a, Stage4Natives::sink45);
        r.put(0x213a, Stage4Natives::fish);
        r.put(0x224e, Stage4Natives::swimmerSurface);
        r.put(0x24c8, Stage4Natives::bob);
        r.put(0x2816, Stage4Natives::surfaceAnim);
        r.put(0x2d04, (c, o, a4) -> (c.ram.read16(0x10896) & 0xffff) < 0x2000 ? a4 : SET + 0x2d1c);
        r.put(0x2e18, (c, o, a4) -> {
            o.varLong(o.behaviour());
            o.behaviour(0);
            return a4;
        });
        r.put(0x2e24, (c, o, a4) -> {
            o.behaviour(o.varLong());
            return a4;
        });
        r.put(0x2e38, Stage4Natives::swimOrSink);
        r.put(0x3252, (c, o, a4) -> {
            heroClose(o);
            return a4;
        });
        r.put(0x32de, (c, o, a4) -> {
            o.var2(o.py());
            return a4;
        });
        r.put(0x32e6, Stage4Natives::floater);
        r.put(0x3398, (c, o, a4) -> {
            o.varByte((short) ((short) o.py() - 4) < (short) c.ram.read16(WATER) ? 0xff : 0);
            return a4;
        });
        r.put(0x33b4, Stage4Natives::floaterRestore);
        r.put(0x340a, (c, o, a4) -> {
            o.y(c.ram.read32(LINE) + 0xc0000);
            o.vy(0);
            return a4;
        });
        r.put(0x3df8, (c, o, a4) -> {
            o.var(c.random());
            return a4;
        });
        r.put(0x3e12, Stage4Natives::clearLists63);
        r.put(0x3e32, Stage4Natives::protection);
        r.put(0x3e6c, (c, o, a4) -> platform(c, o, a4, SET + 0x3f32));
    }

    private static short water(NativeContext c) {
        return (short) c.ram.read16(WATER);
    }

    /** $18B4: if y-8 <= line ($10A5E): +$82 = 0, a4 = $189E; else keep a4. */
    static int aboveLine(NativeContext c, Actor o, int a4) {
        if ((short) ((short) o.py() - 8) > (short) c.ram.read16(LINE)) {
            return a4;
        }
        o.flags(0);
        return SET + 0x189e;
    }

    /** $18CC: the reverse of $18B4: if y-8 > line: +$82 = 8, a4 = $1882. */
    static int belowLine(NativeContext c, Actor o, int a4) {
        if ((short) ((short) o.py() - 8) <= (short) c.ram.read16(LINE)) {
            return a4;
        }
        o.flags(8);
        return SET + 0x1882;
    }

    /** $1B0A (walker idle, same logic as stage 1 $1910): Bubba close -> face him and walk ($1A9E). */
    static int walkerWatch(NativeContext c, Actor o, int a4) {
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -124 || dy >= 80 || dx <= -160 || dx >= 160) {
            return SET + 0x1a92;
        }
        o.facing(dx < 0 ? 0xff : 0);
        return SET + 0x1a9e;
    }

    /**
     * $1B3A (walker walking, same logic as stage 1 $1940): back to idle when Bubba is far, turn
     * around on a wall hit / Bubba close behind / no ground ahead / wall ahead. The map is read
     * exactly as the 68k does (direct table reads, register d1 keeping the high word of mulu).
     */
    static int walkerStep(NativeContext c, Actor o, int a4) {
        if (o.landed() == 0 || o.var2Byte() != 0) {
            return walkExit(o);
        }
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -164 || dy >= 120 || dx <= -256 || dx >= 256) {
            o.vx(0);
            o.vy(0);
            setAnim(o, SET + 0x1a36);
            return SET + 0x1a92;
        }
        if (o.wallHit() != 0) { // $1B86: wall hit, turn around
            o.facing(~o.facing());
            return walkExit(o);
        }
        // $1B94: Bubba close behind?
        int face = (byte) o.facing();
        if ((((short) face ^ dx) & 0x8000) != 0 && Math.abs(dx) <= 0x58 && dy < 0x28) {
            return turn(o);
        }
        // $1BB4: only test in the half of the block facing the walking direction
        int xl = (short) o.px() & 15;
        if (face < 0 ? xl - 8 >= 0 : xl - 8 < 0) {
            return walkExit(o);
        }
        GameMemory m = c.ram;
        int d0 = (short) (face << 2);
        int row = m.read16(0x10a48);
        int d1 = (((short) ((short) o.py() - 1)) >> 4) & 0xffff;
        d1 = d1 * row; // mulu.w
        int d2 = ((((short) (short) o.px()) >> 4) * 2) & 0xffff;
        d1 = (d1 & 0xffff0000) | ((d1 + d2) & 0xffff); // add.w
        int a0 = m.read32(0x10888) + d1;
        int a1 = m.read32(0x10890);
        int a2 = a0;
        a0 += (short) row;
        d1 = (d1 & 0xffff0000) | m.read16(a0);
        if ((m.read8(a1 + d1 + 1) & 4) != 0) { // $1C3A: special block below
            return face < 0 ? SET + 0x1ace : SET + 0x1aec;
        }
        d1 = (d1 & 0xffff0000) | m.read16(a0 + 2 + d0);
        if ((m.read16(a1 + d1) & 0x13) == 0) {
            return turn(o); // no ground ahead
        }
        for (int k = 0; k < 4; k++) { // dbne loop
            d1 = (d1 & 0xffff0000) | m.read16(a2);
            a2 += 2 + d0;
            if ((m.read16(a1 + d1) & 0x11) != 0) {
                return turn(o); // wall ahead
            }
        }
        return walkExit(o);
    }

    private static int turn(Actor o) { // $1C1E
        o.var2Byte(0xff);
        setAnim(o, SET + 0x1a46);
        return walkExit(o);
    }

    private static int walkExit(Actor o) { // $1C2A
        return (byte) o.facing() < 0 ? SET + 0x1ab6 : SET + 0x1ac2;
    }

    private static void setAnim(Actor o, int script) { // $1B78
        o.animation(script);
        o.animationTimer(0);
        o.animationLoop(0);
    }

    /** $1F2C: shared counter $125F6 = (+1) & 3; when it reaches 2: +$50 = a4, a4 = $1F46. */
    static int everyFourth(NativeContext c, Actor o, int a4) {
        int a = 0x125f6;
        int v = (c.ram.read8(a) + 1) & 3;
        c.ram.write8(a, v);
        if (v != 2) {
            return a4;
        }
        o.behaviourReturn(a4);
        return SET + 0x1f46;
    }

    /**
     * $1F8A: byte counter +$45 -= vy.w (low byte); clamped to [0, +$47], the overflow moves y;
     * vy cleared; sprite +$0A = ($FF - ((+$47 - +$45 - 1) >> 4)) * 2 when +$45 < +$47.
     */
    static int sink45(NativeContext c, Actor o, int a4) {
        int v45 = (o.var1Byte() - o.pvy()) & 0xff;
        o.var1Byte(v45);
        int d0 = v45;
        boolean move = true;
        if ((byte) d0 < 0) {
            o.var1Byte(0); // $1FA6
        } else {
            int v47 = o.var3Byte();
            d0 = (v45 - v47) & 0xff;
            if ((byte) v45 <= (byte) v47) {
                move = false; // ble $1FB4
            } else {
                o.var1Byte(v47);
            }
        }
        if (move) { // $1FAA
            o.py(o.py() + (byte) d0);
            o.vy(0);
        }
        // $1FB4
        int v47 = o.var3Byte(), w45 = o.var1Byte();
        if ((byte) v47 <= (byte) w45) {
            return a4;
        }
        int d = (((byte) (v47 - w45)) - 1) & 0xffff;
        d >>>= 4;
        o.sprite(((0xff - d) * 2) & 0xffff);
        return a4;
    }

    /** $3252: +$44 = $FF when Bubba is within (-56, 40) on both axes, else 0; returns that test. */
    private static boolean heroClose(Actor o) {
        int dx = (short) o.dx(), dy = (short) o.dy();
        boolean close = dx > -56 && dx < 40 && dy > -56 && dy < 40;
        o.varByte(close ? 0xff : 0);
        return close;
    }

    /**
     * $213A (type 76, fish): gravity relative to the water ($10A50) and Bubba's y: out of the
     * water vy += 1.0 and a4 = $2036; under water vy += 0.25 (or -0.25 when below Bubba-16);
     * then when Bubba is close sometimes (RNG < $71C) jump (a4 = $2058), else face / swim
     * toward Bubba (a4 = $2012/$2016/$2026/$202A, +$46 = x - Bubba x).
     */
    static int fish(NativeContext c, Actor o, int a4) {
        boolean inAir = true;
        int d1 = 0x10000;
        int d0 = (short) ((short) o.py() - 3);
        if (d0 >= water(c)) {
            inAir = false;
            d1 = 0x4000;
            int d2 = (short) (c.ram.bubba.py() - 0x10);
            if (d0 >= d2) {
                d1 = -d1;
            }
        }
        o.vy(o.vy() + d1); // $2164
        if (inAir) {
            return SET + 0x2036;
        }
        if (o.var1Byte() == 0 && heroClose(o)) {
            int r = c.random() & 0xffff;
            if (r < 0x71c) {
                return SET + 0x2058;
            }
        }
        // $2198
        int f = o.var2();
        int dx = (o.px() - c.ram.bubba.px()) & 0xffff;
        int na4;
        if ((dx & 0x8000) == 0) {
            na4 = SET + 0x2016;
            if (((f ^ dx) & 0x8000) != 0) {
                if (o.var1Byte() != 0) {
                    return na4;
                }
                na4 = SET + 0x2012;
            }
        } else {
            na4 = SET + 0x202a;
            if (((f ^ dx) & 0x8000) != 0) {
                if (o.var1Byte() != 0) {
                    return na4;
                }
                na4 = SET + 0x2026;
            }
        }
        o.var2(dx); // $21CC
        return na4;
    }

    /**
     * $224E: swimmer near the surface: chooses its script from its depth below the water
     * ($10A50) and Bubba's side (if +$62), sets vx = +-1.0 toward Bubba when vx is 0, and writes
     * the direction (-1/0/1) to $10A67.
     */
    static int swimmerSurface(NativeContext c, Actor o, int a4) {
        int d3 = 0;
        int d1 = 0;
        if (o.ridden() != 0) {
            d1 = (short) (o.px() - c.ram.bubba.px());
            if ((short) Math.abs(d1) <= 0x0c) { // neg.w: -32768 stays negative, so <= 12 too
                d1 = 0;
            }
        }
        int d0 = (short) (water(c) - (short) o.py() + 8);
        boolean setVx;
        if (d0 < 0) { // $22CA
            a4 = SET + 0x233a;
            if (d1 == 0) {
                return store(c, o, d3, a4);
            }
            d3 = -1;
            a4 = SET + 0x236e;
            if (d1 > 0) {
                d3 = 1;
                a4 = SET + 0x2354;
            }
            setVx = true;
        } else {
            a4 = SET + 0x22e4;
            if (d0 > 0x0c) {
                return store(c, o, d3, a4);
            }
            if (o.landed() != 0) { // $22C4
                o.vx(0);
                c.ram.write8(0x10a67, 0);
                return a4;
            }
            if (d1 == 0) {
                return store(c, o, d3, a4);
            }
            d3 = -1;
            a4 = SET + 0x2320;
            if (d1 > 0) {
                d3 = 1;
                a4 = SET + 0x2306;
            }
            setVx = true;
        }
        if (setVx && o.vx() == 0 && d1 != 0) { // $229C
            o.vx(d1 > 0 ? 0x10000 : -0x10000);
        }
        return store(c, o, d3, a4);
    }

    private static int store(NativeContext c, Actor o, int d3, int a4) { // $22B4
        if (o.ridden() == 0) {
            d3 = 0;
        }
        c.ram.write8(0x10a67, d3);
        return a4;
    }

    /**
     * $24C8: floating object bobbing on the water: +$9D = 100, +$45 = (depth < 16); buoyancy on
     * vy ($2C) toward the surface, damped when it crosses the surface fast; $10ADA keeps vy.
     */
    static int bob(NativeContext c, Actor o, int a4) {
        o.strength(0x64);
        int d0 = (short) (water(c) - (short) o.py());
        o.var1Byte(d0 < 16 ? 0xff : 0);
        d0 = (short) (d0 + 0x20);
        boolean set46 = true;
        if (d0 < 0) {
            if ((short) o.pvy() > -10) {
                int a0 = 0x10ada;
                if (o.vy() == 0 && o.var2Byte() == 0 && (short) c.ram.read16(a0) < 0) {
                    o.vy(0x20000);
                }
                int v = o.vy() - 0x4000; // $2508
                o.vy(v);
                o.var2Byte(v == 0 ? 0xff : 0);
                c.ram.write32(a0, v);
                set46 = false;
            }
        } else {
            if ((short) o.pvy() < 0x0c) {
                o.vy(o.vy() + 0xc000);
            }
        }
        if (set46) {
            o.var2Byte(0xff); // $252A
        }
        // $252E
        int d3 = o.vy();
        int ny = (o.y() + d3) >>> 16;
        int d2 = (water(c) - ny + 0x20) & 0xffff;
        if (((d2 ^ d0) & 0x8000) != 0 && d3 > 0x30000) {
            o.vy(o.vy() - (d3 >> 2));
        }
        return a4;
    }

    /**
     * $2816: deep under the water (depth > 32) the object gets an animation ($16CC, or $289C
     * when $10A5C > 0 and it has none) and sometimes (RNG, depending on $10A5C) a script among
     * $28A2..$28CE; sprite hidden ($FFFF).
     */
    static int surfaceAnim(NativeContext c, Actor o, int a4) {
        int a1 = SET + 0x16cc;
        a4 = SET + 0x28ce;
        int d1 = (short) (water(c) - (short) o.py());
        if (d1 <= -0x20) {
            int flag = (byte) c.ram.read8(0x10a5c);
            if (flag == 0) { // $2872
                int r = c.random() & 0xffff;
                if (r < 0x51e) {
                    a4 = SET + 0x28b2;
                }
            } else if (flag < 0) { // $2840
                int r = c.random() & 0xffff;
                if (r < 0x888) {
                    int k = (r & 3) - 2;
                    a4 = k < 0 ? SET + 0x28ca : k == 0 ? SET + 0x28c2 : SET + 0x28ba;
                }
            } else {
                if (o.animation() != 0) {
                    return a4;
                }
                a1 = SET + 0x289c;
            }
        }
        o.sprite(0xffff); // $2890
        o.animation(a1);
        return a4;
    }

    /**
     * $2E38: above the water (y-16 <= $10A50): vx.w = +-4 by +$30 (0 if +$30 = 0); under it:
     * save the animation (+$36/+$44/+$46), set animation $2E8A, a4 = $2E92, vx.w = 0.
     */
    static int swimOrSink(NativeContext c, Actor o, int a4) {
        if ((short) ((short) o.py() - 0x10) > water(c)) {
            o.animationReturn(o.animation());
            o.var(o.animationTimer());
            o.var2(o.animationLoop());
            o.animationTimer(0);
            o.animationLoop(0);
            o.animation(SET + 0x2e8a);
            o.pvx(0);
            return SET + 0x2e92;
        }
        int f = (byte) o.facing();
        o.pvx(f == 0 ? 0 : f < 0 ? 0xfffc : 4);
        return a4;
    }

    /**
     * $32E6: floating object: if +$64 and not +$62 save the animation (+$36/+$50/+$52), set
     * animation $335A and a4 = $33A8; else vx.w = +$30 * 2 and choose $3290/$32AA/$32C4 from
     * y compared with the water and with +$46.
     */
    static int floater(NativeContext c, Actor o, int a4) {
        if (o.landed() != 0) {
            o.pvx(0);
            if (o.ridden() == 0) {
                o.animationReturn(o.animation());
                o.behaviourReturnHigh(o.animationTimer());
                o.behaviourReturnLow(o.animationLoop());
                o.animation(SET + 0x335a);
                o.animationTimer(0);
                o.animationLoop(0);
                return SET + 0x33a8;
            }
        } else {
            o.pvx((byte) o.facing() * 2); // $331E
        }
        // $332A
        if ((short) ((short) o.py() - 0x20) < water(c)) {
            return SET + 0x32aa;
        }
        int h = (short) o.var2(), y = (short) (short) o.py();
        if (h == y) {
            o.vyFraction(0);
            return SET + 0x3290;
        }
        return h > y ? SET + 0x32aa : SET + 0x32c4;
    }

    /** $33B4: back under the water (y-32 >= water): restore the saved animation, clear +$64, $32E6. */
    static int floaterRestore(NativeContext c, Actor o, int a4) {
        if ((short) ((short) o.py() - 0x20) < water(c)) {
            return a4;
        }
        o.animation(o.animationReturn());
        o.animationTimer(o.behaviourReturnHigh());
        o.animationLoop(o.behaviourReturnLow());
        o.landed(0);
        return floater(c, o, a4);
    }

    /** $3E12: clear +$63 of every object of the two lists ($10AA8 and $10AAC: word n, n pointers). */
    static int clearLists63(NativeContext c, Actor o, int a4) {
        for (int list : new int[] {0x10aa8, 0x10aac}) {
            int a0 = c.ram.read32(list);
            int n = c.ram.read16(a0);
            a0 += 2;
            for (int i = 0; i < n; i++) {
                Actor obj = c.ram.actor(c.ram.read32(a0));
                a0 += 4;
                obj.kept(0);
            }
        }
        return a4;
    }

    /** $3E32: protection check: the long at ((L_1113A) + $4098) must be $38891291, else a4 - 1. */
    static int protection(NativeContext c, Actor o, int a4) {
        int a0 = c.ram.read32(0x1113a);
        return c.ram.read32(a0 + 0x4098) != 0x38891291 ? a4 - 1 : a4;
    }

    /**
     * $3E6C: platform oscillating around (x $6C, y $A2) with velocity steps of 0.5, halving the
     * speed when it crosses the centre (+$32 / +$33 = stopped flags); moves itself and Bubba's x,
     * stores y - Bubba y at $1090E and sets $108C2; a4 = {@code stopped} when both axes are stopped.
     * Shared by the stages ({@link CommonNatives}).
     */
    static int platform(NativeContext c, Actor o, int a4, int stopped) {
        if (o.animationLoopHigh() != 0) {
            o.vx(0);
        } else {
            axis(o, o.px(), 0x6c, 0x44, 0x28, 0x32);
        }
        if (o.animationLoopLow() != 0) {
            o.vy(0);
        } else {
            axis(o, o.py(), 0xa2, 0x46, 0x2c, 0x33);
        }
        // $3EF4
        int vx = o.vx(), vy = o.vy();
        o.x(o.x() + vx);
        o.y(o.y() + vy);
        c.ram.bubba.x(c.ram.bubba.x() + vx);
        c.ram.write16(0x1090e, o.py() - c.ram.bubba.py());
        c.ram.write8(0x108c2, 0xff);
        if (o.animationLoop() == 0xffff) {
            return stopped;
        }
        return a4;
    }

    private static void axis(Actor o, int pos, int centre, int prev, int vel, int stop) {
        int d1 = 0x8000;
        int d0 = (pos - centre) & 0xffff;
        if ((d0 & 0x8000) == 0) {
            d1 = -d1;
        }
        if (((o.wordAt(prev) ^ d0) & 0x8000) != 0) { // crossed the centre: v >>= 1 (asr/roxr)
            o.longAt(vel, o.longAt(vel) >> 1);
            int d2 = (short) o.wordAt(vel);
            if (d2 < 0) {
                d2 = (short) -d2;
            }
            o.byteAt(stop, d2 <= 1 ? 0xff : 0);
        }
        o.wordAt(prev, d0);
        o.longAt(vel, o.longAt(vel) + d1);
    }

    /** $2060: byte +$44 = $FF when y - 16 is above the water surface (word $10A50), signed. */
    static int aboveWater44(NativeContext c, Actor o, int a4) {
        int d0 = (short) (o.py() - 0x10);
        o.varByte(d0 < (short) c.ram.read16(0x10a50) ? 0xff : 0); // cmp.w / slt
        return a4;
    }

    /**
     * $2ECA: d0 = y - 16 - water (word). If d0 <= 0 and the object has landed (+$64): restore the
     * saved animation (+$0C = +$36, +$34 = +$44, +$32 = +$46) and go to $2E2C. Otherwise go to
     * $2E96 when d0 >= 0, $2EB0 when d0 < 0.
     */
    static int leaveWater(NativeContext c, Actor o, int a4) {
        int d0 = (short) (o.py() - 0x10 - c.ram.read16(0x10a50));
        if (d0 <= 0 && o.landed() != 0) {
            o.animation(o.animationReturn());
            o.animationTimer(o.var());
            o.animationLoop(o.var2());
            return SET + 0x2e2c;
        }
        return d0 >= 0 ? SET + 0x2e96 : SET + 0x2eb0;
    }

    // ------------------------------------------------------------------ routines named by rare scripts

    /**
     * $12F26: a small random move of the table $12F74 (dx, dy, mirrored sprite), one of the first
     * four but not the last one ($12F8D); from the 8th on ($12F8C) always the first.
     */
    static int wander(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        int move = c.random();
        do {
            move = (move + 1) & 3;
        } while (move == m.read8(0x12f8d));
        int count = (byte) (m.read8(0x12f8c) + 1);
        m.write8(0x12f8c, count);
        if (count >= 8) {
            move = 0;
        }
        m.write8(0x12f8d, move);
        int entry = 0x12f74 + 6 * move;
        o.px(o.px() + m.read16(entry));
        o.py(o.py() + m.read16(entry + 2));
        if ((short) m.read16(entry + 4) < 0) {
            o.spriteBase(0x8000);
        }
        return a4;
    }

    /** $12FD8: the four counters $10AD4 up by one, each back to 0 at its limit ($12FFA). */
    static int turnCounters(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        m.write32(0x10ad4, m.read32(0x10ad4) + 0x1010101);
        for (int i = 0; i < 4; i++) {
            int v = (byte) m.read8(0x10ad4 + i), limit = (byte) m.read8(0x12ffa + i);
            m.write8(0x10ad4 + i, v < limit ? v : v - limit);
        }
        return a4;
    }

    /** $13522: Stix (out: $1750B bit 1) at most 8 pixels above and in front: animation $13554. */
    static int stixInside(NativeContext c, Actor o, int a4) {
        GameMemory m = c.ram;
        if ((m.read8(0x1750b) & 2) != 0) {
            int dx = (short) (m.stix.px() + 8 - o.px());
            int dy = (short) (o.py() - m.stix.py());
            if (dx >= 0 && dx <= 0x0a && dy >= 0 && dy <= 8) {
                o.animation(0x13554);
            }
        }
        return a4;
    }

    /**
     * $13F00 / $13F6C: another random sprite of the four from {@code first}; on {@code last}, after
     * the delay +$48, the script goes to {@code next} (its return address in +$36).
     */
    private static int randomFace(NativeContext c, Actor o, int a4, int first, int last, int next) {
        int delay = (short) (o.wordAt(0x48) - 1);
        o.wordAt(0x48, delay);
        int sprite;
        do {
            sprite = (c.random() & 6) + first;
        } while (sprite == o.sprite());
        o.sprite(sprite);
        if (sprite == last && delay <= 0) {
            o.animationReturn(a4);
            return next;
        }
        return a4;
    }

    private static int floatAt(Actor o, int a4, int y) {
        o.y(y);
        o.vy(0);
        return a4;
    }

    /** $144CE / $1459E: on the line $10A5E (24 pixels below), 4 pixels to the left. */
    static int driftLeft(NativeContext c, Actor o, int a4) {
        o.x(o.x() - 0x40000);
        o.vx(0);
        return floatAt(o, a4, c.ram.read32(LINE) + 0x180000);
    }
}
