package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

import static bubba.game.Regs.*;

/**
 * The map before each stage (code 0x532 and its routines), ported register by register like
 * the rest of the game: the 68000 version stays the reference of the verification mode
 * ({@code -Dbubba.verifyPorts=true} with {@code dev.MapProbe}).
 * <p>
 * Work area of the map in the code segment: $4D4 scroll (6 longs: position, speed, step, max
 * speed, target, slowing point), $4EC / $4EE scroll copies, $4F2 table of 16 pointers into the
 * unpacked data, $1B82 / $1B86 playfield bitmaps, $1B8A sprite list, $E66 copper pointers.
 * Chip addresses: the copper list at $6321C ($6327E, $63296, $632AE, $632EA...).
 */
final class MapPorts {

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
    private static final int CUSTOM = 0xdff000;

    private MapPorts() {
    }

    static void register(Map<Integer, Ports.Port> ports) {
        add(ports, 0x9e2, MapPorts::scrollTo);
        add(ports, 0xa14, MapPorts::scrollStep);
        add(ports, 0xe76, MapPorts::objects);
        add(ports, 0x1218, MapPorts::newAnim);
        add(ports, 0x123c, MapPorts::anims);
        add(ports, 0x1282, MapPorts::sprites);
        add(ports, 0x14f2, MapPorts::tiles);
    }

    /**
     * $1282: the map's sprites (list $18CE: x, y, height, flags, control word pointers): for
     * the animated ones (flags < 0, records of 14 bytes at $1818), when the delay runs out, the
     * next frame is blitted into the sprite data (twice for a pair); then the control words
     * (VSTART/HSTART, VSTOP and the high bits) from the position relative to the scroll.
     */
    static void sprites(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        a[0] = 0x18d0;
        d[0] = sw(d[0], m.read16(0x18ce));
        a[2] = 0x1818;
        d[1] = swap(m.read32(0x4d4));
        d[2] = sw(d[2], m.read16(0x4ec));
        d[1] = sw(d[1], d[1] - 0x90);
        d[2] = sw(d[2], d[2] - 0x90);
        a[4] = (short) d[1];
        a[5] = (short) d[2];
        a[6] = CUSTOM;
        m.write32(a[6] + 0x40, 0x09f00000);
        d[7] = -1;
        m.write32(a[6] + 0x44, d[7]);
        d[7] = 0;
        m.write32(a[6] + 0x64, d[7]);
        do {
            d[2] = (short) m.read16(a[0]);
            d[3] = (short) m.read16(a[0] + 2);
            d[4] = (short) m.read16(a[0] + 4);
            d[7] = m.read32(a[0] + 6);
            a[0] += 10;
            if (d[7] < 0) {
                if (m.read8(a[2] + 6) != 0) {
                    int t = (m.read8(a[2] + 9) - 1) & 0xff;
                    m.write8(a[2] + 9, t);
                    if (t == 0) {
                        int saved = a[5];
                        a[5] = m.read32(a[2] + 0xa);
                        d[6] = sw(d[6], m.read8(a[2] + 8) * 2);
                        m.write8(a[2] + 9, m.read8(a[5] + (short) d[6] + 1));
                        d[5] = sb(6, m.read8(a[5] + (short) d[6]));
                        d[5] = (d[5] & 0xffff) * m.read16(a[2] + 4); // mulu.w
                        d[5] += m.read32(a[2]);
                        m.write32(a[6] + 0x50, d[5]);
                        d[5] = m.read32(a[0]) + 4;
                        m.write32(a[6] + 0x54, d[5]);
                        d[5] = sw(d[5], ((d[4] << 7) + 1));
                        m.write16(a[6] + 0x58, d[5]);
                        a[5] = (short) saved; // movea.w (a7)+
                        if ((short) d[7] < 0) { // the pair's second sprite: A goes on
                            d[6] = m.read32(a[0] + 4) + 4;
                            m.write32(a[6] + 0x54, d[6]);
                            m.write16(a[6] + 0x58, d[5]);
                        }
                        m.write8(a[2] + 8, m.read8(a[2] + 8) + 1);
                        d[5] = sb(d[5], m.read8(a[2] + 7));
                        if ((byte) d[5] <= (byte) m.read8(a[2] + 8)) {
                            if (m.read8(a[0] - 3) == 0) {
                                m.write8(a[2] + 6, 0);
                            } else {
                                m.write8(a[2] + 8, 0);
                            }
                        }
                    }
                }
                a[2] += 0xe;
            }
            a[3] = m.read32(a[0]);
            a[0] += 4;
            d[1] = sw(d[1], (byte) d[7] < 0 ? a[5] : a[4]);
            d[2] = sw(d[2], d[2] - d[1]);
            if ((short) d[2] < 0) {
                d[2] = sw(d[2], 0);
            } else if ((short) d[2] > 0x1c0) {
                d[2] = sw(d[2], 0x1c0);
            }
            d[3] = sw(d[3], d[3] + 0x2c);
            if ((short) d[3] < 0) {
                d[3] = sw(d[3], 0);
            }
            // control words, built through the X flag as in the original
            int d5 = (d[3] + d[4]) & 0xffff;
            d5 = (d5 << 2) & 0xffff;
            int x = d[7] >> 15 & 1;                       // add.w d7,d7
            d[7] = sw(d[7], d[7] << 1);
            int nx = d5 >> 15 & 1;                         // addx.w d5,d5
            d5 = ((d5 << 1) | x) & 0xffff;
            x = nx;
            x = d5 >> 12 & 1;                              // lsl.w #4,d5
            d5 = (d5 << 4) & 0xffff;
            x = d[3] >> 8 & 1;                             // lsl.w #8,d3
            d[3] = sw(d[3], d[3] << 8);
            nx = d5 >> 15 & 1;                             // addx.w d5,d5
            d5 = ((d5 << 1) | x) & 0xffff;
            x = nx;
            nx = d5 >> 7 & 1;                              // addx.b d5,d5
            d5 = (d5 & 0xff00) | (((d5 << 1) | x) & 0xff);
            x = d[2] & 1;                                  // lsr.w #1,d2
            d[2] = sw(d[2], (d[2] & 0xffff) >>> 1);
            d5 = (d5 & 0xff00) | (((d5 << 1) | x) & 0xff); // addx.b d5,d5
            d[5] = sw(d[5], d5);
            d[3] = sb(d[3], d[2]);
            m.write16(a[3], d[3]);
            m.write16(a[3] + 2, d[5]);
            a[3] += 4;
            if ((short) d[7] < 0) {
                a[3] = m.read32(a[0]);
                m.write16(a[3], d[3]);
                m.write16(a[3] + 2, d[5]);
                a[3] += 4;
            }
            a[0] += 4;
        } while (dbra(d, 0));
    }

    /**
     * $14F2: the animated parts of the picture (list $1B8E, 14 bytes each: delay, frames,
     * frame, playfield, first image, destination, script): at the end of the delay, the next
     * image (24 bytes of $4FA) is written one byte per line into its playfield (rows of $40 or
     * $2A bytes).
     */
    static void tiles(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        d[0] = sw(d[0], m.read16(0x1b8e));
        a[0] = 0x1b90;
        while (dbra(d, 0)) {
            int t = (m.read8(a[0]) - 1) & 0xff;
            m.write8(a[0], t);
            if (t == 0) {
                d[1] = sw(d[1], m.read8(a[0] + 2));
                m.write8(a[0] + 2, m.read8(a[0] + 2) + 1);
                d[2] = sb(d[2], m.read8(a[0] + 1));
                if ((d[2] & 0xff) == m.read8(a[0] + 2)) {
                    m.write8(a[0] + 2, 0);
                }
                a[1] = m.read32(a[0] + 0xa);
                d[1] = sw(d[1], d[1] + d[1]);
                m.write8(a[0], m.read8(a[1] + (short) d[1] + 1));
                d[2] = sw(d[2], m.read8(a[1] + (short) d[1]) + m.read16(a[0] + 4));
                a[1] = m.read32(a[0] + 6);
                a[2] = m.read32(0x4fa);
                d[2] = sw(d[2], d[2] << 3);
                d[1] = sw(d[1], d[2]);
                d[2] = sw(d[2], d[2] + d[2] + d[1]);
                a[2] += (short) d[2];
                int row = m.read8(a[0] + 3) == 0 ? 0x40 : 0x2a;
                for (int k = 0; k < 24; k++) {
                    m.write8(a[1] + k * row, m.read8(a[2] + k));
                }
                a[2] += 24;
            }
            a[0] += 0xe;
        }
    }

    /** dbra on the low word of a register: true while it has not reached -1. */
    private static boolean dbra(int[] r, int i) {
        r[i] = sw(r[i], r[i] - 1);
        return (r[i] & 0xffff) != 0xffff;
    }

    /** $E76: the map's objects (a6 = $18D0): $E8A, $103A, $105C, then $1176. */
    static void objects(M68k c) {
        c.a[6] = 0x18d0;
        cycle(c);
        copperSprites(c);
        bubba(c);
        lastStage(c);
    }

    /**
     * $E8A: every $50 frames ($F42), the two groups of objects swap ($F44 rotated): their
     * columns are restarted through {@link #newAnim}, their animation records ($1818 / $1826)
     * re-armed, and 6 longs of sprite pointers ($100A / $1022) copied to ($E56). While the
     * current group's record is idle, its 1 or 4 columns are cleared.
     */
    static void cycle(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        a[0] = 0xf42;
        a[1] = a[6];
        int t = (short) m.read16(0xf42) - 1;
        m.write16(0xf42, t);
        if (t <= 0) {
            m.write16(0xf42, 0x50);
            int w = m.read16(0xf44);
            w = ((w << 1) | (w >>> 15)) & 0xffff; // rol.w
            m.write16(0xf44, w);
            a[0] = 0xf46;
            if ((short) w < 0) {
                m.write16(0xf42, 0xdc);
                a[1] = a[6] + 0x12;
                d[0] = 3;
                d[1] = 0xfffffff0;
                do {
                    m.write32(a[1], d[1]);
                    a[1] = a[6] + 0x12;
                } while (dbra(d, 0));
                a[2] = a[6];
                a[3] = 0x1818;
                a[4] = 0xf4e;
                a[5] = 0x100a;
                d[3] = 0;
            } else {
                d[1] = 0xfffffff0;
                m.write32(a[1], d[1]);
                a[2] = a[6] + 0x12;
                a[3] = 0x1826;
                a[4] = 0xfe8;
                a[5] = 0x1022;
                d[3] = 3;
            }
            m.write32(a[0], a[2]);
            m.write32(a[0] + 4, a[3]);
            a[0] += 8;
            d[4] = sw(d[4], d[3]);
            d[0] = sw(d[0], m.read16(a[4]));
            d[1] = sw(d[1], m.read16(a[4] + 2));
            a[4] += 4;
            a[1] = a[2];
            do {
                a[0] = a[4];
                newAnim(c);
                d[0] = sw(d[0], d[0] + 0x10);
                a[1] += 0x12;
            } while (dbra(d, 4));
            do {
                m.write8(a[3] + 6, 0xff);
                m.write8(a[3] + 8, 0);
                m.write8(a[3] + 9, 1);
                a[3] += 0xe;
            } while (dbra(d, 3));
            a[2] = m.read32(0xe56);
            d[0] = 5;
            do {
                m.write32(a[2], m.read32(a[5]));
                a[5] += 4;
                a[2] += 4;
            } while (dbra(d, 0));
        }
        a[1] = m.read32(0xf4a);
        if (m.read8(a[1] + 6) != 0) {
            return;
        }
        a[1] = m.read32(0xf46);
        d[0] = 3;
        d[1] = sw(d[1], m.read16(0xf44));
        if ((short) d[1] < 0) {
            d[0] = 0;
        }
        do {
            m.write32(a[1], 0);
            a[1] += 0x12;
        } while (dbra(d, 0));
    }

    /** $103A: two sprite control words copied into the copper list (pointers at $1050). */
    static void copperSprites(M68k c) {
        GameMemory m = c.mem;
        int[] a = c.a;
        a[0] = m.read32(0x1050); // movem.l L_01050(pc): shown 2 bytes too low by the disassembler
        a[1] = m.read32(0x1054);
        a[2] = m.read32(0x1058);
        m.write16(a[2], m.read16(a[0]));
        m.write16(a[2] + 4, m.read16(a[0] + 2));
        a[0] += 4;
        m.write16(a[2] + 8, m.read16(a[1]));
        m.write16(a[2] + 0xc, m.read16(a[1] + 2));
        a[1] += 4;
    }

    /**
     * $105C: Bubba on the map. Timer $10D4; once the scroll has stopped ($4DC = 0), his 4
     * animation records ($187A) start (table $10DC, $24 frames), then he keeps walking
     * (table $10E2, or $112C when $10D7 is set: facing left, columns from x + $30 going left).
     */
    static void bubba(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        int t = (short) m.read16(0x10d4) - 1;
        m.write16(0x10d4, t);
        a[0] = 0x10d6;
        if (t > 0) {
            return;
        }
        int v = (short) m.read16(0x10d6);
        a[0] = 0x10d8;
        if (v >= 0) {
            d[1] = m.read32(0x4dc);
            if (d[1] != 0) {
                return;
            }
            m.write8(0x10d6, 0xff);
            a[1] = 0x187a;
            d[0] = 3;
            do {
                m.write8(a[1] + 6, 0xff);
                m.write8(a[1] + 8, 0);
                m.write8(a[1] + 9, 1);
                a[1] += 0xe;
            } while (dbra(d, 0));
            a[4] = 0x10dc;
            d[0] = 0x24;
        } else {
            a[4] = 0x10e2;
            d[0] = 0x18;
            d[2] = sb(d[2], m.read8(0x10d7));
            if ((d[2] & 0xff) != 0) {
                a[4] = 0x112c;
            }
        }
        m.write16(a[0] - 4, d[0]);
        d[0] = sw(d[0], m.read16(a[0]));
        d[1] = sw(d[1], m.read16(a[0] + 2));
        a[0] += 4;
        d[7] = 3;
        a[1] = a[6] + 0xea;
        d[6] = 0x10;
        d[2] = sb(d[2], m.read8(0x10d7));
        if ((d[2] & 0xff) != 0) {
            d[0] = sw(d[0], d[0] + 0x30);
            d[6] = sw(d[6], -d[6]);
        }
        do {
            a[0] = a[4];
            newAnim(c);
            d[0] = sw(d[0], d[0] + d[6]);
            a[1] += 0x12;
        } while (dbra(d, 7));
    }

    /**
     * $1176: on the maps after stage 4 ($7EF8 > 3), once the scroll is past $C7: the colours of
     * the last part (tables $22BA, $17DE / $1808) are set once ($1212), and the two sprites of
     * $1A30 are moved into the copper list ($1214) then cleared.
     */
    static void lastStage(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        d[0] = sw(d[0], m.read16(0x7ef8));
        int t = (short) d[0] - 3;
        d[0] = sw(d[0], t);
        if (t <= 0) {
            return;
        }
        a[0] = m.read32(0x1214);
        boolean before = (short) m.read16(0x4d4) < 0xc7;
        m.write8(a[0] - 0x1a, before ? 0xff : 0);
        if (before) {
            return;
        }
        a[0] = 0x1212;
        if ((byte) m.read8(0x1212) >= 0) {
            m.write8(0x1212, 0xff);
            a[1] = 0x1a04;
            d[0] = 2;
            do {
                m.write16(a[1], 0x8c);
                a[1] += 0x12;
            } while (dbra(d, 0));
            a[0] = 0x22ba;
            a[1] = m.read32(0xe62);
            d[0] = 7;
            do {
                a[1] += 2;
                m.write16(a[1], m.read16(a[0]));
                a[0] += 2;
                a[1] += 2;
            } while (dbra(d, 0));
            a[0] = 0x17de;
            a[1] = 0x1808;
            while (true) {
                d[0] = sw(d[0], m.read16(a[0]));
                a[0] += 2;
                if ((short) d[0] < 0) {
                    break;
                }
                d[0] = sw(d[0], m.read16(a[0]));
                d[1] = sw(d[1], m.read16(a[0] + 2));
                a[0] += 4;
                a[0] += 2 * (short) d[0];
                d[1] = sw(d[1], d[1] - 0x1a2);
                a[2] = 0x22ac + (short) d[1];
                d[0] = sw(d[0], d[0] - 1);
                a[3] = m.read32(a[1]);
                a[1] += 4;
                do {
                    a[3] += 2;
                    m.write16(a[3], m.read16(a[2]));
                    a[2] += 2;
                    a[3] += 2;
                } while (dbra(d, 0));
            }
        }
        a[0] = m.read32(0x1214);
        a[1] = 0x1a30;
        a[2] = m.read32(0x1a30);
        a[3] = m.read32(0x1a34);
        m.write16(a[0], m.read16(a[2]));
        m.write16(a[2], 0);
        m.write16(a[0] + 4, m.read16(a[2] + 2));
        m.write16(a[2] + 2, 0);
        a[2] += 4;
        m.write16(a[0] + 8, m.read16(a[3]));
        m.write16(a[3], 0);
        m.write16(a[0] + 0xc, m.read16(a[3] + 2));
        m.write16(a[3] + 2, 0);
        a[3] += 4;
    }

    /**
     * $1218: a new animation in the first free record of the 8 at $1A80 (d0 / d1 written to
     * (a1), then frame count from (a0), target a1, script a0).
     */
    static void newAnim(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        a[2] = 0x1a74;
        d[2] = 7;
        int v;
        while (true) {
            a[2] += 0xc;
            v = (short) m.read16(a[2]);
            if (v <= 0 || !dbra(d, 2)) {
                break;
            }
        }
        if (v > 0) {
            return;
        }
        m.write16(a[1], d[0]);
        m.write16(a[1] + 2, d[1]);
        m.write16(a[2], m.read16(a[0]));
        a[0] += 2;
        m.write32(a[2] + 2, a[1]);
        m.write32(a[2] + 6, a[0]);
        m.write8(a[2] + 10, 0);
        m.write8(a[2] + 11, 1);
        a[2] += 12;
    }

    /**
     * $123C: the 8 animation records of $1A80 (frames left, target, script, step, delay):
     * when the delay runs out, the next step (dx, dy, delay) moves the target.
     */
    static void anims(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        a[0] = 0x1a80;
        d[0] = 7;
        do {
            if ((short) m.read16(a[0]) > 0) {
                int t = (m.read8(a[0] + 0xb) - 1) & 0xff;
                m.write8(a[0] + 0xb, t);
                if (t == 0) {
                    m.write16(a[0], m.read16(a[0]) - 1);
                    d[1] = m.read8(a[0] + 0xa);
                    d[2] = sw(d[2], d[1]);
                    d[1] = sw(d[1], d[1] + d[1]);
                    d[1] = sw(d[1], d[1] + d[2]);
                    d[1] += m.read32(a[0] + 6);
                    a[1] = d[1];
                    d[1] = sw(d[1], (byte) m.read8(a[1]));
                    d[2] = sw(d[2], (byte) m.read8(a[1] + 1));
                    m.write8(a[0] + 0xb, m.read8(a[1] + 2));
                    a[1] = m.read32(a[0] + 2);
                    m.write16(a[1], m.read16(a[1]) + d[1]);
                    m.write16(a[1] + 2, m.read16(a[1] + 2) + d[2]);
                    a[1] += 4;
                    m.write8(a[0] + 0xa, m.read8(a[0] + 0xa) + 1);
                }
            }
            a[0] += 0xc;
        } while (dbra(d, 0));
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

    /**
     * $9E2: scroll towards d0.w (target in the high word): the slowing point is a quarter of
     * the way before it, the step = max speed / (distance / 4) (divu.w, kept on overflow).
     */
    static void scrollTo(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        d[0] = (d[0] & 0xffff) << 16;
        a[0] = 0x4d4;
        d[4] = d[0];
        d[0] = m.read32(0x4d4);
        d[3] = m.read32(0x4e0);
        d[1] = 0;
        d[6] = (d[4] - d[0]) >> 2;
        d[5] = d[4] - d[6];
        d[6] = swap(d[6]);
        d[2] = d[3];
        int div = d[6] & 0xffff;
        if (div == 0) {
            d[2] = 0;
        } else {
            long q = Integer.toUnsignedLong(d[2]) / div;
            if (q <= 0xffff) { // divu.w overflow: the register is kept
                long r = Integer.toUnsignedLong(d[2]) % div;
                d[2] = (int) (r << 16 | q);
            }
            d[2] = (short) d[2]; // ext.l
        }
        m.write32(0x4d4, d[0]);
        m.write32(0x4d8, d[1]);
        m.write32(0x4dc, d[2]);
        m.write32(0x4e0, d[3]);
        m.write32(0x4e4, d[4]);
        m.write32(0x4e8, d[5]);
    }

    /**
     * $A14: one step of the scroll ($4D4: speed up to the max, slow down after the slowing
     * point, stop on the target), then the bitplane pointers of both playfields and of the
     * lower part in the copper list, the scroll delays, new colours when a 16-pixel column is
     * crossed, the sprite x of the map's objects, and two blits (a new column of the picture,
     * the matching column of the lower part).
     */
    static void scrollStep(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        int d0 = m.read32(0x4d4), d1 = m.read32(0x4d8), d2 = m.read32(0x4dc), d3 = m.read32(0x4e0);
        int d4 = m.read32(0x4e4), d5 = m.read32(0x4e8), d6 = d[6], d7 = d[7];
        int a0 = 0x4d4, a1, a2, a3 = a[3], a4, a5, a6;
        if (d4 > d0) {
            if (d0 < d5) {
                d1 += d2;
                if (d1 > d3) {
                    d1 = d3;
                }
            } else {
                d1 -= d2;
            }
            d0 += d1;
        } else {
            d0 = m.read32(0x4e4);
            d1 = 0;
            d2 = 0;
        }
        m.write32(0x4d4, d0);
        m.write32(0x4d8, d1);
        m.write32(0x4dc, d2);
        m.write32(0x4e0, d3);
        a0 = m.read32(0x1b82);
        a1 = m.read32(0x1b86);
        d1 = d0;
        d0 += d0;
        d2 = d0;
        d0 += d0;
        d0 += d2;
        d0 = swap(d0);
        m.write16(0x4ec, d0);
        d2 = sw(d2, -(d0 & 0xffff));
        d0 = sw(d0, (short) (d0 & 0xfff0) >> 3);
        a0 += (short) d0;
        a6 = a0;
        d2 = sw(d2, d2 & 0xf);
        if ((d2 & 0xffff) == 0) {
            a0 -= 2;
        }
        d1 = swap(d1);
        d0 = sw(d0, d1);
        d1 = sw(d1, -(d0 & 0xffff));
        d0 = sw(d0, (short) (d0 & 0xfff0) >> 3);
        a1 += (short) d0;
        d1 = sw(d1, d1 & 0xf);
        if ((d1 & 0xffff) == 0) {
            a1 -= 2;
        }
        d1 = sw(d1, (d1 << 4) | (d2 & 0xffff));
        push(c, a6 + 0x2f40);
        a4 = a0 + 0x2f40;
        a5 = m.read32(0xe66);
        m.write16(a5 + 2, d1);
        a2 = 0;
        d0 = sw(d0, m.read16(0x4d4));
        d2 = sw(d2, d0);
        d0 = sw(d0, d0 - 0x28);
        if ((short) d0 >= 0) {
            d0 = sw(d0, d0 + 8);
            a2 = 0xffff8000; // lea $8000.w: sign-extended (no blit of the lower part)
            d7 = 0;
            d3 = sw(d3, m.read16(0x4ee));
            d2 = sw(d2, (d2 & 0xffff) >>> 4);
            d3 = sw(d3, (d3 & 0xffff) >>> 4);
            if ((d2 & 0xffff) != (d3 & 0xffff)) {
                d7 = sb(d7, (short) d0 < 0x40 ? 0xff : 0);
                m.write16(0x4ee, m.read16(0x4d4));
                a2 = m.read32(0x4f6);
                a0 = m.read32(0xe66) - 0x1e;
                a3 = 0x632ea;
                d2 = sw(d2, 6);
                do {
                    m.write16(a3, m.read16(a2));
                    a3 += 4;
                    m.write16(a0, m.read16(a2));
                    a2 += 2;
                    a0 += 4;
                    d2 = sw(d2, d2 - 1);
                } while ((d2 & 0xffff) != 0xffff);
            }
            d0 = sw(d0, (d0 & 0xffff) >>> 4);
            d2 = sw(d2, d0);
            d2 = (d2 & 0xffff) * 0x240;
            a2 += (short) d2;
            d0 = sw(d0, d0 + 0xf);
            d0 = sw(d0, d0 + d0);
            a0 = m.read32(0x1b82) + (short) d0;
            a6 = a0;
            d1 = sw(d1, d1 & 0xf0);
            d2 = sw(d2, d1);
            if ((d2 & 0xffff) == 0) {
                a0 -= 2;
            }
            d2 = sw(d2, (d2 & 0xffff) >>> 4);
            d1 = sw(d1, d1 | (d2 & 0xffff));
            if ((d7 & 0xff) != 0) {
                d6 = a0;
                d7 = a2;
                d0 = sw(d0, d0 - 0x1e);
                a2 = 0x2260;
                d0 = sw(d0, d0 + d0);
                d3 = (short) m.read16(a2 + (short) d0);     // movem.w: sign-extended
                d4 = (short) m.read16(a2 + (short) d0 + 2);
                a2 = m.read32(0x2270);
                a3 = 0x2242 + (short) d4;
                while (true) {
                    d3 = sw(d3, d3 - 1);
                    if ((d3 & 0xffff) == 0xffff) {
                        break;
                    }
                    a0 = a6 + 0x28 + (short) m.read16(a3);
                    a3 += 2;
                    m.write32(a2 + 6, a0);
                    a2 += 0xe;
                }
                m.write32(0x2270, a2);
                a0 = d6;
                a2 = d7;
            }
        }
        push(c, a2);
        m.write16(0x632ae, d1);
        a5 += 6;
        a2 = 0x6327e;
        a3 = 0x63296;
        d0 = 2;
        do {
            d1 = a0;
            m.write16(a2, d1);
            d1 = swap(d1);
            m.write16(a2 + 4, d1);
            a2 += 8;
            d1 = a1;
            m.write16(a3, d1);
            d1 = swap(d1);
            m.write16(a3 + 4, d1);
            a3 += 8;
            d1 = a4;
            m.write16(a5, d1);
            d1 = swap(d1);
            m.write16(a5 + 4, d1);
            a5 += 8;
            a0 += 0x2a;
            a1 += 0x40;
            a4 += 0x2a;
            d0 = sw(d0, d0 - 1);
        } while ((d0 & 0xffff) != 0xffff);
        d7 = sw(d7, -(m.read16(0x4d4) & 0xfffc));
        d2 = sw(d2, d7);
        d7 = sw(d7, d7 + 0x180);
        d7 = sw(d7, ((d7 & 0xffff) >>> 1) | 1);
        a0 = m.read32(0x1b8a);
        a1 = 0x1af6;
        d0 = 0x44;
        do {
            d1 = sw(d1, m.read16(a1));
            a1 += 2;
            m.write8(a0 + (short) d1 + 1, d7);
            d0 = sw(d0, d0 - 1);
        } while ((d0 & 0xffff) != 0xffff);
        d2 = sw(d2, d2 + 0x210);
        if ((short) d2 > 0x1fc) {
            d2 = sw(d2, 0x1fc);
        }
        d2 = sw(d2, ((d2 & 0xffff) >>> 1) | 1);
        a0 = m.read32(0x1b8a);
        a1 = 0x1b0c;
        d0 = 0x17;
        do {
            d1 = sw(d1, m.read16(a1));
            a1 += 2;
            m.write8(a0 + (short) d1 + 0xd, d2);
            d0 = sw(d0, d0 - 1);
        } while ((d0 & 0xffff) != 0xffff);
        d1 = sb(d1, m.read8(0x1b80));
        if ((d1 & 0xff) != 0) {
            a[7] += 8; // both pushed values dropped
        } else {
            a5 = CUSTOM;
            d0 = -1;
            m.write32(a5 + 0x44, d0);
            m.write16(a5 + 0x66, 0x28);
            m.write32(a5 + 0x40, 0x09000000);
            d0 = pop(c);
            if (d0 >= 0) { // a new column of the picture (a2 = 0: cleared)
                if (d0 != 0) {
                    m.write16(a5 + 0x40, 0x9f0);
                }
                a1 = a6 + 0x28;
                m.write16(a5 + 0x64, 0);
                m.write32(a5 + 0x50, d0);
                m.write32(a5 + 0x54, a1);
                m.write16(a5 + 0x58, 0x4801);
            }
            a2 = pop(c) + 0x28;
            a1 = 0;
            d1 = sw(d1, 0x900);
            d0 = sw(d0, m.read16(0x4ec));
            if ((short) d0 >= 0x430) {
                d0 = sw(d0, ((d0 & 0xffff) - 0x430) >>> 4);
                d0 = (d0 & 0xffff) * 0x300;
                a1 = m.read32(0x52a) + (short) d0;
                d1 = sw(d1, 0x9f0);
            } else {
                d0 = sw(d0, d0 - 0x430);
            }
            m.write16(a5 + 0x40, d1);
            m.write16(a5 + 0x64, 0);
            m.write32(a5 + 0x50, a1);
            m.write32(a5 + 0x54, a2);
            m.write16(a5 + 0x58, 0x6001);
        }
        d[0] = d0;
        d[1] = d1;
        d[2] = d2;
        d[3] = d3;
        d[4] = d4;
        d[5] = d5;
        d[6] = d6;
        d[7] = d7;
        a[0] = a0;
        a[1] = a1;
        a[2] = a2;
        a[3] = a3;
        a[4] = a4;
        a[5] = a5;
        a[6] = a6;
    }
}
