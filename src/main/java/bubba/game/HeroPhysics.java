package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * 0xD042: Bubba's movement against the map and the solid objects, once per frame. Exact port of
 * the routine and of everything it calls (0xD604, 0xD688, 0xD6EA, 0xD7D2, 0xD9C6, 0xDC1C,
 * 0xCCCA, 0xCDF6); 0xD850 (hurt) is called through the port table.
 * <p>
 * The original passes positions in registers as words, or as "swapped" longs (integer part in
 * the low word, fraction in the high word: {@code swap(position)}); the ports keep that form
 * where the fraction matters. Oddities of the original are kept (they are the game's
 * behaviour): e.g. 0xD452 compares the attributes instead of the speed, 0xD5EA tests a bit of
 * $F888 chosen by +$70, the map lookups index with the whole mulu long (its upper word too).
 * <p>
 * Work variables: $CAC2 (slope step done), $CAC6 (+$72 of the previous frame), $CAC8 (block
 * attributes under the box, 0xCDF6), $CACA (top of the carrier), $CACC / $CAD0 (carrier speed),
 * $CAD4 (test the carriers), $CAD6 (y tested), $CAD8 (attributes under the feet, 0xCCCA).
 * Note: the disassembly shows the PC-relative btst/movem addresses 2 bytes too low.
 */
final class HeroPhysics {

    private static final int H = HeroHandlers.HERO;

    private final M68k c;
    private final GameMemory m;

    private HeroPhysics(M68k c) {
        this.c = c;
        this.m = c.mem;
    }

    static void register(Map<Integer, Ports.Port> ports) {
        ports.put(0xd042, c -> { // no register in, none read after it
            move(c);
            Calls.scramble(c);
        });
    }

    /** 0xD042. */
    static void move(M68k c) {
        new HeroPhysics(c).move();
    }

    // ------------------------------------------------------------------ helpers

    private int r8(int a) {
        return m.read8(a);
    }

    private int r16(int a) {
        return m.read16(a);
    }

    private int s16(int a) {
        return (short) m.read16(a);
    }

    private int r32(int a) {
        return m.read32(a);
    }

    private void w8(int a, int v) {
        m.write8(a, v);
    }

    private void w16(int a, int v) {
        m.write16(a, v);
    }

    private void w32(int a, int v) {
        m.write32(a, v);
    }

    private void bset70(int bit) {
        w8(H + 0x70, r8(H + 0x70) | (1 << bit));
    }

    private static int mulu(int a, int b) {
        return (a & 0xffff) * (b & 0xffff);
    }

    /** asr.w #4 (a word). */
    private static int asr4(int x) {
        return ((short) x >> 4) & 0xffff;
    }

    /** Position (word) moved against a wall on its right: box offset {@code off}, width {@code w}. */
    private static int snapRight(int pos, int off, int w) {
        return ((pos + off + w - 0x10) | 0xf) - off - w + 1;
    }

    /** Position (word) moved against a wall on its left: box offset {@code off}. */
    private static int snapLeft(int pos, int off) {
        return ((pos + off + 0x10) & 0xfff0) - off;
    }

    /** 0xD850: Bubba hurt (kind: 0 wall, 8 spikes under, $C / $E crushed). */
    private void hurt(int kind) {
        Calls.scramble(c);
        c.d[6] = kind;
        c.a[5] = H;
        Calls.call(c, 0xd850);
    }

    // ------------------------------------------------------------------ 0xD042

    private void move() {
        w8(0xcac6, r8(H + 0x72));
        w32(0x17506, 0);
        w8(H + 0x64, 0);
        w8(H + 0x6d, 0);
        int x = r32(H + 2);
        if (x < 0x100000) {
            x = 0x100000;
            w32(H + 0x28, 0);
        } else if (x > r32(0x108da)) {
            x = r32(0x108da);
            w32(H + 0x28, 0);
        }
        w32(H + 2, x);
        w16(H + 0x20, r16(H + 2));
        w16(H + 0x24, r16(H + 6));
        w16(H + 0x58, r16(H + 0x2c));
        w32(H + 0x3c, 0);
        w32(H + 0x40, 0);
        w16(H + 0x66, 0);
        w8(H + 0x70, 0);
        int state = r16(0xbda4);
        if (state == 0x26 || state == 0x34) {
            return;
        }
        w8(0xcac2, 0);
        if (r8(H + 0x74) != 0) {
            w32(H + 0x28, r32(H + 0x28) >> 1); // 0xD604
        }
        // horizontal
        boolean side = solids(swap(r32(H + 2) + r32(H + 0x28)), r16(H + 6), 0);
        if (side || r32(H + 0x28) != 0) {
            int xs = swap(r32(H + 2) + r32(H + 0x28));
            w8(0xcad4, 0);
            int attrs = blocks(xs, r16(H + 0x24));
            if ((attrs & 4) != 0 && r16(H + 0x3a) == 0 && r8(0x10aba) == 0) {
                spikesSide(xs);
            } else {
                if ((attrs & 1) != 0) {
                    int t = r32(H + 0x28) + r32(H + 2) - r32(0xcae2);
                    if (t != 0) {
                        if (t < 0) {
                            xs = sw(xs, snapLeft(xs, s16(H + 0x14)));
                            bset70(2);
                        } else {
                            xs = sw(xs, snapRight(xs, s16(H + 0x14), s16(H + 0x18)));
                            bset70(3);
                        }
                        w32(H + 0x28, 0);
                        w32(H + 0x3c, 0);
                        xs &= 0xffff;
                    }
                }
                w32(H + 2, swap(xs));
            }
        }
        // 0xD182: vertical; on a carrier going up, its speed
        if (r8(H + 0x72) != 0) {
            int carrier = r32(H + 0x48);
            if (carrier != 0 && r16(carrier) != 0 && (3 & r16(carrier + 0x82)) != 0) {
                w8(carrier + 0x62, 0);
                int root = carrier;
                while (r8(root + 0x6b) != 0) {
                    root = r32(root + 0x48);
                }
                int vy = r16(root + 0x2c);
                if ((short) vy >= 0) {
                    w32(H + 0x2c, ((vy + 2) & 0xffff) << 16);
                }
            }
        }
        int older = r16(0x11120), oldest = r16(0x11122); // movem.w $11120, d2-d3
        w16(0x11120, r16(H + 0x2c));
        w16(0x11122, older);
        w16(0x11124, oldest);
        w16(H + 0x66, r16(H + 0x66) | r16(0xcac8));
        w8(H + 0x72, 0);
        w32(H + 0x48, 0);
        int vy = r32(H + 0x2c) + r32(H + 0x5c);
        if (vy >= 0) {
            if (vy > 0xf0000) {
                vy = 0xf0000;
            }
        } else if (vy < 0xfff00001) {
            vy = 0xfff00001;
        }
        w8(H + 0x74, 0);
        w32(H + 0x2c, vy);
        int y = vy + r32(H + 6);
        if ((short) (swap(y) + r16(H + 0x16)) < 0) {
            y = 0;
            w32(H + 0x2c, 0);
        }
        int ys = swap(y);
        w16(0xcad8, 0);
        if (s16(H + 0x2c) >= 0) {
            int[] ground = ground(r16(H + 2), ys);
            int attrs = ground[0], top = ground[1];
            w16(0xcad8, attrs);
            if ((attrs & 0x200) != 0) {
                w8(H + 0x74, 0xff);
            }
            if (top != 0) {
                ys = sw(ys, top);
                if (r16(0xcac2) == 0 && (attrs & 0x100) != 0) {
                    w8(0xcac2, 0xff);
                    int push = r32(0x1089c);
                    if ((attrs & 0x80) != 0) {
                        push = -push;
                    }
                    w32(H + 0x3c, push);
                    slopePush(push);
                }
            }
        }
        landing(ys);
    }

    /** 0xD280..0xD600: the landing, {@code ys} = the new y, swapped. */
    private void landing(int ys) {
        w8(0xcad4, 0xff);
        w16(0xcad6, ys);
        int attrs = blocks(r16(H + 2), ys);
        if (s16(H + 0x44) != 0) {
            ys = r16(H + 0x46); // 0xCDF6 against an object's side: its y
        }
        if (r16(0xcac2) != 0 || r8(H + 0x64) == 0) {
            if ((attrs & 0x200) != 0) { // 0xD3DE
                w8(H + 0x74, 0xff);
            }
            notOnCarrier(attrs, ys);
            return;
        }
        ys = sw(ys, r16(0xcaca) - 1);
        int carrierVx = r32(0xcacc);
        if (carrierVx != 0) {
            w32(H + 0x40, carrierVx);
            int saved = r16(0xcac8);
            carried();
            w16(0xcac8, saved);
        }
        w8(0xcad4, 0);
        int sCad0 = r32(0xcad0), sCac8 = r16(0xcac8), s64 = r16(H + 0x64);
        int under = blocks(r16(H + 2), ys) & 0x13;
        w16(H + 0x64, s64);
        w16(0xcac8, sCac8);
        w32(0xcad0, sCad0);
        if (under != 0) {
            int prev = ys;
            int v = r32(H + 0x2c) + r32(H + 0x5c) + r32(0xcad0);
            if (v >= 0) {
                ys = swap(v + r32(H + 6));
                ys = sw(ys, snapRight(ys, s16(H + 0x16), s16(H + 0x1a)));
            } else if ((under & 2) != 0) {
                ys = prev;
            } else {
                ys = swap(v + r32(H + 6));
                ys = sw(ys, snapLeft(ys, s16(H + 0x16)));
            }
        }
        // 0xD354
        attrs = r16(0xcac8);
        w8(r32(H + 0x48) + 0x62, 0xff);
        if ((attrs & 0x2d7) == 0) {
            onGround(ys);
            return;
        }
        if ((attrs & 0x40) != 0) { // a spring
            w8(H + 0x72, 0);
            if (r8(0xcac6) != 0) {
                onGround(ys);
                return;
            }
            int vy = -(r32(H + 0x2c) - r32(r32(H + 0x48) + 0x2c));
            if ((r8(0x8269) & 1) != 0) {
                vy -= 0x30000;
            } else {
                if (vy >= 0xfffc0000) {
                    onGround(ys);
                    return;
                }
                vy += 0x40000;
            }
            w32(H + 0x2c, vy);
            w8(H + 0x71, 0xff);
            setY(ys);
            return;
        }
        if ((attrs & 3) != 0) {
            onGround(ys);
            return;
        }
        if ((attrs & 0x200) != 0) {
            w8(H + 0x74, 0xff);
            onGround(ys);
            return;
        }
        notOnCarrier(attrs, ys);
    }

    /** 0xD3E8: the map under Bubba (attributes of 0xCDF6). */
    private void notOnCarrier(int attrs, int ys) {
        if ((attrs & 4) != 0 && r16(H + 0x3a) == 0 && r8(0x10aba) == 0) {
            hurt(8);
            if (s16(H + 0x2c) < 0) {
                rising(attrs, ys);
                return;
            }
            w32(H + 0x2c, 0xfff40000);
            bounce(ys);
            return;
        }
        if (s16(H + 0x2c) < 0) {
            rising(attrs, ys);
            return;
        }
        if ((attrs & 2) != 0 && s16(H + 0x2c) >= 0 && ((ys - 1) & 0xf) <= s16(H + 0x2c)) {
            landOnBlock(attrs, ys);
            return;
        }
        if ((attrs & 0x40) == 0) {
            rising(attrs, ys);
            return;
        }
        w8(H + 0x72, 0);
        int vy = -r32(H + 0x2c);
        if ((r8(0x8269) & 1) != 0) {
            vy -= 0x30000;
        } else {
            // cmpi.l #$FFFC0000, d0 in the original (d1 meant): d0 holds the attributes
            // (0..$FFFF), so this is always taken
            if (attrs >= 0xfffc0000) {
                landOnBlock(attrs, ys);
                return;
            }
            vy += 0x40000;
        }
        w32(H + 0x2c, vy);
        w8(H + 0x71, 0xff);
        bounce(ys);
    }

    /** 0xD470: on top of the block, then 0xD5D0. */
    private void bounce(int ys) {
        int top = s16(H + 0x16), height = s16(H + 0x1a);
        setY(sw(ys, ((ys + top + height - 0x10) | 0xf) - top - height));
    }

    /** 0xD48C. */
    private void rising(int attrs, int ys) {
        if ((attrs & 1) == 0) {
            edge(attrs, ys);
            return;
        }
        if ((r8(0xcac8) & 4) == 0) {
            boolean was = (attrs & 0x400) != 0;
            attrs &= ~0x400;
            if (was) {
                onGround(ys);
                return;
            }
        }
        if (s16(H + 0x2c) >= 0) {
            landOnBlock(attrs, ys);
            return;
        }
        ys = sw(ys, snapLeft(ys, s16(H + 0x16))); // head against the ceiling
        w32(H + 0x2c, 0);
        setYWhole(ys);
    }

    /** 0xD4BC: on the block (unless attribute 8), on the ground. */
    private void landOnBlock(int attrs, int ys) {
        if ((attrs & 8) == 0) {
            ys = sw(ys, snapRight(ys, s16(H + 0x16), s16(H + 0x1a)));
        }
        onGround(ys);
    }

    /** 0xD4DC. */
    private void onGround(int ys) {
        w32(H + 0x2c, r32(H + 0x60));
        w8(H + 0x72, 0xff);
        setYWhole(ys);
    }

    /** 0xD4E6: y without fraction. */
    private void setYWhole(int ys) {
        w32(H + 6, swap(ys) & 0xffff0000);
        hurtByFlags();
    }

    /** 0xD4F2: an edge under the feet ($CAD8 bit 7): balancing (state $2E), or nothing. */
    private void edge(int attrs, int ys) {
        if ((r8(0xcad9) & 0x80) == 0) {
            setY(ys);
            return;
        }
        int vy = s16(H + 0x2c);
        if (vy < 0) {
            setY(ys);
            return;
        }
        if (r16(0x108b6) == 0 && r8(0x10aba) != 0) {
            setY(ys);
            return;
        }
        if (((ys - 1) & 0xf) > vy) {
            setY(ys);
            return;
        }
        if ((r8(0xcad8) & 1) != 0) {
            setY(ys);
            return;
        }
        int state = r16(0xbda4);
        if (state == 0x30) {
            setY(ys);
            return;
        }
        if (state == 0x2e || (state == 4 && r16(H + 0x4e) == 6)) {
            landOnBlock(attrs, ys);
            return;
        }
        if (r8(0xcac6) == 0 && s16(H + 0x2c) <= 1) {
            setY(ys);
            return;
        }
        // 0xD55C: state $2E (like 0xA318, and the epilogue's frame)
        w16(H + 0x4c, 0);
        w16(H + 0x5a, 0);
        w8(H + 0x5b, 0xff);
        w8(H + 0x6c, 0);
        int work = HeroHandlers.WORK;
        w32(work, 0);
        w16(work + 4, r16(0xbda4));
        boolean sound = true;
        int sub = 0;
        if (r8(H + 0x56) != 0 && (short) (r16(H + 0x2c) - 1) <= 0) {
            sound = false;
            if (state == 0xc) {
                sub = 0x22;
            }
        }
        if (sound) {
            sub = 0x18;
            w16(work, 0xfc18);
            w8(work + 2, 0xff);
            HeroHandlers.sound(c, 0, 0, H);
        }
        w16(H + 0x4e, sub);
        w16(0xbda4, 0x2e);
        int frames = r16(0xa04c + 0x2e) + r16(H + 0x4e);
        w16(H + 0x50, r16(0xa04c + 0x38 + (short) frames));
        w32(H + 0x28, 0);
        landOnBlock(attrs, ys);
    }

    /** 0xD5D0: y with its fraction. */
    private void setY(int ys) {
        w32(H + 6, swap(ys));
        hurtByFlags();
    }

    /** 0xD5D6: crushed (+$70 sides: bits of $F888) unless invulnerable. */
    private void hurtByFlags() {
        if (r8(H + 0x72) != 0) {
            bset70(1);
        }
        int flags = r8(H + 0x70);
        if ((0xf888 & (1 << (flags & 31))) == 0) { // move.w #$F888, d1 / btst d0, d1
            return;
        }
        if (r16(H + 0x3a) != 0) {
            return;
        }
        hurt((byte) (flags - 0xc) >= 0 ? 0xe : 0xc);
    }

    // ------------------------------------------------------------------ 0xD688

    /** 0xD688: spikes on the side: pushed back, hurt. {@code xs} = new x, swapped. */
    private void spikesSide(int xs) {
        int speed = r32(H + 0x28);
        speed = sw(speed, speed + r16(H + 0x3c));
        if (speed != 0) {
            if (speed > 0) {
                xs = sw(xs, snapRight(xs, s16(H + 0x14), s16(H + 0x18)));
                w32(H + 0x28, 0xfffc0000);
            } else {
                xs = sw(xs, snapLeft(xs, s16(H + 0x14)));
                w32(H + 0x28, 0x40000);
            }
            w32(H + 0x3c, 0);
            xs &= 0xffff;
            hurt(0);
        }
        w32(H + 2, swap(xs));
    }

    // ------------------------------------------------------------------ 0xD6EA

    /** 0xD6EA: a slope pushes Bubba sideways by {@code push}. */
    private void slopePush(int push) {
        int xs = swap(r32(H + 2) + push);
        int savedSpeed = r32(H + 0x28);
        int pushed = xs;
        w32(H + 0x28, r32(H + 0x28) + push);
        boolean blocked = solids(xs, r16(H + 0x24), 0);
        xs = pushed;
        if (blocked) {
            xs = swap(r32(H + 2) + r32(H + 0x28)) & 0xffff;
            w32(H + 0x3c, 0);
        } else {
            w32(H + 0x28, savedSpeed);
            w8(0xcad4, 0);
            int attrs = blocks(xs, r16(H + 0x24));
            if ((attrs & 1) != 0) {
                int speed = r32(H + 0x28) + r32(H + 0x3c);
                if (speed != 0) {
                    boolean wallAbove = false;
                    if (s16(H + 0x16) < (short) 0xffe0) {
                        // the block above the head, in front ((a0,d1.l) twice: the row's upper
                        // word counted again, as the original does)
                        int row = mulu(asr4(r16(H + 0x24) + r16(H + 0x16)), r16(0x10a48));
                        int map = r32(0x10888) + row;
                        int index = sw(row, 2 * asr4(xs));
                        index = sw(index, r16(map + index));
                        if ((r16(r32(0x10890) + index) & 1) != 0) {
                            w8(0xbda1, 2); // scripted joystick: down, 1 frame
                            w16(0xbda2, 1);
                            wallAbove = true;
                        }
                    }
                    if (!wallAbove) {
                        if (speed >= 0) {
                            xs = sw(xs, snapRight(xs, s16(H + 0x14), s16(H + 0x18)));
                        } else {
                            xs = sw(xs, snapLeft(xs, s16(H + 0x14)));
                        }
                        w32(H + 0x3c, 0);
                        xs &= 0xffff;
                    }
                }
            }
        }
        w32(H + 2, swap(xs));
    }

    // ------------------------------------------------------------------ 0xD7D2

    /** 0xD7D2: moved by the carrier's x speed (+$40). */
    private void carried() {
        int xs = swap(r32(H + 2) + r32(H + 0x40));
        w8(0xcad4, 0);
        int sCad0 = r32(0xcad0);
        int attrs = blocks(xs, r16(H + 0x24));
        w32(0xcad0, sCad0);
        if ((attrs & 1) != 0) {
            int speed = r32(H + 0x28) + r32(H + 0x40);
            if (speed != 0) {
                if (speed > 0) {
                    xs = sw(xs, snapRight(xs, s16(H + 0x14), s16(H + 0x18)));
                } else {
                    xs = sw(xs, snapLeft(xs, s16(H + 0x14)));
                }
                w32(H + 0x40, 0);
                xs &= 0xffff;
            }
        }
        w32(H + 2, swap(xs));
    }

    // ------------------------------------------------------------------ 0xD9C6

    /**
     * Solid objects ($1767A) against Bubba's box at (x, y) (words): pushed from the side
     * ({@code mode} 0, the map in front tested first) or landing on / hitting them from below
     * (mode not 0, and after a landing). Returns true when +$44 (side) is not 0.
     */
    private boolean solids(int x, int y, int mode) {
        w32(H + 0x44, 0);
        int x0 = (short) (x + r16(H + 0x14));
        int x1 = (short) (x0 + r16(H + 0x18));
        int y0 = (short) (y + r16(H + 0x16));
        int y1 = (short) (y0 + r16(H + 0x1a));
        int n = r16(0x1767a);
        int relSpeed = 0; // a3: Bubba's x speed when the map in front is free, else 0
        if (n != 0 && (mode & 0xffff) == 0) {
            int width = s16(0x10a48);
            int row = mulu(asr4(y0), width);
            int speed = r32(H + 0x28) + r32(H + 0x40) + r32(H + 0x3c);
            if (speed != 0) {
                int col = asr4(speed > 0 ? x1 : x0);
                row = sw(row, row + 2 * col);
                int map = r32(0x10888) + row;
                int attrsTable = r32(0x10890);
                int index = row;
                int rows = asr4(y1 - 1 - y0); // dbra count
                int attrs = 0;
                do {
                    index = sw(index, r16(map));
                    attrs |= r16(attrsTable + index);
                    map += (short) width;
                    rows = (rows - 1) & 0xffff;
                } while (rows != 0xffff);
                if ((attrs & 1) == 0) {
                    relSpeed = speed;
                } else if (speed < 0) { // the box against the wall
                    int d = -x0 & 0xf;
                    x0 = (short) (x0 + d);
                    x1 = (short) (x1 + d);
                } else {
                    int d = x1 & 0xf;
                    x0 = (short) (x0 - d);
                    x1 = (short) (x1 - d);
                }
            }
            mode = 0;
        } else if (n == 0) {
            return false;
        }
        for (int i = 0; i < n; i++) {
            int o = r32(0x1767c + 4 * i);
            int left = (short) (r16(o + 2) + r16(o + 0x14));
            if (x1 < left) {
                continue;
            }
            int right = (short) (left + r16(o + 0x18));
            if (x0 > right) {
                continue;
            }
            int top = (short) (r16(o + 6) + r16(o + 0x16));
            if (y1 <= top) {
                continue;
            }
            int bottom = (short) (top + r16(o + 0x1a));
            if (y0 >= bottom) {
                continue;
            }
            // 0xDA9C: touching
            if ((mode & 0xffff) == 0) {
                if (pushedBySide(o, x0, x1, left, relSpeed)) {
                    break; // 0xDBF2: left and right both blocked
                }
                continue;
            }
            if (x1 == left || x0 == right) {
                continue;
            }
            int edge; // d5
            if (top > (short) (s16(H + 6) + s16(H + 0x16))) {
                // on top of the object, unless it rises faster than Bubba falls
                int root = o;
                while (r8(root + 0x6b) != 0) {
                    root = r32(root + 0x48);
                }
                if ((short) (y1 - top - 1 + r16(root + 0x2c)) > s16(H + 0x2c)) {
                    continue;
                }
                w32(H + 0x48, o);
                w16(0xcaca, r16(o + 6) + r16(o + 0x16) + 1);
                w8(H + 0x64, 0xff);
                w32(0xcad0, r32(o + 0x2c));
                w32(0xcacc, r32(o + 0x28));
                edge = top + r16(H + 0x16);
                w8(o + 0x62, 0xff);
                bset70(1);
                w16(H + 0x44, 1);
            } else {
                // 0xDB1A: under it
                if ((short) (y0 - bottom + 1 + r16(o + 0x2c)) < s16(H + 0x2c)) {
                    continue;
                }
                bset70(0);
                if ((r8(0xcac9) & 1) != 0) {
                    continue;
                }
                w32(H + 0x2c, 0);
                if ((r8(H + 0x70) & 2) != 0) {
                    continue;
                }
                w16(H + 0x44, 0xffff);
                edge = bottom;
            }
            // 0xDB50
            edge = edge + r16(H + 0x1a);
            w16(H + 0x46, edge);
            if (s16(H + 0x44) >= 0) {
                continue;
            }
            int fall = (edge << 16) - r32(H + 6);
            if (fall >= 0) {
                fall = mapUnder(fall);
                mode = 1;
            }
            w32(H + 0x2c, fall);
            if (fall == 0) {
                w32(H + 0x44, 0);
            }
        }
        return s16(H + 0x44) != 0;
    }

    /** 0xDB7E: pushed from the side by a moving object; true when blocked on both sides. */
    private boolean pushedBySide(int o, int x0, int x1, int left, int relSpeed) {
        int d = relSpeed - r32(o + 0x28);
        boolean fromLeft;
        if (d < 0) {
            fromLeft = false;
        } else if (d == 0) {
            fromLeft = !(s16(H + 2) > s16(o + 2));
        } else {
            fromLeft = true;
        }
        int to;
        if (fromLeft) {
            if ((short) (swap(d) + 1 - x1) + left < 0) { // add.w / blt: the true sum
                return false;
            }
            bset70(3);
            to = r16(o + 2) + r16(o + 0x14) - r16(H + 0x18) - r16(H + 0x14);
            w16(H + 0x44, 0xffff);
        } else {
            if ((short) (swap(d) - 1 - x0 + left) + s16(o + 0x18) > 0) {
                return false;
            }
            bset70(2);
            to = r16(o + 2) + r16(o + 0x14) + r16(o + 0x18) - r16(H + 0x14);
            w16(H + 0x44, 1);
        }
        // 0xDBE8
        if ((0xc & r8(H + 0x70)) == 0xc) {
            return true;
        }
        w32(H + 0x28, (to << 16) - r32(H + 2));
        w16(H + 0x66, r16(H + 0x66) | (r16(o + 0x82) & 0xf801));
        w32(0x17506, o);
        w8(H + 0x57, 0);
        return false;
    }

    // ------------------------------------------------------------------ 0xDC1C

    /** Landing on an object: the fall shortened when the map stops Bubba first. */
    private int mapUnder(int fall) {
        int ys = swap(r32(H + 6) + fall);
        int y = ys & 0xffff;
        int row = mulu(asr4(ys), r16(0x10a48));
        int x = (r16(H + 2) + r16(H + 0x14)) & 0xffff;
        int index = sw(row, row + 2 * (short) asr4(x));
        int columns = (x & 0xf) != 0 ? 2 : 1; // dbne count
        int map = index + r32(0x10888);
        int attrsTable = r32(0x10890);
        boolean hit = false;
        for (int i = columns; i >= 0; i--) {
            index = sw(index, r16(map));
            map += 2;
            if ((0x13 & r16(attrsTable + index)) != 0) {
                hit = true;
                break;
            }
        }
        if (hit) {
            map -= s16(0x10a48) + 2;
            index = sw(index, r16(map));
            if ((0x13 & r16(attrsTable + index)) != 0) {
                fall = sw(fall >>> 16, (fall >>> 16) - 0x10) << 16 | (fall & 0xffff);
            }
            fall -= (y & 0xf) << 16;
            if (fall < 0) {
                fall = 0;
            }
        }
        return fall;
    }

    // ------------------------------------------------------------------ 0xCCCA

    /**
     * Ground under the feet: the block under the box's bottom centre at (x, y) (words).
     * Returns {attributes, new y (a word) or 0}; may set +$72 (on the ground) and +$2C.
     */
    private int[] ground(int x, int y) {
        w16(0xcac4, y);
        int cx = (x + r16(H + 0x14) + ((short) r16(H + 0x18) >> 1)) & 0xffff;
        int by = (y + r16(H + 0x16) + r16(H + 0x1a)) & 0xffff;
        int width = r16(0x10a48);
        int row = mulu(asr4(by), width);
        int offset = sw(row, row + 2 * (short) asr4(cx)); // add.w twice on the mulu long
        int map = r32(0x10888) + offset;
        int top = 0;
        int block = r16(map);
        int attrsTable = r32(0x10890);
        int attrs = r16(attrsTable + block);
        int path;
        int bottom = by; // d6
        int saved = 0;
        if ((attrs & 0x10) == 0) {
            path = (attrs & 8) == 0 ? 2 : 1; // 0xCD66: 2 = 0xCD9C, 1 = 0xCD6C
        } else {
            boolean high = (attrs & 2) != 0 && s16(H + 0x2c) >= 0 && (short) (r16(0xcac4) - top) - 8 > 0;
            saved = attrs;
            bottom = high ? bottom | 0xf : ((bottom - 0x10) | 0xf) & 0xffff;
            top = bottom;
            map -= s16(0x10a48);
            block = r16(map);
            attrs = r16(attrsTable + block);
            if ((attrs & 8) != 0) {
                path = 1;
            } else {
                if (high) {
                    top = 0;
                } else {
                    w8(H + 0x72, 0xff);
                }
                path = 3; // 0xCD90
            }
        }
        if (path == 1) { // 0xCD6C: slope, its height per column at +$42 of the block's attributes
            top = bottom & 0xfff0;
            top = (top + (byte) r8(attrsTable + ((block + (cx & 0xf)) & 0xffff) + 0x42)) & 0xffff;
            if ((short) top > (short) bottom) {
                return new int[]{attrs, 0};
            }
            // 0xCDB2
            if ((attrs & 2) != 0 && s16(H + 0x2c) >= 0 && (short) (r16(0xcac4) - top) - 8 > 0) {
                return new int[]{attrs, 0};
            }
            w8(H + 0x72, 0xff);
            w32(H + 0x2c, r32(H + 0x60) * 2);
        } else if (path == 3) {
            w8(H + 0x72, 0xff);
            w32(H + 0x2c, r32(H + 0x60));
            attrs = saved;
        }
        // 0xCD9C
        if (top != 0) {
            top = (top - r16(H + 0x16) - r16(H + 0x1a) + 1) & 0xffff;
        }
        return new int[]{attrs, top};
    }

    // ------------------------------------------------------------------ 0xCDF6

    /**
     * Blocks under Bubba's box at (x, y) (words), or'ed into $CAC8 (returned); then, when $CAD4
     * is set (y in $CAD6), the solid objects (0xD9C6, mode 1: +$44 / +$46 set when on one's
     * side), Stix planted, and the objects that carry (+$83 bit 1).
     */
    private int blocks(int x, int y) {
        w16(0xcac8, 0);
        w16(0xcaca, 0x7fff);
        int x0 = (x + r16(H + 0x14)) & 0xffff;
        int y0 = (y + r16(H + 0x16)) & 0xffff;
        int x1 = (x0 + r16(H + 0x18)) & 0xffff;
        int y1 = (y0 + r16(H + 0x1a)) & 0xffff;
        int attrsTable = r32(0x10890);
        int row = mulu(asr4(y0), r16(0x10a48));
        int offset = sw(row, row + ((short) (x0 & 0xfff0) >> 3));
        int map = r32(0x10888) + offset;
        if ((x1 & 0xf) != 0) {
            x1 = (x1 + 0x10) & 0xfff0;
        }
        int cols = asr4(x1 - (x0 & 0xfff0)); // dbra counts (words)
        if ((y1 & 0xf) != 0) {
            y1 = (y1 + 0x10) & 0xfff0;
        }
        int rows = (asr4(y1 - (y0 & 0xfff0)) - 1) & 0xffff;
        int attrs = 0;
        int rowStart = map;
        if ((short) rows >= 0) {
            for (int r = 0; r < rows; r++) { // the full rows
                for (int k = 0; k < cols; k++) {
                    attrs |= r16(attrsTable + r16(map));
                    map += 2;
                }
                rowStart += s16(0x10a48);
                map = rowStart;
            }
            attrs &= 0xff55;
            attrs |= lastRow(attrsTable, map, cols, 0xa, false);
        } else {
            attrs |= lastRow(attrsTable, map, cols, rows, true);
        }
        attrs &= 0xffff;
        w16(0xcac8, attrs);
        w32(0xcacc, 0);
        w32(0xcad0, 0);
        if (r8(0xcad4) == 0) {
            return r16(0xcac8);
        }
        solids(r16(H + 2), r16(0xcad6), 1);
        attrs = r16(0xcac8);
        int side = s16(H + 0x44);
        if (side != 0) {
            if (side > 0) {
                attrs |= r16(r32(H + 0x48) + 0x82) & 0x240;
            }
            w16(0xcac8, attrs);
            return attrs;
        }
        if (s16(H + 0x2c) < 0) {
            return r16(0xcac8);
        }
        w8(0xcad4, 0);
        int ty = r16(0xcad6);
        int stix = H + 0x78; // Stix planted
        if ((r8(stix + 0x83) & 2) != 0) {
            int stixLeft = (short) ((s16(stix + 0xa) >= 8 ? -10 : -22) + r16(stix + 2));
            int dx = (short) r16(H + 2) - stixLeft;
            if (dx >= 0 && (short) dx <= 0x20) {
                int dy = (short) ty - s16(stix + 6);
                if (dy >= 0 && (short) dy - s16(H + 0x2c) <= 0) {
                    w8(H + 0x64, 0xff);
                    w8(H + 0x6d, 0xff);
                    w32(H + 0x48, stix);
                    w16(0xcaca, r16(stix + 6) + 1);
                    w32(0xcacc, r32(stix + 0x28));
                    w32(0xcad0, r32(stix + 0x2c));
                    return r16(0xcac8);
                }
            }
        }
        // 0xCF7A: the objects that carry (+$83 bit 1), active then big ones
        int bx0 = (short) (r16(H + 2) + r16(H + 0x14));
        int bx1 = (short) (bx0 + r16(H + 0x18));
        int bottom = (short) (ty + r16(H + 0x16) + r16(H + 0x1a));
        int carrier = 0;
        int best = s16(0xcaca); // a6: the highest top so far (as Bubba's y)
        for (int list : new int[]{0x17514, 0x17596}) {
            int n = r16(list);
            for (int i = 0; i < n; i++) {
                int o = r32(list + 2 + 4 * i);
                if ((r8(o + 0x83) & 2) == 0) {
                    continue;
                }
                int top = (short) (r16(o + 6) + r16(o + 0x16));
                if (top > (short) best) {
                    continue;
                }
                int left = (short) (r16(o + 2) + r16(o + 0x14));
                if (bx1 <= left) {
                    continue;
                }
                if (bx0 >= (short) (left + r16(o + 0x18))) {
                    continue;
                }
                int d = (short) (bottom - top);
                if (d < 0) {
                    continue;
                }
                if ((short) (d + r16(o + 0x2c)) > s16(H + 0x2c)) {
                    continue;
                }
                best = (short) (top - r16(H + 0x16) - r16(H + 0x1a) + 1);
                carrier = o;
            }
        }
        w32(H + 0x48, carrier);
        if (carrier != 0) {
            w16(0xcac8, r16(0xcac8) | (r16(carrier + 0x82) & 0x240));
            w16(0xcaca, best);
            w8(H + 0x64, 0xff);
            w32(0xcad0, r32(carrier + 0x2c));
            w32(0xcacc, r32(carrier + 0x28));
        }
        return r16(0xcac8);
    }

    /**
     * 0xCE9A loop: the last row of blocks, the attribute bits of {@code mask} kept only when all
     * set (slopes); {@code cols} dbra count, the loop entered at its body or at the dbra.
     */
    private int lastRow(int attrsTable, int map, int cols, int mask, boolean enterBody) {
        int n = (cols & 0xffff) + (enterBody ? 1 : 0);
        int attrs = 0;
        mask &= 0xffff;
        for (int k = 0; k < n; k++) {
            int a = r16(attrsTable + r16(map));
            map += 2;
            if ((a & mask) == mask) {
                a -= mask;
            }
            attrs |= a;
        }
        return attrs & 0xffff;
    }
}
