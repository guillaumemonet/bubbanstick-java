package bubba.game;

import bubba.world.Actor;
import bubba.world.Actors;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * Physics of the objects of behaviour engine 8 (opcode $04, 0xEAB6) and the map / platform
 * probes it uses (0xF3E6, 0xF2C2). Exact ports; positions are 16.16 (int part = high word).
 * Work variables of the original kept in memory: $CAC2 slide flag, $CAC4 y probed, $CAC8
 * attributes, $CACA platform top, $CACC/$CAD0 platform velocity, $CAD4 platform search flag,
 * $CAD6 y for the platform search.
 */
final class ObjectPhysics {

    private ObjectPhysics() {
    }

    static void register(Map<Integer, Ports.Port> ports) {
        ports.put(0xf3e6, port(c -> c.d[0] = groundProbe(c.mem, c.mem.actor(c.a[5]), c.d[0], c.d[1]), 0));
        ports.put(0xf2c2, port(c -> {
            int r = slopeProbe(c.mem, c.mem.actor(c.a[5]), c.d[0], c.d[1]);
            c.d[0] = (c.d[0] & 0xffff0000) | (r >>> 16);
            c.d[3] = r & 0xffff;
        }, 0, 3));
    }

    private static Ports.Port port(M68k.Hook h, int... outputs) {
        return new Ports.Port() {
            @Override
            public void run(M68k c) {
                h.run(c);
            }

            @Override
            public int[] outputs() {
                return outputs;
            }
        };
    }

    private static int w(GameMemory m, int a) {
        return (short) m.read16(a);
    }

    // ------------------------------------------------------------------ 0xEAB6

    /** Snap of a coordinate (Actor part) against a block edge, before / after (+$14/$18 or $16/$1A). */
    private static int snapAfter(int v, int off, int size) {
        return (short) ((((v + off + size - 16) | 15) - off - size) + 1);
    }

    private static int snapBefore(int v, int off) {
        return (short) (((v + off + 16) & 0xfff0) - off);
    }

    /**
     * Engine 8 opcode $04 (n, gravity.l): one physics step. Horizontal move by velocity + the
     * pushes +$40/+$3C (stops at walls), standing on a moving platform (+$48), gravity, slopes
     * (slide speed $1089C on blocks with bit 8), ground / ceiling / ladders and the special
     * blocks (bit 2 = bounce up at -12, bit 6 = springs: they push up, fire held = higher), all
     * with the probes 0xF3E6 / 0xF2C2. Returns the script pointer for the end of the frame.
     */
    static int step(M68k c, Actor o, int a4) {
        GameMemory m = c.mem;
        o.mapHits(0);
        m.write8(0xcac2, 0);
        if (o.landedLow() != 0) {
            int v = o.vx();
            if (v != 0) {
                v = Math.max(-0x20000, Math.min(0x20000, v)); // 0xEE60
            }
            o.vx(v);
        }
        // ---- horizontal
        int vx = o.vx() + o.carryX() + o.pushX();
        int x = o.x() + vx;
        int xi = (short) (x >> 16), xf = x & 0xffff;
        m.write8(0xcad4, 0);
        int f = groundProbe(m, o, xi, (short) o.lastPy());
        if ((f & 4) != 0) {
            // 0xEE8C: thrown back from a wall
            int d2 = (o.vx() & 0xffff0000) | ((o.vx() + o.pushPx()) & 0xffff);
            if (d2 != 0) {
                xi = d2 < 0 ? snapBefore(xi, (short) o.boxX()) : snapAfter(xi, (short) o.boxX(), (short) o.boxWidth());
                o.vx(0xfffc0000);
                o.pushX(0);
                xf = 0;
            }
            o.x((xi << 16) | xf);
        } else {
            if ((f & 0x21) != 0 && vx != 0) {
                if (vx < 0) {
                    xi = snapBefore(xi, (short) o.boxX());
                    o.wallHit(0xff);
                } else {
                    xi = snapAfter(xi, (short) o.boxX(), (short) o.boxWidth());
                    o.wallHit(1);
                }
                o.vx(0);
                xf = 0;
            }
            o.x((xi << 16) | xf);
        }
        // ---- gravity / platform carry (0xEB68)
        Actor plat = o.carrier();
        if (o.landed() != 0 && plat.exists() && (short) plat.state() > 0) {
            int d0 = 1;
            int d1 = (short) plat.pvy();
            if (d1 > 0) {
                d0 = d1 + 1;
            }
            o.vy(d0 << 16);
        } else {
            o.vy(o.vy() + m.read32(a4 + 2));
        }
        o.landed(0);
        o.carried(0);
        o.bumped(0);
        o.carrierRef(0);
        o.carryX(0);
        o.pushX(0);
        o.landedLow(0);
        int y = o.vy() + o.y();
        if ((short) ((y >> 16) + o.boxY()) < 0) {
            y = 0;
            o.vy(0);
        }
        int yi = (short) (y >> 16), yf = y & 0xffff;
        int d0;
        if ((short) o.pvy() >= 0) {
            int slope = slopeProbe(m, o, (short) o.px(), yi);
            d0 = slope >>> 16;
            int d3 = slope & 0xffff;
            if ((d0 & 0x200) != 0) {
                o.landedLow(0xff);
            }
            if (d3 != 0) {
                yi = (short) d3;
                if (m.read16(0xcac2) == 0 && (d0 & 0x100) != 0) {
                    m.write8(0xcac2, 0xff);
                    int slide = m.read32(0x1089c);
                    boolean neg = (d0 & 0x80) != 0;
                    d0 &= ~0x80;
                    o.pushX(neg ? -slide : slide);
                }
            }
        }
        // ---- ground / platforms (0xEC14)
        m.write8(0xcad4, 0xff);
        m.write16(0xcad6, yi);
        d0 = groundProbe(m, o, (short) o.px(), yi);
        boolean onPlatform = m.read16(0xcac2) == 0 && o.carried() != 0;
        int mode; // 0 = 0xED4E, 1 = 0xEE20, 2 = 0xEE38, 3 = 0xED58
        if (onPlatform) {
            yi = (short) (m.read16(0xcaca) - 1);
            int saved = m.read16(0xcac8);
            platformPush(m, o);
            m.write16(0xcac8, saved);
            m.write8(0xcad4, 0);
            int savedD0 = m.read32(0xcad0);
            int savedC8 = m.read16(0xcac8);
            int g = groundProbe(m, o, (short) o.px(), yi);
            m.write16(0xcac8, savedC8);
            m.write32(0xcad0, savedD0);
            if ((g & 0xfffd) != 0) {
                int d7 = o.vy() + 0xe400 + m.read32(0xcad0);
                if (d7 < 0) {
                    d7 += o.y();
                    yi = snapBefore((short) (d7 >> 16), (short) o.boxY());
                    o.floorHit(0xff);
                } else {
                    d7 += o.y();
                    yi = snapAfter((short) (d7 >> 16), (short) o.boxY(), (short) o.boxHeight());
                    o.floorHit(1);
                }
                yf = d7 & 0xffff;
            }
            d0 = m.read16(0xcac8);
            if (d0 == 0) {
                mode = 1;
            } else if ((d0 & 0x40) != 0) {
                int v = -o.vy();
                if ((byte) m.read8(0x8269) < 0) {
                    v -= 0x10000;
                    o.vy(v);
                    mode = 2;
                } else if (v >= 0xfffc0000) {
                    mode = 1;
                } else {
                    o.vy(v + 0x40000);
                    mode = 2;
                }
            } else if ((d0 & 0x21) != 0 || (d0 & 2) != 0 || (d0 & 0x20) != 0 || (d0 & 0x200) != 0) {
                mode = 1;
            } else {
                mode = 3;
            }
        } else {
            mode = 0;
        }
        if (mode == 0) {
            if ((d0 & 0x200) != 0) {
                o.landedLow(0xff);
            }
            mode = 3;
        }
        int dy = (short) o.boxY(), h = (short) o.boxHeight();
        if (mode == 3) {
            mode = -1;
            if (o.vy() >= 0) {
                if ((d0 & 4) != 0) {
                    o.landed(0xff);
                    o.vy(0xfff40000);
                    yi = (short) (((yi + dy + h - 16) | 15) - dy - h); // 0xEDC4
                    mode = 2;
                } else if ((d0 & 2) != 0 && (short) o.pvy() >= 0
                        && (short) ((yi + dy + h - 1) & 15) <= (short) o.pvy()) {
                    mode = 4; // 0xEE06
                } else if ((d0 & 0x40) != 0) {
                    o.landed(0);
                    int v = -o.vy();
                    if (v >= 0xfffc0000) {
                        mode = 4;
                    } else {
                        o.vy(v + 0x40000);
                        yi = (short) (((yi + dy + h - 16) | 15) - dy - h);
                        mode = 2;
                    }
                }
            }
            if (mode == -1) { // 0xEDDE
                if ((d0 & 0x21) == 0) {
                    mode = 2;
                } else if ((short) o.pvy() >= 0) {
                    mode = 4;
                } else {
                    yi = snapBefore(yi, dy);
                    o.vy(0);
                    o.floorHit(0xff);
                    yf = 0;
                    mode = 2;
                }
            }
        }
        if (mode == 4) {
            yi = snapAfter(yi, dy, h);
            mode = 1;
        }
        if (mode == 1) { // 0xEE20
            o.vy(0x10000);
            o.landed(0xff);
            o.floorHit(1);
            yf = 0;
        }
        o.y((yi << 16) | (yf & 0xffff));
        // count (0xEE44)
        int n = m.read16(a4);
        int t = (o.step() + 1) & 0xffff;
        o.step(t);
        if (n == t) {
            o.step(0);
            return a4 + 6;
        }
        return a4 - 2;
    }

    /** 0xEEE8: horizontal push of the platform (+$40), stopped by walls. */
    private static void platformPush(GameMemory m, Actor o) {
        int x = o.x() + o.carryX();
        int xi = (short) (x >> 16), xf = x & 0xffff;
        m.write8(0xcad4, 0);
        int f = groundProbe(m, o, xi, (short) o.lastPy());
        if ((f & 0x21) != 0) {
            int d2 = o.vx() + o.carryX();
            if (d2 != 0) {
                xi = d2 < 0 ? snapBefore(xi, (short) o.boxX()) : snapAfter(xi, (short) o.boxX(), (short) o.boxWidth());
                o.carryX(0);
                xf = 0;
            }
        }
        o.x((xi << 16) | xf);
    }

    // ------------------------------------------------------------------ 0xF3E6

    /**
     * Attributes under the box of o at (x, y) (blocks marked $A lose bits 1-2), then, when the
     * object falls or stands ($2C >= 0) and $CAD4 is set: is it standing on Stix (thrown and
     * planted, its +$83 bit 1) or on the top of a big object with +$83 bit 1 (lifts, logs...)?
     * The highest such top below the feet wins: +$48 = that object, $CACA = its top,
     * $CACC/$CAD0 = its velocity, +$6B set.
     */
    static int groundProbe(GameMemory m, Actor o, int x, int y) {
        m.write16(0xcac8, 0);
        m.write16(0xcaca, 0x7fff);
        int x0 = (short) (x + o.boxX());
        int y0 = (short) (y + o.boxY());
        int x1 = (short) (x0 + o.boxWidth());
        int y1 = (short) (y0 + o.boxHeight());
        int rowBytes = m.read16(0x10a48);
        int map = m.read32(0x10888), table = m.read32(0x10890);
        int a0 = map + (short) ((short) (x0 & 0xfff0) >> 3)
                + (int) ((long) (((short) (y0 & 0xfff0) >> 4) & 0xffff) * rowBytes);
        if ((x1 & 15) != 0) {
            x1 = (short) ((x1 + 16) & 0xfff0);
        }
        int cols = (short) ((short) (x1 - (x0 & 0xfff0)) >> 4) & 0xffff;
        if ((y1 & 15) != 0) {
            y1 = (short) ((y1 + 16) & 0xfff0);
        }
        int rows = (short) ((short) (y1 - (y0 & 0xfff0)) >> 4);
        int d0 = 0;
        int a4 = a0;
        if (rows - 1 >= 0) {
            for (int k = 0; k < rows - 1; k++) {
                for (int i = 0; i < cols; i++) {
                    d0 |= m.read16(table + m.read16(a0));
                    a0 += 2;
                }
                a4 += rowBytes;
                a0 = a4;
            }
            d0 &= 0xffd1;
        }
        for (int i = 0; i < cols; i++) {
            int attr = m.read16(table + m.read16(a0));
            a0 += 2;
            if ((attr & 0xa) == 0xa) {
                attr &= 0xfff9;
            }
            d0 |= attr;
        }
        m.write16(0xcac8, d0);
        platforms(m, o);
        return m.read16(0xcac8);
    }

    private static void platforms(GameMemory m, Actor o) {
        if (o.carrierRef() != 0) {
            return;
        }
        m.write32(0xcacc, 0);
        m.write32(0xcad0, 0);
        if ((short) o.pvy() < 0 || m.read16(0xcad4) == 0) {
            return;
        }
        m.write16(0xcad4, 0);
        int x = (short) o.px(), y = w(m, 0xcad6);
        if ((m.stix.solidity() & 2) != 0) {
            int dx = (short) (x - m.stix.px() - 0x14);
            if (dx <= 0 && (short) (dx + 0x28) >= 0) {
                int dy = (short) (y - m.stix.py());
                if (dy >= 0 && dy <= 0x10) {
                    o.carried(0xff);
                    o.zone(0xff);
                    o.carrierRef(m.stix.address);
                    m.write16(0xcaca, m.stix.py() + 1);
                    m.write32(0xcacc, m.stix.vx());
                    m.write32(0xcad0, m.stix.vy());
                    return;
                }
            }
        }
        int left = (short) (x + o.boxX());
        int right = (short) (left + o.boxWidth());
        int feet = (short) (y + o.boxY() + o.boxHeight());
        Actor best = null;
        int a6 = w(m, 0xcaca);
        for (int slot = Actors.BIG; ; slot += Actor.SIZE) {
            Actor p = m.actor(slot);
            int st = (short) p.state();
            if (st < 0) {
                break;
            }
            if (st == 0 || (p.solidity() & 2) == 0) {
                continue;
            }
            int top = (short) (p.py() + p.boxY());
            if (top > a6) {
                continue;
            }
            int l = (short) (p.px() + p.boxX());
            if (right <= l) {
                continue;
            }
            int r = (short) (l + p.boxWidth());
            if (left >= r) {
                continue;
            }
            int d = (short) (feet - top);
            if (d < 0) {
                continue;
            }
            d = (short) (d + p.pvy());
            if (d > (short) o.pvy()) {
                continue;
            }
            a6 = (short) (top - o.boxY() - o.boxHeight() + 1);
            best = p;
        }
        o.carrierRef(best == null ? 0 : best.address);
        if (best != null) {
            m.write16(0xcaca, a6);
            o.carried(0xff);
            m.write32(0xcad0, best.vy());
            m.write32(0xcacc, best.vx() + best.pushX());
        }
    }

    // ------------------------------------------------------------------ 0xF2C2

    /**
     * Ground under the centre of the feet of o at (x, y): high word = attributes of that cell (or of the
     * slope), low word = corrected y of the object when it is on a slope / a ground top (0 = none).
     * Sets +$64 (on the ground) in some cases.
     */
    static int slopeProbe(GameMemory m, Actor o, int x, int y) {
        m.write16(0xcac4, y);
        int cx = (short) (x + o.boxX() + ((short) o.boxWidth() >> 1));
        int feet = (short) (y + o.boxY() + o.boxHeight());
        int rowBytes = m.read16(0x10a48);
        int table = m.read32(0x10890);
        int a0 = m.read32(0x10888) + (short) ((short) (cx & 0xfff0) >> 3)
                + (int) ((long) (((short) feet >> 4) & 0xffff) * rowBytes);
        int d5 = cx, d6 = feet, d3 = 0;
        int d2 = m.read16(a0);
        int d1 = m.read16(table + d2);
        boolean slope;
        int keep;
        if ((d1 & 0x10) != 0) {
            if ((d1 & 2) != 0 && (short) o.pvy() >= 0 && (short) (m.read16(0xcac4) - d3) > 8) {
                keep = d1;
                d6 |= 15;
                d3 = d6;
                a0 -= rowBytes;
                d2 = m.read16(a0);
                d1 = m.read16(table + d2);
                if ((d1 & 8) != 0) {
                    slope = true;
                } else {
                    d3 = 0;
                    d1 = keep;
                    slope = false;
                }
            } else {
                keep = d1;
                d3 = (short) ((d6 - 16) | 15);
                d6 = d3;
                a0 -= rowBytes;
                d2 = m.read16(a0);
                d1 = m.read16(table + d2);
                if ((d1 & 8) != 0) {
                    slope = true;
                } else {
                    o.landed(0xff);
                    d1 = keep;
                    slope = false;
                }
            }
        } else {
            slope = (d1 & 8) != 0;
        }
        if (slope) {
            d3 = d6 & 0xfff0;
            d2 = (d2 + (d5 & 15)) & 0xffff;
            d3 = (short) (d3 + (byte) m.read8(table + d2 + 0x42));
            if (d3 > (short) d6) {
                return d1 << 16;
            }
            if ((d1 & 2) != 0 && (short) o.pvy() >= 0 && (short) (m.read16(0xcac4) - d3) > 8) {
                return d1 << 16;
            }
            o.landed(0xff);
        }
        if ((d3 & 0xffff) != 0) {
            d3 = (short) (d3 - o.boxY() - o.boxHeight() + 1);
        }
        return d1 << 16 | (d3 & 0xffff);
    }
}
