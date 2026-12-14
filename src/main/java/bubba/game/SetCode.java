package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.HashMap;
import java.util.Map;

/**
 * Routines of the levels' own code (set*.bin, loaded at $108EE), by level file id and address.
 * The object-script natives already ported to Java are in {@link bubba.entity.natives}; these
 * are the others (block animation callbacks, level start routines...).
 * <p>
 * Each routine is a plain Java method (memory = the emulated {@link GameMemory}); the hook
 * installed at the original address is a thin adapter that reads the input registers, calls it
 * and leaves every register as the original routine does (the scratch values included: the
 * verification compares them). A few routines whose scratch registers depend on 68000 details
 * all along (the stage 3 lava callback, the stage 4 current, the stage 5 block sequences) are
 * still written at register level.
 * <p>
 * Also 0xC67A (shared): start a block animation.
 */
final class SetCode {

    private SetCode() {
    }

    /** Ports of the level with this file id ("1", "5", "3", "4", "6"). */
    static Map<Integer, Ports.Port> forLevel(String fileId) {
        Map<Integer, Ports.Port> m = new HashMap<>();
        levelPorts(fileId, m);
        startRoutines(fileId, m);
        LevelNatives.register(fileId, m);
        if (fileId.equals("1")) {
            m.put(0x11ce0, new Ports.Port() {
                @Override
                public void run(M68k c) {
                    stage1LightsPort(c);
                }

                @Override
                public int[] outputs() {
                    return new int[]{1, 2, 3, 4, 5, 6, 7, 10, 14};
                }
            });
        }
        return m;
    }

    // ------------------------------------------------------------------ 0xC67A

    /** The block animation queue: a word count, then 20 entries of $16 bytes. */
    private static final int ANIM_QUEUE = 0xc750;
    private static final int ANIM_ENTRIES = 0x14;
    private static final int ANIM_ENTRY = 0x16;

    /**
     * 0xC67A adapter: d0 = size, d1 = step, a0 = frame list, a1 = source, a2 = destination.
     * Out: a6 = end of the entry, d7 = old count (low word), d0 = blit size (when started).
     */
    static void startAnim(M68k c) {
        int oldCount = c.mem.read16(ANIM_QUEUE);
        int end = startAnim(c.mem, c.a[0], c.d[0], c.a[1], c.a[2], c.d[1]);
        animRegs(c, oldCount, end, c.d[0]);
    }

    /**
     * 0xC67A: a new entry in the block animation queue $C750 (20 entries, the last free one):
     * timer 1, frame list, size, source, destination, step, blit size from the size. Returns the
     * end of the entry (the callers set its timer at -$16), or $C752 when the queue is full
     * (the callers still write the timer there).
     */
    static int startAnim(GameMemory m, int frames, int size, int source, int dest, int step) {
        int count = m.read16(ANIM_QUEUE);
        if ((short) count >= ANIM_ENTRIES) {
            return ANIM_QUEUE + 2;
        }
        int entry = ANIM_QUEUE + 2 + ANIM_ENTRIES * ANIM_ENTRY;
        do {
            entry -= ANIM_ENTRY;
        } while ((short) m.read16(entry) > 0);
        m.write16(ANIM_QUEUE, count + 1);
        m.write16(entry, 1);
        m.write32(entry + 2, frames);
        m.write16(entry + 6, 0);
        m.write16(entry + 8, size);
        m.write32(entry + 0xa, source);
        m.write32(entry + 0xe, dest);
        m.write16(entry + 0x12, step);
        m.write16(entry + 0x14, blitSize(size));
        return entry + ANIM_ENTRY;
    }

    /** The blitter size word of an animation of {@code size} bytes: (size / 2) lines << 6, 1 word wide. */
    private static int blitSize(int size) {
        return ((((size & 0xffff) >>> 1) << 6) + 1) & 0xffff;
    }

    /** The registers 0xC67A leaves: d7 = old count, a6 = end of the entry, d0 = blit size if started. */
    private static void animRegs(M68k c, int oldCount, int end, int size) {
        c.d[7] = sw(c.d[7], oldCount);
        c.a[6] = end;
        if ((short) oldCount < ANIM_ENTRIES) {
            c.d[0] = sw(c.d[0], blitSize(size));
        }
    }

    /**
     * Start of the block animation of the callback {@code routine} (frames $10B1A, source =
     * -routine, size 0, step 0), destination {@code dest}. Returns the end of the entry.
     */
    private static int startCallback(GameMemory m, int routine, int dest) {
        return startAnim(m, 0x10b1a, 0, -routine, dest, 0);
    }

    /** The registers left by {@link #startCallback}: a0 = $10B1A, a1 = -routine, d1 = 0, d0 / d7 / a6. */
    private static void callbackRegs(M68k c, int routine, int oldCount, int end) {
        c.a[0] = 0x10b1a;
        c.a[1] = -routine;
        c.d[0] = 0;
        c.d[1] = 0;
        animRegs(c, oldCount, end, 0);
    }

    // ------------------------------------------------------------------ copy protection

    /** The xor of the 5 longs of code at {@code addr}. */
    private static int codeChecksum(GameMemory m, int addr) {
        int x = 0;
        for (int k = 0; k < 5; k++) {
            x ^= m.read32(addr + 4 * k);
        }
        return x;
    }

    /**
     * Copy protection of the set code: the 5 longs at addr must xor to {@code expected}, else
     * the return address (at {@code returnSlot}) is shifted by -1 (the game crashes). The
     * movem.l source is PC-relative: the disassembly shows it 2 bytes too low.
     */
    private static void checkCode(GameMemory m, int addr, int expected, int returnSlot) {
        if (codeChecksum(m, addr) != expected) {
            m.write8(returnSlot + 3, m.read8(returnSlot + 3) + 0xff);
        }
    }

    /** The registers the check leaves: d1-d4 = the longs, d0 = their xor with $FF / $00 in the low byte. */
    private static void checkRegs(M68k c, int addr, int expected) {
        GameMemory m = c.mem;
        for (int k = 1; k < 5; k++) {
            c.d[k] = m.read32(addr + 4 * k);
        }
        int x = codeChecksum(m, addr);
        c.d[0] = sb(x, x != expected ? 0xff : 0);
    }

    /** Stages 2 and 3 natives ($15F40 / $15836): the script a4 - 1 unless the checksum matches. */
    private static int scriptAfterCheck(GameMemory m, int script) {
        boolean ok = m.read32(m.read32(0x1113a) + 0x4098) == 0x38891291;
        return ok ? script : script - 1;
    }

    /** Adapter of {@link #scriptAfterCheck}: a0 = the pointer $1113A, d0.w = 0 / -1 (sne + ext.w). */
    private static void scriptCheckPort(M68k c) {
        int script = c.a[4];
        c.a[4] = scriptAfterCheck(c.mem, script);
        c.a[0] = c.mem.read32(0x1113a);
        c.d[0] = sw(c.d[0], c.a[4] == script ? 0 : 0xffff);
    }

    // ------------------------------------------------------------------ stage 1

    /**
     * One step of the game's 4-word generator at $10894 (movem.w / eor / ror / add). Returns
     * the old words, sign-extended (the upper words movem.w leaves in d2-d5).
     */
    private static int[] rng(GameMemory m, int a1) {
        int[] old = {(short) m.read16(a1), (short) m.read16(a1 + 2), (short) m.read16(a1 + 4), (short) m.read16(a1 + 6)};
        int d2 = m.read16(a1), d3 = m.read16(a1 + 2), d4 = m.read16(a1 + 4), d5 = m.read16(a1 + 6);
        d3 ^= d2;
        d4 ^= d3;
        d5 ^= d4;
        d5 = ((d5 >>> 1) | (d5 << 15)) & 0xffff;
        d2 ^= d5;
        d4 = (d4 + d2) & 0xffff;
        m.write16(a1, d2);
        m.write16(a1 + 2, d3);
        m.write16(a1 + 4, d4);
        m.write16(a1 + 6, d5);
        return old;
    }

    /**
     * What {@link #stage1Lights} leaves for its adapter: the stride of the frame lists, the
     * scratch values of d2 / d3 / a3 (list building), the queue count before the last
     * animation and the end of its entry.
     */
    private record Lights(int stride, int d2, int d3, int a3, int oldCount, int end) {
    }

    /** $11CE0 adapter: a0 = end of the callback's queue entry. */
    static void stage1LightsPort(M68k c) {
        GameMemory m = c.mem;
        Lights r = stage1Lights(c, c.a[0]);
        int graphics = m.read32(0x1088c);
        c.d[0] = 0x80;
        animRegs(c, r.oldCount, r.end, 0x80);
        if (r.stride == 0) {
            c.d[0] = 4; // the delay of the last block: (15 >> 2) + 1
        }
        c.d[1] = 0;
        c.d[2] = r.d2;
        c.d[3] = r.d3;
        c.d[4] = r.stride;
        c.d[5] = 0x10;
        c.d[6] = 0xffff;
        c.a[0] = 0x13a4e + 16 * (short) r.stride;
        c.a[1] = graphics + 0x10000 + 15 * 0x180;
        c.a[2] = graphics + m.read16(0x12362 + 30);
        c.a[3] = r.a3;
        c.a[4] = 0x12362 + 32;
        c.a[5] = graphics + 0x10000;
    }

    /**
     * Stage 1, $11CE0: callback of a block animation ({@code entryEnd} = end of its queue
     * entry). Every other call it builds new frame lists at $13A4E (a random pattern, or 16
     * shifted ones) and starts 16 one-block animations (frames from slot 512+, destinations from
     * the table $12362). {@code c} is used for the effect call ($FB58) only.
     */
    static Lights stage1Lights(M68k c, int entryEnd) {
        GameMemory m = c.mem;
        m.write16(entryEnd - 0x10, 0);
        int flip = ~m.read8(0x11e3a) & 0xff;
        m.write8(0x11e3a, flip);
        int stride, d2, d3, a3;
        if ((flip & 0x80) == 0) {
            // one random pattern shared by the 16 blocks
            int[] prev = rng(m, RND);
            int rnd = RND;
            int row = 3 - (m.read8(rnd++) & 1); // rows left (d0)
            int perRow = (m.read8(rnd++) & 1) + 1; // repetitions of the 3 frames (d1)
            int total = 0; // the animation's length (d3)
            int duration = 4;
            int out = 0x13a4e;
            int lastRow = 0;
            d2 = prev[0] & 0xffff0000;
            while (true) {
                int count = perRow;
                if (row <= 0) {
                    perRow = m.read8(rnd++) & 3;
                    count = (count + perRow) & 0xffff;
                    lastRow = out;
                }
                int rowLength = 0;
                do { // frames 0, 1, 2 for duration each (dbra)
                    m.write8(out++, 0);
                    m.write8(out++, duration);
                    m.write8(out++, 1);
                    m.write8(out++, duration);
                    m.write8(out++, 2);
                    m.write8(out++, duration);
                    rowLength = (rowLength + 3 * duration) & 0xffff;
                    count = (count - 1) & 0xffff;
                } while (count != 0xffff);
                d2 |= 0xffff;
                total += rowLength;
                if (row != 0) {
                    total += rowLength;
                }
                duration--;
                perRow++;
                row--;
                if (row == -1) {
                    break;
                }
            }
            // the rows before the last one again, backwards (divu.w #6)
            int n = lastRow - 0x13a4e;
            int remainder = n % 6;
            int copies = (n / 6) & 0xffff;
            a3 = lastRow;
            for (int k = 0; k < copies; k++) {
                a3 -= 6;
                d2 = m.read32(a3 + 2);
                m.write16(out, m.read16(a3));
                out += 2;
                m.write32(out, d2);
                out += 4;
            }
            d3 = (total + 4) & 0xffff;
            m.write16(entryEnd - 0x16, d3);
            m.write16(out, 0);
            // effect $8C on Bubba ($10910)
            c.d[0] = (remainder << 16) | 0x8c;
            c.d[2] = d2;
            c.d[3] = d3;
            c.a[3] = a3;
            c.a[5] = 0x10910;
            Calls.call(c, 0xfb58);
            d2 = c.d[2];
            d3 = c.d[3];
            a3 = c.a[3];
            stride = 0;
        } else {
            // 16 lists, each a random series of frames
            int first = m.read8(RND) + 0x100;
            m.write16(entryEnd - 0x16, first);
            int out = 0x13a4e;
            d2 = 0;
            a3 = 0;
            for (int block = 0; block < 16; block++) {
                rng(m, RND);
                int rnd = RND;
                int left = 6; // dbra counter (d2)
                int budget = (short) (first - 8); // (d6)
                int start = out;
                m.write8(out++, 0);
                while (true) {
                    int duration = (m.read8(rnd++) & 0x7f) + 8;
                    budget = (short) (budget - duration - 0xc);
                    if (budget < 0) {
                        break;
                    }
                    m.write8(out++, duration);
                    m.write32(out, 0x01030203);
                    out += 4;
                    m.write16(out, 0x103);
                    out += 2;
                    m.write8(out++, 0);
                    left = (left - 1) & 0xffff;
                    if (left == 0xffff) {
                        break;
                    }
                }
                m.write8(out, 0);
                out = start + 0x40;
                d2 = left;
                a3 = start;
            }
            d3 = 0x7f;
            stride = 0x40;
        }
        // 0x11DEE: the 16 animations
        int graphics = m.read32(0x1088c);
        int frames = 0x13a4e;
        int oldCount = 0, end = 0;
        for (int i = 0; i < 16; i++) {
            int source = graphics + 0x10000 + i * 0x180;
            int dest = graphics + m.read16(0x12362 + 2 * i);
            oldCount = m.read16(ANIM_QUEUE);
            end = startAnim(m, frames, 0x80, source, dest, 0);
            if (stride == 0) {
                m.write16(end - 0x16, (i >>> 2) + 1);
            }
            frames += (short) stride;
        }
        return new Lights(stride, d2, d3, a3, oldCount, end);
    }

    /** Stage 1, $11CAA: level start; the lights callback ($11CE0) started, first delay $32. */
    static int stage1Start(GameMemory m, int dest) {
        if (m.read8(0x10a42) != 0) {
            stage1SecondPart(m);
        }
        m.write16(0x10ac4, 0x19);
        m.write8(0x11e3a, 0);
        int end = startCallback(m, 0x11ce0, dest);
        m.write16(end - 0x16, 0x32);
        return end;
    }

    /** Stage 1, $13636: second part of the map: 10 block graphics copied, 2 blocks solid. */
    static void stage1SecondPart(GameMemory m) {
        blockCopy(m, 0x11800, 0x1d80, 0x100a);
        setSolid(m, m.read16(0x10f18));
        setSolid(m, m.read16(0x10f1a));
    }

    /** The registers $13636 leaves. */
    private static void stage1SecondPartRegs(M68k c) {
        GameMemory m = c.mem;
        c.d[0] = 0xffff;
        c.d[1] = 2;
        c.d[2] = m.read16(0x10f1a);
        c.a[0] = 0x10f1c;
        c.a[1] = m.read32(0x10890);
    }

    /** Attribute bit 1 (solid) of the block at {@code offset} in the block table $10890. */
    private static void setSolid(GameMemory m, int offset) {
        int table = m.read32(0x10890);
        m.write16(table + offset, m.read16(table + offset) | 2);
    }

    // ------------------------------------------------------------------ helpers

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};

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

    static void levelPorts(String fileId, Map<Integer, Ports.Port> m) {
        switch (fileId) {
            case "5" -> {
                add(m, 0x12c18, SetCode::stage2CallbackPort);
                add(m, 0x12c12, c -> {
                    c.mem.write16(c.a[0] - 0x16, 1);
                    stage2CallbackPort(c);
                });
                add(m, 0x1302e, c -> {
                    GameMemory g = c.mem;
                    int o = c.a[5];
                    boolean still = g.read32(o + 0x28) == 0;
                    boolean bounced = g.read8(o + 0x64) != 0;
                    int speed = g.read32(o + 0x44);
                    stage2Bounce(g, o);
                    if (still) {
                        boolean left = (g.read8(o + 0x30) & 0x80) != 0;
                        c.a[0] = left ? 0x12fca : 0x12fac;
                        c.d[0] = left ? 0xfffa : 6;
                    }
                    if (bounced) {
                        c.d[0] = speed;
                        if (speed > 0x10000) {
                            c.d[0] = -speed;
                            c.d[1] = c.d[0] >> 2;
                            c.d[0] -= c.d[1];
                        }
                    }
                });
                add(m, 0x15f40, SetCode::scriptCheckPort); // protection: script a4 - 1 unless the checksum matches
                add(m, 0x144e6, c -> {
                    Calls.call(c, 0x15f06);
                    int speed = c.mem.read16(c.a[5] + 0x44);
                    int direction = stage2NewDirection(c.mem, c.a[5]);
                    c.d[0] = sw(c.d[0], (speed >>> 5) | (speed << 11)) ^ 0xff;
                    c.d[1] = sw(c.d[1], direction);
                });
                add(m, 0x14440, c -> { // vx = +$44, vy = -2
                    c.mem.write16(c.a[5] + 0x28, c.mem.read16(c.a[5] + 0x44));
                    c.mem.write16(c.a[5] + 0x2c, 0xfffe);
                });
            }
            case "3" -> {
                add(m, 0x12cf0, c -> {
                    stage3Start(c.mem, c.a[7]);
                    checkRegs(c, 0x15836, 0xb043c7e6);
                    c.a[0] = 0x12ea5;
                });
                add(m, 0x12d26, SetCode::s3Callback);
                add(m, 0x15836, SetCode::scriptCheckPort);
                add(m, 0x1430e, c -> {
                    GameMemory g = c.mem;
                    int o = c.a[5];
                    int list = g.read32(0x10aac);
                    int n = g.read16(list);
                    int found = stage3NearB7(g, o);
                    if (found < 0) {
                        c.d[0] = sw(c.d[0], 0xffff);
                        c.a[0] = list + 2 + 4 * n;
                        if (n > 0) {
                            c.a[1] = g.read32(list + 2 + 4 * (n - 1));
                        }
                        return;
                    }
                    int other = g.read32(list + 2 + 4 * found);
                    int dx = distanceX(g, other, o);
                    c.d[0] = 0xffff;
                    c.d[1] = sw(c.d[1], dx - 2);
                    c.a[0] = list + 2 + 4 * (found + 1);
                    c.a[1] = other;
                    if (dx - 2 <= 0) {
                        c.a[2] = 0x14348;
                    }
                });
                add(m, 0x144ae, c -> c.mem.write32(c.a[5] + 0x44, c.mem.read32(c.a[5] + 0x2c)));
                add(m, 0x1457e, c -> {
                    if (stage3Timer(c.mem, c.a[5])) {
                        randomRegs(c);
                        c.d[1] = sw(c.d[1], (c.d[1] & 0xf) + 0x10);
                    }
                });
                add(m, 0x137d0, c -> { // at the camera: x = $11142 + $90, y = $11146
                    c.d[0] = sw(c.d[0], c.mem.read16(0x11142) + 0x90);
                    c.mem.write16(c.a[5] + 2, c.d[0]);
                    c.mem.write16(c.a[5] + 6, c.mem.read16(0x11146));
                });
                add(m, 0x13616, c -> {
                    int up = stage3RandomJump(c.mem, c.a[5]);
                    randomRegs(c);
                    c.d[0] = sw(c.d[0], up);
                    c.d[1] = -(((c.d[1] >>> 16) << 2) + 0xc0000);
                });
                add(m, 0x13a7a, c -> {
                    c.a[0] = 0x12e9e;
                    c.mem.write8(c.a[0], ~c.mem.read8(c.a[0]));
                });
                add(m, 0x15816, c -> {
                    GameMemory g = c.mem;
                    stage3ClearHits(g);
                    for (int list : new int[]{g.read32(0x10aa8), g.read32(0x10aac)}) {
                        int n = g.read16(list);
                        if (n > 0) {
                            c.a[1] = g.read32(list + 2 + 4 * (n - 1));
                        }
                        c.a[0] = list + 2 + 4 * n;
                    }
                    c.d[0] = 0xffff;
                    c.d[1] = sw(c.d[1], 0xffff);
                });
                add(m, 0x156de, c -> {
                    stage3RandomSpeed(c.mem, c.a[5]);
                    randomRegs(c);
                    c.d[0] = sw(c.d[0], c.d[0] & 0xf);
                    c.d[1] = sw(c.d[1], (byte) ((c.d[1] & 0x1f) - 0x10));
                });
                add(m, 0x15454, c -> {
                    c.a[0] = 0x10af2;
                    c.mem.write32(c.a[0], c.a[5]);
                });
                add(m, 0x12ea8, c -> { // $BDA1 = 0, $BDA2 = 1
                    c.mem.write8(0xbda1, 0);
                    c.mem.write16(0xbda2, 1);
                    c.a[0] = 0xbda4;
                });
                add(m, 0x14218, c -> {
                    GameMemory g = c.mem;
                    c.d[0] = sw(c.d[0], g.read16(0x10912) - 0x22 - g.read16(c.a[5] + 2));
                    c.d[1] = sw(c.d[1], g.read16(0x10916) - 0x34 - g.read16(c.a[5] + 6));
                    c.a[4] = stage3Aim(g, c.a[5]);
                });
                add(m, 0x142aa, c -> stixOnPort(c, true));
            }
            case "4" -> {
                add(m, 0x12586, c -> {
                    c.mem.write16(c.a[0] - 0x16, 1);
                    s4Current(c);
                });
                add(m, 0x1323a, c -> {
                    c.mem.write32(c.a[0] + 2, 0);
                    playSoundAt(c, 0x51, 0, 0xffffffe0);
                });
                add(m, 0x1323e, c -> playSoundAt(c, 0x51, 0, 0xffffffe0)); // sound $51 at the particle a0
                add(m, 0x131c6, c -> stage4Surface(c, c.a[0]));
                add(m, 0x12614, c -> {
                    GameMemory g = c.mem;
                    int o = c.a[5];
                    if (g.read8(o + 0x6c) != 0) {
                        return;
                    }
                    int cell = cellOffset(g, o);
                    stage4UnderBlock(g, o);
                    c.a[0] = g.read32(0x10890);
                    int block = g.read16(g.read32(0x10888) + cell);
                    c.d[1] = sw(cell, block);
                    c.d[2] = 0x31 & g.read16(c.a[0] + c.d[1]);
                });
            }
            case "6" -> {
                add(m, 0x12622, c -> {
                    c.a[1] = 0x12d5e;
                    c.mem.write32(c.a[1], 0);
                });
                add(m, 0x129ee, SetCode::s5Callback);
                add(m, 0x12fcc, c -> {
                    c.a[0] = 0x1112a;
                    c.mem.write32(c.a[0], c.a[5]);
                    c.a[0] += 4;
                    c.mem.write8(c.a[0], 0xff);
                });
                add(m, 0x1316c, c -> stixOnPort(c, false));
                add(m, 0x1315e, c -> {
                    c.mem.write32(c.a[5] + 2, c.mem.read32(0x1098a));
                    c.mem.write32(c.a[5] + 6, c.mem.read32(0x1098e));
                });
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ stage 2

    /** $12C18 adapter: a0 = end of the callback's queue entry. */
    static void stage2CallbackPort(M68k c) {
        GameMemory m = c.mem;
        int d0 = c.d[0];
        int kept = stage2Callback(m, c.a[0], c.a[7] - 4);
        if (kept < 0) {
            c.a[0] = 0x10ad9;
            return;
        }
        // registers as the original leaves them for jsr $102C4 (objects reloaded)
        stage2MapHalfRegs(c);
        c.d[0] = sw(c.d[0], (d0 & 0xff00) | kept);
        c.a[0] = 0x11139;
        Calls.call(c, 0x102c4);
    }

    /**
     * Stage 2, $12C18: callback. When $10AD9 is set: the other half of the map ($10A42
     * inverted, $1258C), the byte $12C57 (cleared by $1258C) kept at $12C57; then the caller
     * reloads the objects ($102C4). Returns that byte, or -1 when nothing is to be done.
     * {@code returnSlot}: where the return address of the nested call lies (the copy
     * protection changes it).
     */
    static int stage2Callback(GameMemory m, int entryEnd, int returnSlot) {
        m.write16(entryEnd - 0x10, 0);
        if (m.read8(0x10ad9) == 0) {
            return -1;
        }
        // 0x12C24: the other half of the map ($10A42 inverted), objects reloaded
        m.write8(0x10ad9, 0);
        m.write8(0x10ad8, 0);
        m.write16(0x10a42, ~m.read16(0x10a42));
        int kept = m.read8(0x12c57);
        stage2MapHalf(m, returnSlot);
        m.write8(0x11139 + 0x1b1e, kept);
        m.write8(0x11139, 0);
        return kept;
    }

    /**
     * Stage 2, $1258C: the map half chosen by $10A42 ($10888 = $10B0C or $10B10), the sound
     * filter (when the driver's flag +$6AE is set), then the copy protection check.
     */
    static void stage2MapHalf(GameMemory m, int returnSlot) {
        int a = 0x12c55;
        for (int i = 0; i < 7; i++) {
            m.write8(a++, 0);
        }
        m.write8(a++, m.read8(0x12c51));
        for (int i = 0; i < 9; i++) {
            m.write8(a++, 0);
        }
        m.write8(0x108e2, 0);
        boolean second = (short) m.read16(0x10a42) >= 0;
        int filter = second ? 2 : 0;
        int period = second ? 0x100 : 0x80;
        if ((m.read8(m.read32(0x108ea) + 0x6ae) & 0x80) != 0) {
            m.write16(0x108e2 + 2, period);
            m.write8(0xbfe001, m.read8(0xbfe001) & 0xfd); // CIA: audio filter
            m.write8(0xbfe001, m.read8(0xbfe001) | filter);
        }
        m.write32(0x10888, m.read32(second ? 0x10b10 : 0x10b0c));
        checkCode(m, 0x15f40, 0xb043cf1c, returnSlot);
    }

    /** The registers $1258C leaves. */
    private static void stage2MapHalfRegs(M68k c) {
        GameMemory m = c.mem;
        checkRegs(c, 0x15f40, 0xb043cf1c);
        c.a[0] = (short) m.read16(0x10a42) >= 0 ? 0x10b10 : 0x10b0c;
        c.a[1] = 0x10888;
        c.a[2] = m.read32(0x108ea);
    }

    /** Stage 2, $12612: level start; callback $12C12 started (destination the map + $2148). */
    static int stage2Start(GameMemory m) {
        if (m.read8(0x108e8) == 0) {
            m.write32(0x12c4a, 0xffffffff);
            for (int i = 0; i < 6; i++) {
                m.write8(0x12c4e + i, 0);
            }
        }
        m.write32(0x10906, m.read32(0x10906) - 0x1e00000);
        m.write32(0x10906 - 0x28, m.read32(0x10906 - 0x28) - 0x1e00000);
        int map = m.read32(0x10888);
        m.write32(0x10b0c, map);
        m.write32(0x10b10, map + 0x2148);
        return startCallback(m, 0x12c12, map + 0x2148);
    }

    /** $1302E: object native: bouncing, speed kept in +$44. */
    static void stage2Bounce(GameMemory m, int obj) {
        if (m.read32(obj + 0x28) == 0) {
            int v = ~m.read8(obj + 0x30) & 0xff;
            m.write8(obj + 0x30, v);
            boolean left = (v & 0x80) != 0;
            m.write32(obj + 0xc, left ? 0x12fca : 0x12fac);
            m.write16(obj + 0x34, 0);
            m.write16(obj + 0x28, left ? -6 : 6);
            m.write32(obj + 0x2c, 0xfffc0000);
        }
        if (m.read8(obj + 0x64) != 0) {
            int speed = m.read32(obj + 0x44);
            if (speed > 0x10000) {
                int up = -speed;
                m.write32(obj + 0x2c, up - (up >> 2));
            }
        }
        m.write32(obj + 0x44, m.read32(obj + 0x2c));
    }

    /**
     * Stage 2, $144E6 (after $15F06): a new direction from +$44 (bits 1-3, 12 and 14 folded to 4
     * and 6); +$46 = it, +$44 = its speed word from the table $14514. The original loops while
     * the direction is the last one (+$46), on unchanged memory: computed once here.
     */
    static int stage2NewDirection(GameMemory m, int obj) {
        int direction = m.read16(obj + 0x44) & 0xe;
        if (direction >= 0xc) {
            direction -= 8;
        }
        m.write16(obj + 0x46, direction);
        m.write16(obj + 0x44, m.read16(0x14514 + direction));
        return direction;
    }

    // ------------------------------------------------------------------ stage 3

    /**
     * $12CF0: clears the level's work bytes, then a copy-protection check: the 5 longs of code at
     * $15836 must xor to $B043C7E6, else the return address is shifted (the game crashes).
     */
    static void stage3Start(GameMemory m, int returnSlot) {
        m.write32(0x12e90, 0);
        m.write8(0x12e94, 0);
        for (int i = 0; i < 6; i++) {
            m.write8(0x12e9e + i, 0);
        }
        checkCode(m, 0x15836, 0xb043c7e6, returnSlot);
    }

    /** Stage 3, $11376: level start; callback $12D26 started. */
    static int stage3LevelStart(GameMemory m, int dest) {
        m.write16(0x10ac4, 0x19);
        m.write16(0x12d26 - 0x242c, 0x10);
        return startCallback(m, 0x12d26, dest);
    }

    /**
     * $12D26: callback (timer 1): the graphics of the 3 lava blocks follow the object $10AEA's
     * y; while $12E94 is set, the screen shakes ($1090A..$1090F from the tables $12E48) and the
     * sound channel found in the driver ($108EA + $7BA, end mark $FFFE) has its volume ramped.
     */
    static void s3Callback(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        m.write16(a[0] - 0x16, 1);
        m.write16(a[0] - 0x10, 0);
        d[0] = m.read32(0x10aea);
        if (d[0] != 0) {
            a[1] = d[0];
            d[0] = sw(d[0], m.read16(a[1] + 6) & 7);
            a[2] = m.read32(0x1088c) + 0xdd80;
            d[0] = sw(d[0], d[0] << 7);
            a[2] += (short) d[0];
            a[3] = 0x10dd0;
            a[1] = m.read32(0x10890);
            d[0] = sw(d[0], m.read16(0x10a64) & 0xfffc);
            a[1] = a[1] + 2 + (short) d[0];
            d[0] = m.read16(a[3]);
            a[3] += 2;
            d[1] = m.read16(a[3]);
            a[3] += 2;
            m.write32(a[1] + d[1], a[2]);
            a[2] += 0x400;
            m.write32(a[1] + d[0], a[2]);
            d[0] = sw(d[0], m.read16(a[3]));
            a[3] += 2;
            a[2] += 0x400;
            m.write32(a[1] + d[0], a[2]);
        }
        d[0] = sb(d[0], m.read8(0x12e94));
        if ((d[0] & 0xff) != 0) {
            d[0] = sw(d[0], (byte) d[0]);
            d[0] = sw(d[0], d[0] - 1);
            d[0] = sw(d[0], d[0] * 2);
            a[2] = 0x12e48;
            d[1] = sw(d[1], m.read16(a[2] + 2 + (short) d[0]));
            d[2] = sw(d[2], m.read16(a[2] + (short) d[0]));
            d[0] = sw(d[0], d[0] << 2);
            a[3] = a[2] + 0x28 + (short) d[0];
            d[1] = sw(d[1], d[1] - d[2]);
            a[2] += (short) d[2];
            a[0] = 0x1090a;
            a[1] = 0x12e90;
            d[0] = sw(d[0], m.read16(a[1]));
            m.write8(a[0]++, 0);
            m.write8(a[0]++, m.read8(a[2] + (short) d[0]));
            d[0] = sw(d[0], d[0] + 1);
            if ((short) d[0] >= (short) d[1]) {
                d[0] = 0;
            }
            m.write16(a[1], d[0]);
            a[1] += 2;
            d[0] = 1;
            int v = ~m.read16(a[1]) & 0xffff;
            m.write16(a[1], v);
            if ((v & 0x8000) == 0) {
                d[0] = 0;
            }
            m.write16(a[0], d[0]);
            a[0] += 2;
            d[0] = sw(d[0], -d[0]);
            m.write16(a[0], d[0]);
            m.write8(a[0] - 0x4c, 0xff);
        }
        a[2] = 0x12ea6;
        if (m.read16(a[2]) == 0) {
            return;
        }
        a[0] = m.read32(0x108ea) + 0x7ba;
        a[1] = 0xdff096;
        if (!findChannel(c, m)) {
            return;
        }
        a[0] += 0xa;
        d[0] = sb(d[0], m.read8(0x12e94));
        if ((d[0] & 0xff) == 0) {
            int t = (short) (m.read16(a[0]) - 1);
            m.write16(a[0], t);
            if (t < 0) {
                return;
            }
            m.write16(a[1] + 2, t);
            if (t > 0) {
                return;
            }
            m.write16(a[0] - 0xa, 0);
            m.write16(a[2], 0);
            return;
        }
        d[0] = sw(d[0], m.read16(a[3]));
        a[3] += 2;
        d[1] = sw(d[1], m.read16(a[3]));
        a[3] += 2;
        m.write16(a[2], m.read16(a[2]) + d[1]);
        if ((short) d[1] < 0) {
            if ((short) d[0] > (short) m.read16(a[2])) {
                m.write16(a[2], d[0]);
            }
        } else if ((short) d[0] < (short) m.read16(a[2])) {
            m.write16(a[2], d[0]);
        }
        m.write16(a[1], m.read16(a[2]));
        a[1] += 2;
        d[0] = sw(d[0], m.read16(a[3]));
        a[3] += 2;
        d[1] = sw(d[1], m.read16(a[3]));
        a[3] += 2;
        boolean up = (short) d[1] >= 0;
        d[1] = sw(d[1], d[1] + m.read16(a[0]));
        if (up ? (short) d[1] > (short) d[0] : (short) d[1] < (short) d[0]) {
            d[1] = sw(d[1], d[0]);
        }
        m.write16(a[0], d[1]);
        m.write16(a[1], d[1]);
    }

    /** The driver's channel records ($E bytes, 4 of them) up to the end mark $FFFE (dbeq). */
    private static boolean findChannel(M68k c, GameMemory m) {
        c.d[0] = 3;
        while (true) {
            c.a[0] += 0xe;
            c.a[1] += 0x10;
            if (m.read16(c.a[0]) == 0xfffe) {
                return true;
            }
            c.d[0] = sw(c.d[0], c.d[0] - 1);
            if ((c.d[0] & 0xffff) == 0xffff) {
                return false;
            }
        }
    }

    /** |x of a - x of b| as a word (neg.w keeps -$8000). */
    private static int distanceX(GameMemory m, int a, int b) {
        int dx = (short) (m.read16(a + 2) - m.read16(b + 2));
        return dx < 0 ? (short) -dx : dx;
    }

    /**
     * $1430E: +$44 set when an object of type $B7 (list $10AAC) is within 2 pixels in x; that
     * object's script +$C becomes $14348. Only the first $B7 object is looked at (the original
     * clears its loop counter). Returns its index in the list, -1 if none.
     */
    static int stage3NearB7(GameMemory m, int obj) {
        m.write8(obj + 0x44, 0);
        int list = m.read32(0x10aac);
        int n = m.read16(list);
        for (int i = 0; i < n; i++) {
            int other = m.read32(list + 2 + 4 * i);
            if (m.read16(other + 0x5c) != 0xb7) {
                continue;
            }
            if (distanceX(m, other, obj) - 2 <= 0) {
                m.write8(obj + 0x44, 0xff);
                m.write32(other + 0xc, 0x14348);
            }
            return i;
        }
        return -1;
    }

    /** The registers of the inlined random step: a0 = $10894, d0 = the long at $10898, d1 = the one at $10894. */
    private static void randomRegs(M68k c) {
        c.a[0] = RND;
        c.d[0] = c.mem.read32(RND + 4);
        c.d[1] = c.mem.read32(RND);
    }

    /**
     * $1457E: timer +$45 (random $10-$1F when it runs out); while +$46 is not set, +$44 counts
     * down and at 0 +$47 = +$30 and +$46 is set; otherwise +$46 cleared. Returns true when a
     * random number was drawn.
     */
    static boolean stage3Timer(GameMemory m, int obj) {
        if ((byte) m.read8(obj + 0x46) <= 0) {
            int t = (byte) m.read8(obj + 0x45) - 1;
            m.write8(obj + 0x45, t);
            if (t > 0) {
                m.write8(obj + 0x46, 0);
                return false;
            }
        }
        random(m);
        m.write8(obj + 0x45, (m.read32(RND) & 0xf) + 0x10);
        if ((byte) m.read8(obj + 0x46) > 0) {
            m.write8(obj + 0x46, 0);
            return true;
        }
        int n = (byte) (m.read8(obj + 0x44) - 1);
        m.write8(obj + 0x44, n);
        if (n < 0) {
            m.write8(obj + 0x46, 0);
            return true;
        }
        m.write8(obj + 0x47, m.read8(obj + 0x30));
        m.write8(obj + 0x46, 0xff);
        return true;
    }

    /**
     * $13616: random jump: vx = ±(random & +$44), vy = -($90 + random & $1F), +$98 / +$94 =
     * ±(the random's upper word * 4 + $C0000). Returns vy.
     */
    static int stage3RandomJump(GameMemory m, int obj) {
        int r0 = random(m);
        int r1 = m.read32(RND);
        int vx = r1 & m.read16(obj + 0x44);
        if ((short) r0 < 0) {
            vx = -vx;
        }
        m.write16(obj + 0x28, vx);
        int vy = -((r0 & 0x1f) + 0x90);
        m.write16(obj + 0x2c, vy);
        int reach = ((r1 >>> 16) << 2) + 0xc0000; // clr.w, swap, lsl.l #2, addi.l
        m.write32(obj + 0x98, reach);
        m.write32(obj + 0x94, -reach);
        return vy;
    }

    /** $15816: +$63 cleared on every object of the lists $10AA8 and $10AAC. */
    static void stage3ClearHits(GameMemory m) {
        for (int head : new int[]{0x10aa8, 0x10aac}) {
            int list = m.read32(head);
            int n = m.read16(list);
            for (int i = 0; i < n; i++) {
                m.write8(m.read32(list + 2 + 4 * i) + 0x63, 0);
            }
        }
    }

    /** $156DE: random speed: vx = (random & $1F) - $10, vy = random & $F. */
    static void stage3RandomSpeed(GameMemory m, int obj) {
        int r0 = random(m);
        int r1 = m.read32(RND);
        m.write16(obj + 0x28, (byte) ((r1 & 0x1f) - 0x10));
        m.write16(obj + 0x2c, r0 & 0xf);
    }

    /** $14218: the table of the quarter where Bubba is, seen from the object. */
    static int stage3Aim(GameMemory m, int obj) {
        boolean left = (short) (m.read16(0x10912) - 0x22 - m.read16(obj + 2)) < 0;
        boolean up = (short) (m.read16(0x10916) - 0x34 - m.read16(obj + 6)) < 0;
        if (left) {
            return up ? 0x141e8 : 0x141f4;
        }
        return up ? 0x14200 : 0x1420c;
    }

    /**
     * Stage 3 $142AA / stage 5 $1316C: Stix ($10988) put on the object (its position, and in
     * stage 3 its speed; stage 5: speed 0), the object's image cleared.
     */
    static void stixOn(GameMemory m, int obj, boolean keepSpeed) {
        int st = 0x10988;
        m.write16(st + 0xa, (short) m.read16(obj + 0xa) >> 1);
        m.write32(st + 2, m.read32(obj + 2));
        m.write32(st + 6, m.read32(obj + 6));
        m.write32(st + 0x28, keepSpeed ? m.read32(obj + 0x28) : 0);
        m.write32(st + 0x2c, keepSpeed ? m.read32(obj + 0x2c) : 0);
        m.write16(st + 0x9c, 4);
        m.write8(st + 0x83, m.read8(st + 0x83) & ~2);
        m.write8(st + 0x9c, 0);
        m.write32(st + 0x44, 0);
        m.write16(obj + 0xa, 0xffff);
    }

    /** Adapter of {@link #stixOn}: a0 = $10988, d0.w = the image / 2. */
    private static void stixOnPort(M68k c, boolean keepSpeed) {
        int image = (short) c.mem.read16(c.a[5] + 0xa) >> 1;
        stixOn(c.mem, c.a[5], keepSpeed);
        c.a[0] = 0x10988;
        c.d[0] = sw(c.d[0], image);
    }

    // ------------------------------------------------------------------ stage 4

    /** Stage 4, $12566: level start; callback $12586 started. */
    static int stage4Start(GameMemory m, int dest) {
        m.write8(0x12586 + 0x71, 0);
        m.write16(0x12586 - 0x1c8c, 0x10);
        return startCallback(m, 0x12586, dest);
    }

    /**
     * $131C6: a particle near the water line $10A5E. Above it (+$3C more than 8 lines over):
     * once (+$42), sound $51. Within 4 lines: a splash (frames $1328A, +$40 = -4, speeds
     * cleared, sound $43); otherwise +$40 = 0. Then script $146E2. The sounds are calls of the
     * driver ({@code c}); d0 / a1 are left as the original leaves them.
     */
    static void stage4Surface(M68k c, int particle) {
        GameMemory m = c.mem;
        int depth = (short) (m.read16(0x10a5e) - m.read16(particle + 0x3c) + 8);
        if (depth < 0) {
            if (m.read8(particle + 0x42) != 0) {
                c.d[0] = sw(c.d[0], depth);
                return;
            }
            m.write8(particle + 0x42, 0xff);
            playSoundAt(c, 0x51, 0x64, 0); // bra.w $14F7E
            return;
        }
        int below = (short) (depth - 4);
        if (below > 0) {
            m.write16(particle + 0x40, 0);
            c.d[0] = sw(c.d[0], below);
        } else {
            m.write16(particle + 0xc, m.read16(0x1328a));
            m.write32(particle + 6, 0x1328c);
            m.write16(particle + 0xa, 1);
            m.write16(particle + 0x40, 0xfffc);
            for (int f = 0x18; f <= 0x24; f += 4) {
                m.write32(particle + f, 0);
            }
            c.a[1] = 0x1328c;
            playSoundAt(c, 0x43, 0, 0); // bsr.w $14F7E
        }
        c.a[1] = 0x146e2;
        m.write32(particle + 0x14, 0x146e2);
        m.write32(particle + 2, 0);
    }

    /** The offset in the map $10888 of the cell under the object (as the original computes it: mulu, then a word add). */
    private static int cellOffset(GameMemory m, int obj) {
        int row = ((short) m.read16(obj + 6) >> 4) & 0xffff;
        int product = row * m.read16(0x10a48); // mulu.w
        int column = (((short) m.read16(obj + 2) >> 4) * 2) & 0xffff;
        return sw(product, product + column);
    }

    /**
     * $12614: unless already set, +$6C of the object = $FF when the map cell under its
     * position has one of the attribute bits $31 (tables $10888 / $10890, as the game reads them).
     */
    static void stage4UnderBlock(GameMemory m, int obj) {
        if (m.read8(obj + 0x6c) != 0) {
            return;
        }
        int cell = cellOffset(m, obj);
        int block = m.read16(m.read32(0x10888) + cell);
        int attributes = 0x31 & m.read16(m.read32(0x10890) + sw(cell, block));
        m.write8(obj + 0x6c, attributes != 0 ? 0xff : 0);
    }

    /**
     * $14F7E / $14F80: sound (d0; d1, d2 as the game's sound call takes them) at the particle
     * a0's position (+$38 / +$3C), through a fake object built on the stack (a5). A call of
     * the sound driver ($108EA + 2): register level.
     */
    private static void playSoundAt(M68k c, int sound, int arg1, int arg2) {
        GameMemory m = c.mem;
        int[] a = c.a;
        c.d[0] = sound;
        c.d[1] = arg1;
        c.d[2] = arg2;
        a[7] -= 8;
        m.write32(a[7], a[0]);
        m.write32(a[7] + 4, a[5]);
        a[7] -= 8;
        a[5] = a[7];
        m.write16(a[5] + 2, m.read16(a[0] + 0x38));
        m.write16(a[5] + 6, m.read16(a[0] + 0x3c));
        a[0] = m.read32(0x108ea);
        Calls.call(c, a[0] + 2);
        a[7] += 8;
        a[0] = m.read32(a[7]);
        a[5] = m.read32(a[7] + 4);
        a[7] += 8;
    }

    /** $1258C: the current's sound (sound $44 / $47 by the direction of $10A5C, every 3 calls). */
    static void s4Current(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        m.write16(a[0] - 0x10, 0);
        a[2] = 0x125f7;
        if ((byte) m.read8(a[2]) > 0) {
            m.write8(a[2], m.read8(a[2]) - 1);
        }
        a[0] = m.read32(0x108ea) + 0x7ba;
        a[1] = 0xdff098;
        d[0] = 3;
        int last;
        while (true) {
            a[0] += 0xe;
            a[1] += 0x10;
            last = (short) m.read16(a[0]);
            if (last <= -2) {
                break;
            }
            d[0] = sw(d[0], d[0] - 1);
            if ((d[0] & 0xffff) == 0xffff) {
                break;
            }
        }
        if (last <= -2) {
            d[1] = sb(d[1], last == -2 ? 0xff : 0);
            d[0] = sb(d[0], m.read8(0x10a5c));
            boolean same = false;
            if ((d[0] & 0xff) != 0) {
                d[0] = sb(d[0], (d[0] & 0x80) != 0 ? 0xff : 0);
                same = (d[0] & 0xff) == (d[1] & 0xff);
            }
            if (same) {
                return;
            }
            d[1] = 0;
            m.write16(a[0] + 0xa, 0);
            m.write16(a[0], 0);
            m.write16(a[1], 0);
        }
        d[0] = 0x44;
        d[1] = sb(d[1], m.read8(0x10a5c));
        if ((d[1] & 0xff) == 0) {
            return;
        }
        if ((d[1] & 0x80) == 0) {
            d[0] = 0x47;
        }
        if ((byte) m.read8(a[2]) > 0) {
            return;
        }
        a[5] = 0x10910;
        d[1] = 0;
        m.write8(a[2], 3);
        a[0] = m.read32(0x108ea);
        Calls.call(c, a[0]);
    }

    /**

    // ------------------------------------------------------------------ stage 5

    /** $129EE: callback; the special sequences ($12D52 / $12D57 set): register level. */
    static void s5Callback(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        m.write16(a[0] - 0x16, 1);
        m.write16(a[0] - 0x10, 0);
        d[0] = sb(d[0], m.read8(0x12d52));
        if ((d[0] & 0xff) != 0) {
            s5Sequence(c);
            return;
        }
        d[0] = sb(d[0], m.read8(0x12d57));
        if ((d[0] & 0xff) == 0) {
            return;
        }
        a[0] = 0x12d57;
        m.write8(a[0], 0);
        stage5Blocks(m); // jsr $129A2
        stage5BlocksRegs(c);
    }

    /** Stage 5, $12386: level start; callback $129EE started. */
    static int stage5Start(GameMemory m, int dest) {
        if (m.read8(0x10a43) != 0) {
            stage5SecondPart(m);
        }
        stage5Water(m);
        return startCallback(m, 0x129ee, dest);
    }

    /** Stage 5, $16D2E: 14 block graphics copied, 2 blocks solid. */
    static void stage5SecondPart(GameMemory m) {
        blockCopy(m, 0x13380, 0x3300, 0x100e);
        setSolid(m, m.read16(0x10f2a));
        setSolid(m, m.read16(0x10f2a + 0xe));
    }

    /** The registers $16D2E leaves. */
    private static void stage5SecondPartRegs(M68k c) {
        GameMemory m = c.mem;
        c.d[0] = 0;
        c.d[1] = 2;
        c.d[2] = m.read16(0x10f2a + 0xe);
        c.a[0] = 0x10f2a;
        c.a[1] = m.read32(0x10890);
    }

    /** Stage 5, $137F8: the water level ($10A62) saved and cleared. */
    static void stage5Water(GameMemory m) {
        int level = 0x10a62;
        m.write16(level + 0x22f6, m.read16(level));
        m.write16(level, 0);
        m.write32(level + 0x22f8, m.read32(0x1089c));
        m.write32(level - 0x1c6, 0);
    }

    /** Stage 5, $129A2: graphics pointers of 16 + 4 * 8 blocks from the list $1290C. */
    static void stage5Blocks(GameMemory m) {
        int table = m.read32(0x10890);
        int graphics = m.read32(0x1088c);
        int list = 0x1290c;
        int dst = table + 2 + m.read16(0x10e4c);
        for (int i = 0; i < 16; i++) {
            m.write32(dst, graphics + (m.read16(list) << 7));
            list += 2;
            dst += 4;
        }
        for (int k = 0; k < 4; k++) {
            dst = table + 2 + m.read16(0x10e4e + 2 * k);
            for (int i = 0; i < 8; i++) {
                int gfx = graphics + (m.read16(list) << 7);
                list += 2;
                m.write32(dst, gfx);
                m.write32(dst + 4, gfx);
                dst += 8;
            }
        }
    }

    /** The registers $129A2 leaves. */
    private static void stage5BlocksRegs(M68k c) {
        GameMemory m = c.mem;
        int table = m.read32(0x10890), graphics = m.read32(0x1088c);
        int lastGroup = m.read16(0x10e4e + 6);
        c.d[0] = lastGroup;
        c.d[1] = 0xffff;
        c.d[2] = 0xffff;
        c.d[3] = m.read16(0x1290c + 2 * (16 + 32) - 2) << 7;
        c.a[0] = 0x1290c + 2 * (16 + 32);
        c.a[1] = table;
        c.a[2] = 0x10e4e + 8;
        c.a[3] = graphics;
        c.a[4] = table + 2 + lastGroup + 8 * 8;
        c.a[5] = graphics + c.d[3];
    }

    /** Stage 5, $123AA: respawn: the work bytes, the block pointers, the palette, the check. */
    static void stage5Respawn(GameMemory m, int returnSlot) {
        m.write32(0x108fa, m.read32(0x1114a));
        m.write32(0x108fa + 8, m.read32(0x1114e));
        int base = 0x10a66;
        m.write8(base, 0);
        m.write8(base + 0x22ec, 0);
        m.write8(base + 0x22ef, 0);
        m.write8(base + 0x22ee, 0);
        m.write8(base + 0x22ed, 0);
        m.write8(base + 0x22f1, 0);
        m.write32(base + 0x22f8, 0);
        stage5Blocks(m);
        int colours = m.read32(0x1113e);
        m.write16(colours + 8, 0x704);
        m.write16(colours + 0xa, 0x806);
        m.write16(colours + 0x10, 0x900);
        m.write16(colours + 0x16, 0xa60);
        checkCode(m, 0x16df2, 0xb043dda2, returnSlot);
        // 0x1380E
        m.write16(0x10a60, 0x40);
        m.write16(0x10a62, m.read16(0x12d58));
        m.write32(0x10a62 - 0x1c6, m.read32(0x12d5a));
    }

    // ------------------------------------------------------------------ level start / respawn routines

    static void startRoutines(String fileId, Map<Integer, Ports.Port> m) {
        switch (fileId) {
            case "1" -> {
                add(m, 0x11caa, c -> {
                    GameMemory g = c.mem;
                    boolean second = g.read8(0x10a42) != 0;
                    int oldCount = g.read16(ANIM_QUEUE);
                    int end = stage1Start(g, c.a[2]);
                    if (second) {
                        stage1SecondPartRegs(c);
                    }
                    callbackRegs(c, 0x11ce0, oldCount, end);
                });
                add(m, 0x12346, c -> {
                    checkCode(c.mem, 0x13e96, 0xb043ac46, c.a[7]);
                    checkRegs(c, 0x13e96, 0xb043ac46);
                });
                add(m, 0x13636, c -> {
                    stage1SecondPart(c.mem);
                    stage1SecondPartRegs(c);
                });
            }
            case "5" -> {
                add(m, 0x12612, c -> {
                    GameMemory g = c.mem;
                    int oldCount = g.read16(ANIM_QUEUE);
                    int end = stage2Start(g);
                    callbackRegs(c, 0x12c12, oldCount, end);
                    c.a[2] = g.read32(0x10888) + 0x2148;
                });
                add(m, 0x1258c, c -> { // the map half chosen by $10A42, sound filter, check
                    stage2MapHalf(c.mem, c.a[7]);
                    stage2MapHalfRegs(c);
                });
            }
            case "3" -> add(m, 0x11376, c -> {
                int oldCount = c.mem.read16(ANIM_QUEUE);
                int end = stage3LevelStart(c.mem, c.a[2]);
                callbackRegs(c, 0x12d26, oldCount, end);
            });
            case "4" -> {
                add(m, 0x12566, c -> {
                    int oldCount = c.mem.read16(ANIM_QUEUE);
                    int end = stage4Start(c.mem, c.a[2]);
                    callbackRegs(c, 0x12586, oldCount, end);
                });
                add(m, 0x12540, c -> {
                    c.mem.write32(0x10ad4, 0x03060700);
                    checkCode(c.mem, 0x14720, 0xb043b4fc, c.a[7]);
                    checkRegs(c, 0x14720, 0xb043b4fc);
                    c.a[0] = 0x10ad4;
                });
            }
            case "6" -> {
                add(m, 0x12386, c -> {
                    GameMemory g = c.mem;
                    boolean second = g.read8(0x10a43) != 0;
                    int oldCount = g.read16(ANIM_QUEUE);
                    int end = stage5Start(g, c.a[2]);
                    if (second) {
                        stage5SecondPartRegs(c);
                    }
                    callbackRegs(c, 0x129ee, oldCount, end);
                });
                add(m, 0x137f8, c -> {
                    stage5Water(c.mem);
                    c.a[0] = 0x10a62;
                });
                add(m, 0x16d2e, c -> {
                    stage5SecondPart(c.mem);
                    stage5SecondPartRegs(c);
                });
                add(m, 0x129a2, c -> {
                    stage5Blocks(c.mem);
                    stage5BlocksRegs(c);
                });
                add(m, 0x123aa, c -> {
                    stage5Respawn(c.mem, c.a[7]);
                    stage5BlocksRegs(c);
                    checkRegs(c, 0x16df2, 0xb043dda2);
                    c.a[0] = 0x10a62;
                });
            }
            default -> {
            }
        }
    }

    /**
     * Blitter copy A -> D of block graphics (BLTCON $09F00000, masks $FFFFFFFF, modulos 0):
     * source = graphics + {@code src}, destination {@code back} bytes before. The custom chip
     * writes have no effect in this memory: the copy is kept as slot redirections for the
     * renderer ({@link GameMemory#blockGfx}), like the block animations.
     */
    private static void blockCopy(GameMemory m, int src, int back, int bltsize) {
        int from = m.read32(0x1088c) + src;
        BlockAnims.blit(m, from, from - back, bltsize);
    }

    // ------------------------------------------------------------------ stage 5 sequences

    /**
     * Stage 5, $12A0E (from the callback $129EE, d0 = $12D52): scripted block animations ($12BA0 =
     * current script, $12BA4 = delay): the end sequence ($12D52 &gt; 0), three timed ones
     * ($12D55 / $12D53 / $12D54, negative = stop once done), else one chosen by the camera x
     * ($12B04 limits, $12B0E steps from $12BB0) repeated after a random wait.
     */
    static void s5Sequence(M68k c) {
        GameMemory g = c.mem;
        int[] d = c.d, a = c.a;
        if ((byte) d[0] > 0) {
            a[0] = 0x10a60;
            g.write32(a[0], 0);
            a[0] += 4;
            g.write16(a[0], 0);
            a[0] = 0x12bfe;
            g.write8(a[0] + 0x154, 0xff);
            g.write32(a[0] - 0xe8, 0);
            s5Start(c);
            s5Run(c);
            return;
        }
        d[0] = sb(d[0], g.read8(0x12d55));
        if ((d[0] & 0xff) != 0) {
            if ((d[0] & 0x80) != 0) {
                d[0] = g.read32(0x12ba0);
                if (d[0] != 0) {
                    s5Run(c);
                    return;
                }
                a[0] = 0x12d52;
                g.write8(a[0], 0);
                return;
            }
            if (s5Timer(c, 0x12cc4, 0x91, 0x1ae)) {
                return;
            }
        }
        d[0] = sb(d[0], g.read8(0x12d53));
        if ((d[0] & 0xff) != 0) {
            if ((d[0] & 0x80) != 0) {
                d[0] = g.read32(0x12ba0);
                if (d[0] != 0) {
                    s5Run(c);
                    return;
                }
                a[0] = 0x12d53;
                g.write8(a[0], 0);
            } else {
                d[0] = sb(d[0], g.read8(0x12d54));
                if ((d[0] & 0x80) != 0) {
                    if (s5Stop(c, 0x12d54)) {
                        return;
                    }
                } else if (s5Timer(c, 0x12c4e, 0x105, 0x138)) {
                    return;
                }
            }
        }
        // 0x12A7A
        d[0] = sb(d[0], g.read8(0x12d54));
        if ((d[0] & 0xff) != 0) {
            if ((d[0] & 0x80) != 0) {
                if (s5Stop(c, 0x12d54)) {
                    return;
                }
            } else if (s5Timer(c, 0x12c32, 0x122, 0x11c)) {
                return;
            }
        }
        // 0x12AA6
        d[0] = g.read32(0x12ba0);
        if (d[0] != 0) {
            s5Run(c);
            return;
        }
        a[0] = 0x12bb0;
        a[1] = 0x12b04;
        a[2] = 0x12b0e;
        d[0] = sw(d[0], g.read16(0x10912));
        while (true) {
            int lim = (short) g.read16(a[1]);
            a[1] += 2;
            if ((short) d[0] <= lim) {
                break;
            }
            a[0] += (short) g.read16(a[2]);
            a[2] += 2;
        }
        a[1] = 0x12b16;
        if (a[0] != g.read32(a[1])) {
            g.write32(a[1], a[0]);
            s5Start(c);
            s5Run(c);
            return;
        }
        int t = (short) (g.read16(a[1] + 4) - 1);
        g.write16(a[1] + 4, t);
        if (t > 0) {
            return;
        }
        a[0] -= 0xa;
        s5Start(c);
        s5Run(c);
    }

    /** Count down the byte at a0 + {@code off}; at 0 start the script a0 (true = done). */
    private static boolean s5Timer(M68k c, int base, int off, int clr) {
        GameMemory g = c.mem;
        c.a[0] = base;
        int v = (byte) (g.read8(base + off) - 1);
        g.write8(base + off, v);
        if (v > 0) {
            return false;
        }
        g.write8(base + off, 0xff);
        g.write32(base - clr, 0);
        s5Start(c);
        s5Run(c);
        return true;
    }

    /** A finished sequence: wait for the script, then clear its flag (true = done). */
    private static boolean s5Stop(M68k c, int flag) {
        GameMemory g = c.mem;
        c.d[0] = g.read32(0x12ba0);
        if (c.d[0] != 0) {
            s5Run(c);
            return true;
        }
        c.a[0] = flag;
        g.write8(flag, 0);
        return false;
    }

    /** $12B1C: start the script a0 (delay = its second byte), random wait $12B1A. */
    private static void s5Start(M68k c) {
        GameMemory g = c.mem;
        int[] d = c.d, a = c.a;
        a[1] = 0x12ba0;
        g.write32(a[1], a[0]);
        a[1] += 4;
        g.write8(a[1], g.read8(a[0] + 1));
        a[0] = 0x10894;
        d[0] = g.read32(a[0]);
        a[0] += 4;
        d[1] = g.read32(a[0]);
        d[1] = sw(d[1], d[1] ^ d[0]);
        int w = d[1] & 0xffff;
        d[1] = sw(d[1], (w >>> 1) | (w << 15));
        d[0] = sw(d[0], d[0] ^ d[1]);
        d[0] = (d[0] << 16) | (d[0] >>> 16);
        g.write32(a[0], d[0]);
        a[0] -= 4;
        g.write32(a[0], d[1]);
        d[1] = sw(d[1], d[1] & 0x3f);
        d[1] = sw(d[1], d[1] + 0x28);
        g.write16(a[1] - 0x8a, d[1]);
    }

    /** $12B48: one step of the script: (count, delay, then count+1 pairs graphics / block). */
    private static void s5Run(M68k c) {
        GameMemory g = c.mem;
        int[] d = c.d, a = c.a;
        a[1] = 0x12ba0;
        d[0] = g.read32(a[1]);
        a[1] += 4;
        if (d[0] == 0) {
            return;
        }
        a[0] = d[0];
        while (true) {
            d[0] = sb(d[0], g.read8(a[0]++));
            if ((d[0] & 0x80) != 0) {
                g.write16(a[1], 0);
                a[1] -= 4;
                g.write32(a[1], 0);
                return;
            }
            d[0] = sw(d[0], (byte) d[0]);
            a[0]++;
            a[2] = 0x10b20;
            a[3] = g.read32(0x1088c);
            a[4] = g.read32(0x10890);
            do {
                d[2] = g.read16(a[0]);
                a[0] += 2;
                d[2] += d[2];
                d[2] += a[3];
                d[3] = g.read16(a[0]);
                a[0] += 2;
                d[3] = sw(d[3], g.read16(a[2] + (short) d[3]));
                g.write32(a[4] + 2 + d[3], d[2]);
                d[0] = sw(d[0], d[0] - 1);
            } while ((d[0] & 0xffff) != 0xffff);
            int v = (byte) (g.read8(a[1]) - 1);
            g.write8(a[1], v);
            if (v > 0) {
                d[0] = 1;
                return;
            }
            if (v == 0) {
                g.write8(a[1], g.read8(a[0] + 1));
                a[1] -= 4;
                g.write32(a[1], a[0]);
                return;
            }
            g.write8(a[1], g.read8(a[0] + 1));
            g.write32(a[1] - 4, a[0]);
        }
    }
}
