package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

import static bubba.game.Regs.sb;
import static bubba.game.Regs.sw;
import static bubba.game.Regs.swap;

/**
 * The map before each stage (code 0x532 and its routines) as plain Java methods on the game
 * memory. At each original routine's address a thin adapter keeps the 68000 register contract
 * (every register d0-d7 / a0-a6 left as the original leaves it): the original 0x532 can still
 * run on the interpreter with these routines (reference of {@code dev.MapCompare}) and the
 * verification mode ({@code -Dbubba.verifyPorts=true}) compares them with the original code.
 * The register values a routine leaves that are not simple to recompute are collected by the
 * method itself in an {@link Exit} (null when called from Java).
 * <p>
 * Work area of the map in the code segment: $4D4 scroll (6 longs: position, speed, step, max
 * speed, target, slowing point), $4EC / $4EE scroll copies, $4F2 table of 16 pointers into the
 * unpacked data, $1B82 / $1B86 playfield bitmaps, $1B8A sprite list, $E66 copper pointers.
 * Chip addresses: the copper list at $6321C ($6327E, $63296, $632AE, $632EA...).
 */
final class MapPorts {

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
    private static final int CUSTOM = 0xdff000;
    /** Register indices in {@link Exit#r}. */
    private static final int D0 = 0, D1 = 1, D2 = 2, D3 = 3, D4 = 4, D5 = 5, D6 = 6, D7 = 7,
            A0 = 8, A1 = 9, A2 = 10, A3 = 11, A4 = 12, A5 = 13, A6 = 14;

    /** The animation records of $1A80 (8 of 12 bytes). */
    private static final int ANIMS = 0x1a80;
    /** The animated parts of the picture: count at $1B8E, records of 14 bytes from $1B90. */
    private static final int TILES = 0x1b8e;

    private MapPorts() {
    }

    /**
     * Registers d0-d7 (0-7) and a0-a6 (8-14) of a call through a hook address: the caller's on
     * entry, the values the original routine leaves on return.
     */
    static final class Exit {
        final int[] r = new int[15];

        Exit(M68k c) {
            System.arraycopy(c.d, 0, r, 0, 8);
            System.arraycopy(c.a, 0, r, 8, 7);
        }

        void store(M68k c) {
            System.arraycopy(r, 0, c.d, 0, 8);
            System.arraycopy(r, 8, c.a, 0, 7);
        }
    }

    static void register(Map<Integer, Ports.Port> ports) {
        add(ports, 0x9e2, c -> {
            scrollTo(c.mem, c.d[0]);
            scrollToRegisters(c);
        });
        add(ports, 0xa14, c -> withExit(c, e -> scrollStep(c.mem, e)));
        add(ports, 0xe76, c -> withExit(c, e -> objects(c.mem, e)));
        add(ports, 0x1218, c -> {
            int script = c.a[0];
            int rec = newAnim(c.mem, c.d[0], c.d[1], c.a[1], script);
            Exit e = new Exit(c);
            newAnimRegisters(e, script, rec);
            e.store(c);
        });
        add(ports, 0x123c, c -> withExit(c, e -> anims(c.mem, e)));
        add(ports, 0x1282, c -> withExit(c, e -> sprites(c.mem, e)));
        add(ports, 0x14f2, c -> withExit(c, e -> tiles(c.mem, e)));
        add(ports, 0xc8e, c -> withExit(c, e -> copperSplits(c.mem, e)));
        add(ports, 0x14b0, c -> {
            int slot = addTile(c.mem, c.d[0], c.d[1], c.a[0]);
            c.a[1] = slot != 0 ? slot : TILES;
            if (slot != 0) {
                c.d[0] = c.mem.read32(slot + 6);
                c.d[2] = c.mem.read32(c.mem.read8(slot + 3) != 0 ? 0x1b82 : 0x1b86);
                c.a[0]++;
            }
        });
        add(ports, 0x13b8, c -> withExit(c, e -> buildSprites(c.mem, e)));
        // common routines the map calls
        add(ports, 0x5d40, c -> {
            setScreens(c.mem, c.a[0]);
            c.a[0] += 0x1400;
        });
        add(ports, 0x7d40, c -> setCopperList(c.mem, c.d[0]));
        add(ports, 0x796c, c -> {
            GameMemory m = c.mem;
            int screen1 = m.read32(0x8282), screen2 = m.read32(0x8286);
            clearScreens(m);
            c.a[0] = screen1 + 0x3480 * 4;
            c.a[1] = screen2 + 0x3480 * 4;
            c.d[0] = sw(c.d[0], 0xffff);
            c.d[1] = 0;
        });
        add(ports, 0x368c, c -> {
            if (!canUnpack(c.mem, c.a[0], c.a[1])) {
                if (!unpackWarned) {
                    unpackWarned = true;
                    System.err.printf("unpacker $368C: format %08X at $%X run on the 68000 interpreter%n",
                            c.mem.read32(c.a[0]), c.a[0]);
                }
                c.callNested(0x368c, 50_000_000, true);
                return;
            }
            c.d[0] = unpack(c.mem, c.a[0], c.a[1], c.a[7]);
        });
    }

    private static void withExit(M68k c, java.util.function.Consumer<Exit> routine) {
        Exit e = new Exit(c);
        routine.accept(e);
        e.store(c);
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

    // ------------------------------------------------------------------ the map routine 0x532

    /** Joystick byte $8269 >= $40 (fire or second button): the map is left. */
    private static boolean pressed(GameMemory m) {
        return m.read8(0x8269) >= 0x40;
    }

    /**
     * One frame of the map's two loops (0x95E, 0x9A4), split at the VBL wait 0x1AE0 like the
     * original: the part after the wait of the current frame, the loop test (joystick byte
     * $8269), then the part before the next wait. Returns false when 0x532 returns.
     * {@code state[0]}: 0 before the start, 1 first loop (no scroll), 2 second loop, 3 over;
     * {@code state[1]}: the loop's frame counter (the word the dbcc / dbra count down).
     */
    static boolean frame(M68k c, int[] state) {
        return frame(c.mem, c.a[7], state);
    }

    /** @param stackPointer the stack pointer of 0x532 (its return address on top) */
    private static boolean frame(GameMemory m, int stackPointer, int[] state) {
        switch (state[0]) {
            case 0 -> {
                state[1] = start(m, stackPointer);
                state[0] = 1;
                beforeVbl(m);
                return true;
            }
            case 1 -> {
                sprites(m, null);
                tiles(m, null);
                if (!pressed(m)) { // dbcc: the counter only runs down while fire is not pressed
                    int counter = (state[1] - 1) & 0xffff;
                    if (counter != 0xffff) {
                        state[1] = counter;
                        beforeVbl(m);
                        return true;
                    }
                }
                m.write16(0x10d4, 0);
                scrollTo(m, m.read16(0x4f0));
                m.write8(0x1b80, 0);
                state[0] = 2;
                return secondLoop(m, state, m.read8(0x8271) == 0 ? 0x5dc : 0x64);
            }
            case 2 -> {
                scrollStep(m, null);
                sprites(m, null);
                tiles(m, null);
                int counter = (state[1] - 1) & 0xffff; // dbra
                if (counter == 0xffff) {
                    return end(m, state);
                }
                return secondLoop(m, state, counter);
            }
            default -> {
                return false;
            }
        }
    }

    /** 0x9A4: the loop test, then the part before the wait. */
    private static boolean secondLoop(GameMemory m, int[] state, int counter) {
        if (pressed(m)) {
            return end(m, state);
        }
        state[1] = counter;
        beforeVbl(m);
        return true;
    }

    private static void beforeVbl(GameMemory m) {
        objects(m, null);
        anims(m, null);
    }

    /** 0x9D0: sprite and bitplane DMA off, the interrupt off; 0x532 returns. */
    private static boolean end(GameMemory m, int[] state) {
        m.write16(CUSTOM + 0x96, 0x1a0);
        m.write16(CUSTOM + 0x9a, 0x10);
        state[0] = 3;
        return false;
    }

    /**
     * 0x532 up to its first frame (0x95E): copper list and screens, the three pictures unpacked,
     * the pointer table $4F2, the stage's entry of $2284 (scroll target $4F0, Bubba's start,
     * flipped arrow), the colour splits, the 69 lines of the lower part's copper list, the
     * sprites, the animated parts of the picture, the scroll start, the music flags. Returns
     * the first loop's frame count ($AD, $41 before stage 1).
     *
     * @param stackPointer the stack pointer of 0x532 (the unpacker saves its own in $3688)
     */
    static int start(GameMemory m, int stackPointer) {
        m.write16(CUSTOM + 0x96, 0x1e0);
        m.write16(CUSTOM + 0x9a, 0xc010);
        setCopperList(m, 0x61f3c);
        setScreens(m, m.read32(0x8286) + 0xb200);
        if (m.read8(0x108e6) != 0 && m.read8(0x8271) == 0) {
            m.write8(0x108e2, 0xff);
            m.write8(0x108e3, 0xfc);
        }
        clearScreens(m);
        m.write16(0xdff180, 0);
        m.write8(0x826a, 0);
        int unpackerSp = stackPointer - 4; // inside the routine, after the jsr
        unpack(m, 0x46b7c, m.read32(0x8282), unpackerSp);
        unpack(m, 0x4891a, m.read32(0x8286), unpackerSp);
        unpack(m, 0x4b810, m.read32(0x1088c), unpackerSp);
        int data = m.read32(0x1088c);
        for (int i = 0; i < 16; i++) { // offsets -> pointers
            m.write32(0x4f2 + 4 * i, m.read32(data + 4 * i) + data);
        }
        m.write16(TILES, 0);
        m.write16(0x18ce, 0);
        for (int i = 0; i < 8; i++) { // sprite channel offsets in the sprite buffers
            m.write16(0x14a0 + 2 * i, i * 0x400);
        }
        int spriteBuffers = m.read32(0x52e);
        for (int i = 0; i < 0x800; i++) {
            m.write32(spriteBuffers + 4 * i, 0);
        }
        m.write8(0x1212, 0);
        int stage = m.read16(0x7ef8);
        int n = stage == 0 ? 5 : 8;
        m.write16(0x1682, n);
        m.write16(0x1682 + 0x14, n);
        int entry = 0x2284 + (short) (stage << 3);
        m.write16(0x4f0, m.read16(entry));
        m.write16(0x10d6, 0);
        m.write16(0x10d8, m.read16(entry + 2));
        m.write16(0x10da, m.read16(entry + 4));
        if (m.read16(entry + 6) != 0) { // Bubba comes from the right: the arrow frames are mirrored
            m.write8(0x10d7, 0xff);
            int p = m.read32(0x51e);
            for (int i = 0; i < 0xc00; i++, p += 2) { // bit-reversed bytes ($573A), swapped
                int left = m.read8(p), right = m.read8(p + 1);
                m.write8(p, m.read8(0x573a + right));
                m.write8(p + 1, m.read8(0x573a + left));
            }
        }
        m.write32(0x1b8a, copperSplits(m, null));
        lowerCopper(m, m.read32(0x1b8a));
        buildSprites(m, null);
        int list = m.read32(0xe5a);
        writePointer(m, list + 2, list + 0x70);
        list += 0x12;
        writePointer(m, list, m.read32(0x1a30) + 4);
        writePointer(m, list + 8, m.read32(0x1a34) + 4);
        list += 0x10;
        m.write32(0x1214, list);
        list += 0x10;
        for (int i = 0; i < 15; i++) { // sprite colours
            m.write16(list + 4 * i, m.read16(0x22ac + 2 * i));
        }
        for (int k = 0; k < 3; k++) {
            addTile(m, 0x1239 + k, k, 0x213c);
        }
        // two lists of 6-byte entries: script offset from a base, destination, first image
        addTiles(m, 0x207a, 0x1f9c, 0x16);
        addTiles(m, 0x218c, 0x2020, 0xf);
        int script = m.read32(0x4f2);
        for (int i = 0; i < 12; i++, script += 0x67) {
            addTile(m, m.read16(0x222a + 2 * i), 0x54, script);
        }
        m.write32(0x2270, 0x1b90 + (short) (m.read16(TILES) * 0xe));
        int image = divu(m.read32(0x506) - m.read32(0x4fa), 0x18);
        for (int i = 0; i < 15; i++, image += 2) { // in picture 1
            addTile(m, -(m.read32(0x8282) + 0x8000 - m.read32(0x1b82)), image, 0x2187);
        }
        scrollTo(m, 0);
        m.write8(0x1b80, 0xff);
        scrollStep(m, null);
        sprites(m, null);
        int sprite1 = m.read32(0x1934), sprite2 = m.read32(0x1938); // movem.l L_01934(pc): shown 2 bytes too low by the disassembler
        int copper = m.read32(0xe5e);
        writePointer(m, copper + 2, sprite1 + 4);
        writePointer(m, copper + 0xa, sprite2 + 4);
        m.write32(0x1050, sprite1);
        m.write32(0x1054, sprite2);
        m.write32(0x1058, copper + 0x12);
        m.write16(0x10d4, 0x7fff);
        m.write8(0x1864, 0xff);
        m.write8(0x1864 + 0xe, 0xff);
        m.write8(0x1864 + 0x54, 0xff);
        m.write8(0x1864 + 0x62, 0xff);
        if (m.read8(0x8271) == 0) {
            // 0x90A: waits for $108E4 <= 0, loads map.np (0x6EF8) and starts it (0x1BADE, d0 = 5):
            // the music is played by the scene
            m.write16(0x108e4, 0x100);
            m.write8(0x108e6, 0xff);
        }
        setCopperList(m, 0x6321c);
        m.write32(0x5a9e, 0x1aec); // the map's VBL interrupt: clears $826C
        m.write16(CUSTOM + 0x9a, 0xc010);
        m.write16(CUSTOM + 0x96, 0x83e0);
        return m.read16(0x7ef8) == 0 ? 0x41 : 0xad;
    }

    /** The animated parts of a list of {@code count} 6-byte entries at {@code entries}. */
    private static void addTiles(GameMemory m, int scriptBase, int entries, int count) {
        for (int i = 0; i < count; i++, entries += 6) {
            addTile(m, m.read16(entries + 2), m.read16(entries + 4), scriptBase + (short) m.read16(entries));
        }
    }

    /** A pointer written as two copper moves: low word at p, high word at p + 4. */
    private static void writePointer(GameMemory m, int p, int pointer) {
        m.write16(p, pointer);
        m.write16(p + 4, pointer >>> 16);
    }

    /** divu.w: quotient in the low word, remainder in the high word; unchanged on overflow. */
    private static int divu(int dividend, int divisor) {
        long q = Integer.toUnsignedLong(dividend) / divisor;
        if (q > 0xffff) {
            return dividend;
        }
        return (int) (Integer.toUnsignedLong(dividend) % divisor << 16 | q);
    }

    /**
     * 0x66E-0x768: the copper list of the lower part, from {@code list}: 69 lines from $93,
     * each a WAIT ($C1) and the moves $194-$196 / $408 / $62C, the extra moves of $2274 on lines
     * $9E-$B5, the colour changes of the list $17DE (targets saved in $1808), the colours of the
     * second picture's line ($8286 + $26); then the end (line $D8: BPLCON2, sprite colours $22AC,
     * line $10C: INTREQ) and the first picture's 7 colours into ($E66).
     */
    private static void lowerCopper(GameMemory m, int list) {
        int ptr = list;
        int targets = 0x1808, changes = 0x17de;
        int line = 0x93;
        for (int i = 0; i < 69; i++) {
            m.write16(0x1af6 + 2 * i, ptr - list); // offsets of the lines, for the scroll
            m.write8(ptr, line);
            m.write8(ptr + 1, 0xc1);
            m.write16(ptr + 2, 0xfffe);
            m.write16(ptr + 4, 0x194);
            m.write16(ptr + 6, 0x408);
            m.write16(ptr + 8, 0x196);
            m.write16(ptr + 10, 0x62c);
            ptr += 12;
            int colours = 2;
            if (line >= 0x9e && line < 0xb6) {
                colours = 6;
                m.write8(ptr, line);
                m.write8(ptr + 1, 0xfd);
                m.write16(ptr + 2, 0xfffe);
                ptr += 4;
                for (int k = 0; k < 4; k++) {
                    m.write32(ptr, m.read32(0x2274 + 4 * k));
                    ptr += 4;
                }
            }
            line = (line + 1) & 0xff;
            m.write8(ptr, line);
            m.write8(ptr + 1, 1);
            m.write16(ptr + 2, 0xfffe);
            ptr += 4;
            while (line == m.read16(changes)) { // entries: line, count, first register, values
                m.write32(targets, ptr);
                targets += 4;
                int count = m.read16(changes + 2);
                int reg = m.read16(changes + 4);
                changes += 6;
                for (int k = ((count - 1) & 0xffff) + 1; k > 0; k--) {
                    m.write16(ptr, reg);
                    m.write16(ptr + 2, m.read16(changes));
                    ptr += 4;
                    changes += 2;
                    reg = (reg + 2) & 0xffff;
                }
            }
            int src = m.read32(0x8286) + 0x26;
            for (int k = 0; k < colours; k++) {
                m.write16(ptr, 0x194 + 2 * k);
                m.write16(ptr + 2, m.read16(src + 2 * k));
                ptr += 4;
            }
        }
        m.write16(ptr, 0xd801);
        m.write16(ptr + 2, 0xfffe);
        m.write32(ptr + 4, 0x01040024);
        ptr += 8;
        for (int k = 0; k < 15; k++) {
            m.write16(ptr, 0x1a2 + 2 * k);
            m.write16(ptr + 2, m.read16(0x22ac + 2 * k));
            ptr += 4;
        }
        m.write16(ptr, 0xffe1);
        m.write16(ptr + 2, 0xfffe);
        m.write16(ptr + 4, 0x0c01);
        m.write16(ptr + 6, 0xfffe);
        m.write16(ptr + 8, 0x9c);
        m.write16(ptr + 10, 0x8010);
        m.write32(ptr + 12, 0xfffffffe);
        int src = m.read32(0x8282) + 0x14, dst = m.read32(0xe66) + 0x1e;
        for (int k = 0; k < 7; k++) {
            m.write16(dst + 4 * k, m.read16(src + 2 * k));
        }
    }

    // ------------------------------------------------------------------ common routines

    /** $5D40: the two screen pointers $8456 / $845A (base, base + $1400). */
    static void setScreens(GameMemory m, int base) {
        m.write32(0x8456, base);
        m.write32(0x845a, base + 0x1400);
    }

    /** $7D40: COP1LC, kept in $7D4E. */
    static void setCopperList(GameMemory m, int list) {
        m.write32(0xdff080, list);
        m.write32(0x7d4e, list);
    }

    /** $796C: both screens cleared ($3480 longs each; pointers at $8282 / $8286). */
    static void clearScreens(GameMemory m) {
        int screen1 = m.read32(0x8282); // movem.l L_08282(pc): shown 2 bytes too low by the disassembler
        int screen2 = m.read32(0x8286);
        for (int i = 0; i < 0x3480; i++) {
            m.write32(screen1 + 4 * i, 0);
            m.write32(screen2 + 4 * i, 0);
        }
    }

    private static boolean unpackWarned;

    /** Whether {@link #unpack} decodes the data: RNC method 1, destination after the packed data. */
    static boolean canUnpack(GameMemory m, int src, int dst) {
        int plen = m.read32(src + 8);
        return m.read32(src) == 0x524e4301 && plen >= 0 && Integer.compareUnsigned(dst, src + 18 + plen) >= 0;
    }

    /**
     * $368C: the generic unpacker, for RNC method 1 with the destination after the packed data
     * (the map's pictures; see {@link #canUnpack}), decoded by {@link bubba.extract.Rnc}. Returns
     * the unpacked length (the original's d0, every other register kept). The original keeps its
     * stack pointer after saving 15 registers in $3688.
     *
     * @param stackPointer the stack pointer inside the routine (after the jsr)
     */
    static int unpack(GameMemory m, int src, int dst, int stackPointer) {
        if (!canUnpack(m, src, dst)) {
            throw new IllegalStateException(String.format("unpacker $368C: format %08X at $%X", m.read32(src), src));
        }
        byte[] packed = new byte[18 + m.read32(src + 8)];
        for (int i = 0; i < packed.length; i++) {
            packed[i] = (byte) m.read8(src + i);
        }
        byte[] out = bubba.extract.Rnc.unpack1(packed, 0).data();
        for (int i = 0; i < out.length; i++) {
            m.write8(dst + i, out[i]);
        }
        m.write32(0x3688, stackPointer - 60); // a7 after movem.l d0-d7/a0-a6,-(a7)
        return out.length;
    }

    // ------------------------------------------------------------------ the map's routines

    /** Register value of a routine's entry (0 when called from Java: it only matters for the exit). */
    private static int in(Exit e, int reg) {
        return e == null ? 0 : e.r[reg];
    }

    /**
     * $C8E: the colour splits of the copper list from $632C8: the two pictures' headers
     * ($8282 / $8286: count, first line, then per split a line and 7 colours) and the fixed
     * splits of $D40 are merged by line; each split is a WAIT (line + $2B) and 7 colour moves
     * ($182 picture 1, $192 picture 2; a WAIT only once when both split on the same line).
     * Ends with the two bitmap pointers (after the headers) in $1B82 / $1B86 and returns the end
     * of the list.
     */
    static int copperSplits(GameMemory m, Exit exit) {
        int ptr = 0x632c8;
        int src1 = m.read32(0x8282), src2 = m.read32(0x8286);
        int count1 = m.read16(src1), line1 = m.read16(src1 + 2);
        src1 += 4;
        int count2 = m.read16(src2), line2 = m.read16(src2 + 2);
        src2 += 4;
        int fixed = 0xd40, saved = 0xe56;
        int lastLine = -1;                         // d7: the line of the last split
        boolean coloured = false, fixedCopied = false;
        while (true) {
            int fixedLine = (short) m.read16(fixed);
            if ((short) line1 > fixedLine && (short) line2 > fixedLine) { // a fixed split first
                m.write8(ptr, fixedLine + 0x2b);
                m.write8(ptr + 1, 1);
                m.write16(ptr + 2, 0xfffe);
                ptr += 4;
                m.write32(saved, ptr);
                saved += 4;
                int longs = m.read16(fixed + 2);
                fixed += 4;
                for (int k = 0; k < longs; k++) {
                    m.write32(ptr, m.read32(fixed));
                    ptr += 4;
                    fixed += 4;
                }
                fixedCopied = true;
                continue;
            }
            if ((short) line1 > (short) line2) { // picture 2's split first
                lastLine = line2;
                ptr = splitWait(m, ptr, line2);
                ptr = splitColours(m, ptr, 0x192, src2);
                src2 += 14;
                coloured = true;
                count2 = (count2 - 1) & 0xffff;
                line2 = 0x3e8;
                if (count2 != 0) {
                    line2 = m.read16(src2);
                    src2 += 2;
                }
                continue;
            }
            if (line1 == line2 && (short) line1 >= 0x3e8) { // both lists over ($D04)
                m.write32(0x1b82, src1);
                m.write32(0x1b86, src2);
                if (exit != null) { // the two pictures' registers are swapped at that point
                    int[] r = exit.r;
                    int d0 = r[D0], d1 = r[D1], d2 = r[D2], d3 = r[D3];
                    r[D0] = sw(d2, count2);
                    r[D1] = sw(d3, line2);
                    r[D2] = sw(d0, count1);
                    r[D3] = sw(d1, line1);
                    r[D4] = sw(r[D4], 0x182);
                    r[D5] = coloured ? 0xffff : fixedCopied ? sw(r[D5], 0xffff) : r[D5];
                    if (lastLine >= 0) {
                        r[D7] = sw(r[D7], lastLine);
                    }
                    r[A0] = ptr;
                    r[A1] = src1;
                    r[A2] = src2;
                    r[A3] = fixed;
                    r[A4] = saved;
                    r[A5] = src1;
                }
                return ptr;
            }
            lastLine = line1;
            ptr = splitWait(m, ptr, line1);
            ptr = splitColours(m, ptr, 0x182, src1);
            src1 += 14;
            coloured = true;
            count1 = (count1 - 1) & 0xffff;
            line1 = 0x3e8;
            if (count1 != 0) {
                line1 = m.read16(src1);
                src1 += 2;
            }
            if (line2 == lastLine) { // picture 2 splits on the same line: its colours too
                ptr = splitColours(m, ptr, 0x192, src2);
                src2 += 14;
                count2 = (count2 - 1) & 0xffff;
                line2 = 0x3e8;
                if (count2 != 0) {
                    line2 = m.read16(src2);
                    src2 += 2;
                }
            }
        }
    }

    /** $D04: a WAIT on the split's line + $2B. */
    private static int splitWait(GameMemory m, int ptr, int line) {
        m.write8(ptr, line + 0x2b);
        m.write8(ptr + 1, 0xdf);
        m.write16(ptr + 2, 0xfffe);
        return ptr + 4;
    }

    /** $D1C: 7 colour moves from register {@code reg} with the words of {@code src}. */
    private static int splitColours(GameMemory m, int ptr, int reg, int src) {
        for (int k = 0; k < 7; k++) {
            m.write16(ptr, reg + 2 * k);
            m.write16(ptr + 2, m.read16(src + 2 * k));
            ptr += 4;
        }
        return ptr;
    }

    /**
     * $13B8: the map's sprites (records $1610, or $176C from the 18th on except before stage
     * 4, which then has one sprite more): their place in the sprite buffers ($52E, per channel
     * offsets $14A0), the list $18CE and, for the animated ones, the records of $1818 (frames
     * from $50E); the still ones get their image copied. Then the 8 sprite pointers of the
     * copper list ($6323E).
     */
    static void buildSprites(GameMemory m, Exit exit) {
        int animRec = 0x1818;
        int frames = m.read32(0x50e);
        int buffers = m.read32(0x52e);
        int rec = 0x1610;
        int list = 0x18ce;
        // register values kept for the exit: channel * 2 (d1), height / size (d2), buffer
        // offset (d3), flags (d4), frame count (d5), the sprite's start - end (d6), steps (d7)
        int channel2 = in(exit, D1), size = in(exit, D2), offset = in(exit, D3), flags = in(exit, D4);
        int frameCount = in(exit, D5), startMinusEnd = in(exit, D6), steps = in(exit, D7);
        int data = in(exit, A6);
        m.write16(list, 0xffff);
        list += 2;
        int counter = 0x17;
        do {
            if (counter == 6) {
                counter = 3;
                if (m.read16(0x7ef8) != 3) {
                    counter = 2;
                    rec = 0x176c;
                    frames += 0x850;
                }
            }
            m.write16(0x18ce, m.read16(0x18ce) + 1);
            channel2 = sw(channel2, m.read16(rec));
            m.write16(list, m.read16(rec + 2));     // x
            m.write16(list + 2, m.read16(rec + 4)); // y
            size = sw(size, m.read16(rec + 6));     // height
            m.write16(list + 4, size);
            flags = m.read32(rec + 8);
            m.write32(list + 6, flags);
            rec += 12;
            list += 10;
            channel2 = sw(channel2, channel2 + channel2);
            int slot = 0x14a0 + (short) channel2;
            offset = sw(offset, m.read16(slot));
            data = buffers + (short) offset;
            m.write32(list, data);
            list += 4;
            int start = data;
            m.write32(data, 0);
            data += 4;
            if (flags < 0) { // animated: a record of $1818, frames blitted later
                m.write32(animRec, frames);
                offset = sw(offset, size << 2);
                if ((short) flags < 0) {
                    offset = sw(offset, offset + offset);
                }
                m.write16(animRec + 4, offset); // frame size
                frameCount = sw(frameCount, m.read16(rec));
                steps = sw(steps, m.read16(rec + 2));
                rec += 4;
                m.write8(animRec + 6, 0);
                m.write8(animRec + 7, steps);
                m.write8(animRec + 8, 0);
                m.write8(animRec + 9, 1);
                steps = sw(steps, steps - 1);
                m.write32(animRec + 10, m.read32(rec));
                rec += 4;
                animRec += 14;
                offset = (offset & 0xffff) * (frameCount & 0xffff); // mulu.w
                frames += (short) offset;
                size = sw(size, size << 2);
                data += (short) size;
                size = sw(size, (size & 0xffff) >>> 2);
            } else { // still: its image copied now
                size = sw(size, size - 1);
                for (int k = (size & 0xffff) + 1; k > 0; k--) {
                    m.write32(data, m.read32(frames));
                    frames += 4;
                    data += 4;
                }
                size = sw(size, 0xffff);
            }
            startMinusEnd = start - data;
            m.write16(slot, m.read16(slot) - startMinusEnd);
            if ((short) flags < 0) { // a pair: the second sprite of the channel pair
                offset = sw(offset, m.read16(slot + 2));
                data = buffers + (short) offset;
                m.write32(list, data);
                m.write32(data, 0);
                data += 4;
                m.write16(slot + 2, m.read16(slot + 2) - startMinusEnd);
                if (flags >= 0) {
                    size = sw(size, m.read16(rec - 6) - 1);
                    for (int k = (size & 0xffff) + 1; k > 0; k--) {
                        m.write32(data, m.read32(frames));
                        frames += 4;
                        data += 4;
                    }
                    size = sw(size, 0xffff);
                }
            }
            list += 4;
        } while (--counter >= 0);
        for (int i = 0; i < 8; i++) {
            writePointer(m, 0x6323e + 8 * i, buffers + 0x400 * i);
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = 0xffff;
            r[D1] = swap(buffers + 0x400 * 7);
            r[D2] = size;
            r[D3] = offset;
            r[D4] = flags;
            r[D5] = frameCount;
            r[D6] = startMinusEnd;
            r[D7] = steps;
            r[A0] = 0x6323e + 8 * 8; // past the 8 sprite pointers
            r[A1] = frames;
            r[A2] = buffers + 0x400 * 8;
            r[A3] = rec;
            r[A4] = 0x14a0;
            r[A5] = list;
            r[A6] = data;
        }
    }

    /**
     * $14B0: a new animated part of the picture in the list $1B8E (at most $4A): destination
     * {@code dest} in picture 2 (dest < 0: -dest in picture 1, rows of $2A bytes), first image
     * {@code image}, script {@code script} (frame count, then frames). Returns its record, 0
     * when the list is full.
     */
    static int addTile(GameMemory m, int dest, int image, int script) {
        int count = m.read16(TILES);
        if ((short) count >= 0x4a) {
            return 0;
        }
        m.write16(TILES, count + 1);
        int rec = 0x1b90 + (short) (count * 0xe);
        m.write16(rec + 4, image);
        boolean picture1 = dest < 0;
        m.write8(rec + 3, picture1 ? 0xff : 0);
        m.write32(rec + 6, (picture1 ? -dest : dest) + m.read32(picture1 ? 0x1b82 : 0x1b86));
        m.write8(rec + 1, m.read8(script));
        m.write8(rec + 2, 0);
        m.write32(rec + 0xa, script + 1);
        m.write8(rec, 1);
        return rec;
    }

    /**
     * $1282: the map's sprites (list $18CE: x, y, height, flags, control word pointers): for
     * the animated ones (flags < 0, records of 14 bytes at $1818), when the delay runs out, the
     * next frame is blitted into the sprite data (twice for a pair); then the control words
     * (VSTART/HSTART, VSTOP and the high bits) from the position relative to the scroll.
     */
    static void sprites(GameMemory m, Exit exit) {
        int list = 0x18d0;
        int count = m.read16(0x18ce);
        int anim = 0x1818;
        int scroll = m.read32(0x4d4);
        int originPicture2 = (short) ((scroll >>> 16) - 0x90);
        int originPicture1 = (short) (m.read16(0x4ec) - 0x90);
        m.write32(CUSTOM + 0x40, 0x09f00000);
        m.write32(CUSTOM + 0x44, -1);
        m.write32(CUSTOM + 0x64, 0);
        // register values (kept whole for the exit): x (d2), y (d3), height (d4), flags (d7),
        // the blit size then second control word (d5), the frame offset (d6)
        int x = 0, y = 0, height = 0, flags = 0, origin = 0;
        int word2 = in(exit, D5), frameOffset = in(exit, D6), ctrl = in(exit, A3);
        for (int n = count + 1; n > 0; n--) {
            x = (short) m.read16(list);
            y = (short) m.read16(list + 2);
            height = (short) m.read16(list + 4);
            flags = m.read32(list + 6);
            list += 10;
            if (flags < 0) {
                if (m.read8(anim + 6) != 0) {
                    int delay = (m.read8(anim + 9) - 1) & 0xff;
                    m.write8(anim + 9, delay);
                    if (delay == 0) { // next frame: (frame, delay) pairs of the script
                        int script = m.read32(anim + 0xa);
                        frameOffset = sw(frameOffset, m.read8(anim + 8) * 2);
                        m.write8(anim + 9, m.read8(script + (short) frameOffset + 1));
                        int src = m.read8(script + (short) frameOffset) * m.read16(anim + 4) + m.read32(anim);
                        m.write32(CUSTOM + 0x50, src);
                        int dst = m.read32(list) + 4;
                        m.write32(CUSTOM + 0x54, dst);
                        word2 = sw(dst, (height << 7) + 1);
                        m.write16(CUSTOM + 0x58, word2);
                        if ((short) flags < 0) { // the pair's second sprite: A goes on
                            frameOffset = m.read32(list + 4) + 4;
                            m.write32(CUSTOM + 0x54, frameOffset);
                            m.write16(CUSTOM + 0x58, word2);
                        }
                        m.write8(anim + 8, m.read8(anim + 8) + 1);
                        word2 = sb(word2, m.read8(anim + 7));
                        if ((byte) word2 <= (byte) m.read8(anim + 8)) {
                            if (m.read8(list - 3) == 0) {
                                m.write8(anim + 6, 0);
                            } else {
                                m.write8(anim + 8, 0);
                            }
                        }
                    }
                }
                anim += 0xe;
            }
            ctrl = m.read32(list);
            list += 4;
            origin = (byte) flags < 0 ? originPicture1 : originPicture2;
            x = sw(x, x - origin);
            if ((short) x < 0) {
                x = sw(x, 0);
            } else if ((short) x > 0x1c0) {
                x = sw(x, 0x1c0);
            }
            y = sw(y, y + 0x2c);
            if ((short) y < 0) {
                y = sw(y, 0);
            }
            // control words, built through the X flag as in the original
            int w = (y + height) & 0xffff;
            w = (w << 2) & 0xffff;
            int xf = flags >> 15 & 1;                   // add.w d7,d7
            flags = sw(flags, flags << 1);
            int nx = w >> 15 & 1;                       // addx.w d5,d5
            w = ((w << 1) | xf) & 0xffff;
            xf = nx;
            xf = w >> 12 & 1;                           // lsl.w #4,d5
            w = (w << 4) & 0xffff;
            xf = y >> 8 & 1;                            // lsl.w #8,d3
            y = sw(y, y << 8);
            nx = w >> 15 & 1;                           // addx.w d5,d5
            w = ((w << 1) | xf) & 0xffff;
            xf = nx;
            nx = w >> 7 & 1;                            // addx.b d5,d5
            w = (w & 0xff00) | (((w << 1) | xf) & 0xff);
            xf = x & 1;                                 // lsr.w #1,d2
            x = sw(x, (x & 0xffff) >>> 1);
            w = (w & 0xff00) | (((w << 1) | xf) & 0xff); // addx.b d5,d5
            word2 = sw(word2, w);
            y = sb(y, x);
            m.write16(ctrl, y);
            m.write16(ctrl + 2, word2);
            ctrl += 4;
            if ((short) flags < 0) {
                ctrl = m.read32(list);
                m.write16(ctrl, y);
                m.write16(ctrl + 2, word2);
                ctrl += 4;
            }
            list += 4;
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = sw(r[D0], 0xffff);
            r[D1] = (scroll << 16) | (origin & 0xffff);
            r[D2] = x;
            r[D3] = y;
            r[D4] = height;
            r[D5] = word2;
            r[D6] = frameOffset;
            r[D7] = flags;
            r[A0] = list;
            r[A2] = anim;
            r[A3] = ctrl;
            r[A4] = originPicture2;
            r[A5] = originPicture1;
            r[A6] = CUSTOM;
        }
    }

    /**
     * $14F2: the animated parts of the picture (list $1B8E, 14 bytes each: delay, frames,
     * frame, playfield, first image, destination, script): at the end of the delay, the next
     * image (24 bytes of $4FA) is written one byte per line into its playfield (rows of $40 or
     * $2A bytes).
     */
    static void tiles(GameMemory m, Exit exit) {
        int count = m.read16(TILES);
        int rec = 0x1b90;
        boolean fired = false;
        int image = 0, dest = 0, imageData = 0;
        for (int n = count; n > 0; n--, rec += 0xe) {
            int delay = (m.read8(rec) - 1) & 0xff;
            m.write8(rec, delay);
            if (delay != 0) {
                continue;
            }
            int frame = m.read8(rec + 2);
            m.write8(rec + 2, frame + 1);
            if (m.read8(rec + 1) == m.read8(rec + 2)) {
                m.write8(rec + 2, 0);
            }
            int script = m.read32(rec + 0xa); // (image, delay) pairs
            m.write8(rec, m.read8(script + 2 * frame + 1));
            image = (m.read8(script + 2 * frame) + m.read16(rec + 4)) & 0xffff;
            dest = m.read32(rec + 6);
            imageData = m.read32(0x4fa) + (short) (image * 24);
            int row = m.read8(rec + 3) == 0 ? 0x40 : 0x2a;
            for (int k = 0; k < 24; k++) {
                m.write8(dest + k * row, m.read8(imageData + k));
            }
            fired = true;
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = sw(r[D0], 0xffff);
            r[A0] = 0x1b90 + 0xe * count;
            if (fired) {
                r[D1] = sw(r[D1], image << 3);
                r[D2] = sw(r[D2], image * 24);
                r[A1] = dest;
                r[A2] = imageData + 24;
            }
        }
    }

    /** $E76: the map's objects ($18D0): $E8A, $103A, $105C, then $1176. */
    static void objects(GameMemory m, Exit exit) {
        if (exit != null) {
            exit.r[A6] = 0x18d0;
        }
        cycle(m, exit);
        copperSprites(m, exit);
        bubba(m, exit);
        lastStage(m, exit);
    }

    /**
     * $E8A: every $50 frames ($F42), the two groups of objects swap ($F44 rotated): their
     * columns are restarted through {@link #newAnim}, their animation records ($1818 / $1826)
     * re-armed, and 6 longs of sprite pointers ($100A / $1022) copied to ($E56). While the
     * current group's record is idle, its 1 or 4 columns are cleared.
     */
    static void cycle(GameMemory m, Exit exit) {
        int objects = 0x18d0;
        int timer = (short) m.read16(0xf42) - 1;
        m.write16(0xf42, timer);
        boolean swapped = timer <= 0;
        int columns = 0, records = 0, table = 0, pointers = 0, script = 0, lastRec = 0, y = 0;
        if (swapped) {
            m.write16(0xf42, 0x50);
            int w = m.read16(0xf44);
            w = ((w << 1) | (w >>> 15)) & 0xffff; // rol.w
            m.write16(0xf44, w);
            int group;
            if ((short) w < 0) {
                m.write16(0xf42, 0xdc);
                for (int k = 0; k < 4; k++) {
                    m.write32(objects + 0x12, 0xfffffff0);
                }
                group = objects;
                records = 0x1818;
                table = 0xf4e;
                pointers = 0x100a;
                columns = 1;
            } else {
                m.write32(objects, 0xfffffff0);
                group = objects + 0x12;
                records = 0x1826;
                table = 0xfe8;
                pointers = 0x1022;
                columns = 4;
            }
            m.write32(0xf46, group);
            m.write32(0xf4a, records);
            int x = m.read16(table);
            y = m.read16(table + 2);
            script = table + 4;
            for (int k = 0; k < columns; k++) {
                lastRec = newAnim(m, x + 0x10 * k, y, group + 0x12 * k, script);
            }
            for (int k = 0; k < columns; k++) {
                int rec = records + 0xe * k;
                m.write8(rec + 6, 0xff);
                m.write8(rec + 8, 0);
                m.write8(rec + 9, 1);
            }
            int dst = m.read32(0xe56);
            for (int k = 0; k < 6; k++) {
                m.write32(dst + 4 * k, m.read32(pointers + 4 * k));
            }
        }
        boolean cleared = m.read8(m.read32(0xf4a) + 6) == 0;
        int column = 0, clearCount = 0;
        if (cleared) {
            column = m.read32(0xf46);
            clearCount = (short) m.read16(0xf44) < 0 ? 1 : 4;
            for (int k = 0; k < clearCount; k++) {
                m.write32(column + 0x12 * k, 0);
            }
        }
        if (exit != null) {
            int[] r = exit.r;
            r[A0] = 0xf42;
            if (swapped) {
                r[D0] = 0xffff;
                r[D1] = 0xffff0000 | y;
                r[D3] = 0xffff;
                r[D4] = sw(r[D4], 0xffff);
                newAnimRegisters(exit, script, lastRec);
                r[A2] = m.read32(0xe56) + 24;
                r[A3] = records + 0xe * columns;
                r[A4] = script;
                r[A5] = pointers + 24;
            }
            r[A1] = m.read32(0xf4a);
            if (cleared) {
                r[D0] = 0xffff;
                r[D1] = sw(r[D1], m.read16(0xf44));
                r[A1] = column + 0x12 * clearCount;
            }
        }
    }

    /** $103A: two sprite control words copied into the copper list (pointers at $1050). */
    static void copperSprites(GameMemory m, Exit exit) {
        int sprite1 = m.read32(0x1050); // movem.l L_01050(pc): shown 2 bytes too low by the disassembler
        int sprite2 = m.read32(0x1054);
        int copper = m.read32(0x1058);
        m.write16(copper, m.read16(sprite1));
        m.write16(copper + 4, m.read16(sprite1 + 2));
        m.write16(copper + 8, m.read16(sprite2));
        m.write16(copper + 0xc, m.read16(sprite2 + 2));
        if (exit != null) {
            exit.r[A0] = sprite1 + 4;
            exit.r[A1] = sprite2 + 4;
            exit.r[A2] = copper;
        }
    }

    /**
     * $105C: Bubba on the map. Timer $10D4; once the scroll has stopped ($4DC = 0), his 4
     * animation records ($187A) start (table $10DC, $24 frames), then he keeps walking
     * (table $10E2, or $112C when $10D7 is set: facing left, columns from x + $30 going left).
     */
    static void bubba(GameMemory m, Exit exit) {
        int timer = (short) m.read16(0x10d4) - 1;
        m.write16(0x10d4, timer);
        if (timer > 0) {
            if (exit != null) {
                exit.r[A0] = 0x10d6;
            }
            return;
        }
        int script, frames;
        boolean started = (short) m.read16(0x10d6) >= 0;
        int stepAtStart = 0;
        if (started) {
            stepAtStart = m.read32(0x4dc);
            if (stepAtStart != 0) { // the scroll still moves
                if (exit != null) {
                    exit.r[A0] = 0x10d8;
                    exit.r[D1] = stepAtStart;
                }
                return;
            }
            m.write8(0x10d6, 0xff);
            for (int k = 0; k < 4; k++) {
                int rec = 0x187a + 0xe * k;
                m.write8(rec + 6, 0xff);
                m.write8(rec + 8, 0);
                m.write8(rec + 9, 1);
            }
            script = 0x10dc;
            frames = 0x24;
        } else {
            script = m.read8(0x10d7) != 0 ? 0x112c : 0x10e2;
            frames = 0x18;
        }
        boolean left = m.read8(0x10d7) != 0;
        m.write16(0x10d4, frames);
        int x = m.read16(0x10d8), y = m.read16(0x10da);
        int step = 0x10;
        if (left) {
            x += 0x30;
            step = 0xfff0;
        }
        int lastRec = 0;
        for (int k = 0; k < 4; k++) {
            lastRec = newAnim(m, x + step * k, y, 0x18d0 + 0xea + 0x12 * k, script);
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = (x + step * 4) & 0xffff;
            r[D1] = sw(started ? stepAtStart : r[D1], y);
            r[D6] = step;
            r[D7] = 0xffff;
            newAnimRegisters(exit, script, lastRec);
            r[A1] = 0x18d0 + 0xea + 0x12 * 4;
            r[A4] = script;
        }
    }

    /**
     * $1176: on the maps after stage 4 ($7EF8 > 3), once the scroll is past $C7: the colours of
     * the last part (tables $22BA, $17DE / $1808) are set once ($1212), and the two sprites of
     * $1A30 are moved into the copper list ($1214) then cleared.
     */
    static void lastStage(GameMemory m, Exit exit) {
        int stage = m.read16(0x7ef8);
        if ((short) stage - 3 <= 0) {
            if (exit != null) {
                exit.r[D0] = sw(exit.r[D0], stage - 3);
            }
            return;
        }
        int copper = m.read32(0x1214);
        boolean before = (short) m.read16(0x4d4) < 0xc7;
        m.write8(copper - 0x1a, before ? 0xff : 0);
        if (before) {
            if (exit != null) {
                exit.r[D0] = sw(exit.r[D0], stage - 3);
                exit.r[A0] = copper;
            }
            return;
        }
        int d0 = sw(in(exit, D0), stage - 3), d1 = in(exit, D1);
        if ((byte) m.read8(0x1212) >= 0) {
            m.write8(0x1212, 0xff);
            for (int k = 0; k < 3; k++) {
                m.write16(0x1a04 + 0x12 * k, 0x8c);
            }
            int colours = m.read32(0xe62);
            for (int k = 0; k < 8; k++) {
                m.write16(colours + 2 + 4 * k, m.read16(0x22ba + 2 * k));
            }
            int changes = 0x17de, targets = 0x1808;
            while (true) { // entries of $17DE (line, count, register, values): the sprite colours
                int line = m.read16(changes);
                changes += 2;
                if ((short) line < 0) {
                    d0 = line;
                    break;
                }
                int count = m.read16(changes);
                int reg = m.read16(changes + 2);
                changes += 4 + 2 * (short) count;
                d1 = sw(d1, reg - 0x1a2);
                int src = 0x22ac + (short) d1;
                int dst = m.read32(targets);
                targets += 4;
                for (int k = ((count - 1) & 0xffff) + 1; k > 0; k--) {
                    m.write16(dst + 2, m.read16(src));
                    src += 2;
                    dst += 4;
                }
            }
        }
        int sprite1 = m.read32(0x1a30), sprite2 = m.read32(0x1a34);
        m.write16(copper, m.read16(sprite1));
        m.write16(sprite1, 0);
        m.write16(copper + 4, m.read16(sprite1 + 2));
        m.write16(sprite1 + 2, 0);
        m.write16(copper + 8, m.read16(sprite2));
        m.write16(sprite2, 0);
        m.write16(copper + 0xc, m.read16(sprite2 + 2));
        m.write16(sprite2 + 2, 0);
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = d0;
            r[D1] = d1;
            r[A0] = copper;
            r[A1] = 0x1a30;
            r[A2] = sprite1 + 4;
            r[A3] = sprite2 + 4;
        }
    }

    /**
     * $1218: a new animation in the first free record of the 8 at $1A80 ({@code x} / {@code y}
     * written to {@code target}, then frame count from {@code script}, target, script). Returns
     * the record, 0 when none is free.
     */
    static int newAnim(GameMemory m, int x, int y, int target, int script) {
        for (int rec = ANIMS; rec < ANIMS + 8 * 0xc; rec += 0xc) {
            if ((short) m.read16(rec) <= 0) {
                m.write16(target, x);
                m.write16(target + 2, y);
                m.write16(rec, m.read16(script));
                m.write32(rec + 2, target);
                m.write32(rec + 6, script + 2);
                m.write8(rec + 10, 0);
                m.write8(rec + 11, 1);
                return rec;
            }
        }
        return 0;
    }

    /** The registers $1218 leaves: a0 past the frame count, a2 past the record, d2 its dbra count. */
    private static void newAnimRegisters(Exit e, int script, int rec) {
        if (rec != 0) {
            e.r[A0] = script + 2;
            e.r[A2] = rec + 0xc;
            e.r[D2] = 7 - (rec - ANIMS) / 0xc;
        } else {
            e.r[A0] = script;
            e.r[A2] = ANIMS + 8 * 0xc - 0xc;
            e.r[D2] = 0xffff;
        }
    }

    /**
     * $123C: the 8 animation records of $1A80 (frames left, target, script, step, delay):
     * when the delay runs out, the next step (dx, dy, delay) moves the target.
     */
    static void anims(GameMemory m, Exit exit) {
        int lastStep = 0, lastTarget = 0;
        boolean moved = false;
        for (int rec = ANIMS; rec < ANIMS + 8 * 0xc; rec += 0xc) {
            if ((short) m.read16(rec) <= 0) {
                continue;
            }
            int delay = (m.read8(rec + 0xb) - 1) & 0xff;
            m.write8(rec + 0xb, delay);
            if (delay != 0) {
                continue;
            }
            m.write16(rec, m.read16(rec) - 1);
            int stepAddr = 3 * m.read8(rec + 0xa) + m.read32(rec + 6);
            int dx = (byte) m.read8(stepAddr), dy = (byte) m.read8(stepAddr + 1);
            m.write8(rec + 0xb, m.read8(stepAddr + 2));
            int target = m.read32(rec + 2);
            m.write16(target, m.read16(target) + dx);
            m.write16(target + 2, m.read16(target + 2) + dy);
            m.write8(rec + 0xa, m.read8(rec + 0xa) + 1);
            moved = true;
            lastStep = (stepAddr & 0xffff0000) | (dx & 0xffff);
            lastTarget = target;
            if (exit != null) {
                exit.r[D2] = sw(exit.r[D2], dy);
            }
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = 0xffff;
            r[A0] = ANIMS + 8 * 0xc;
            if (moved) {
                r[D1] = lastStep;
                r[A1] = lastTarget + 4;
            }
        }
    }

    /**
     * $9E2: scroll towards {@code target} (word; the target is in the high word of the
     * position): the slowing point is a quarter of the way before it, the step = max speed /
     * (distance / 4) (divu.w, kept on overflow).
     */
    static void scrollTo(GameMemory m, int target) {
        int goal = (target & 0xffff) << 16;
        int pos = m.read32(0x4d4);
        int maxSpeed = m.read32(0x4e0);
        int quarter = (goal - pos) >> 2;
        int divisor = quarter >>> 16; // the high word, after a swap
        int step = divisor == 0 ? 0 : (short) divu(maxSpeed, divisor); // ext.l
        m.write32(0x4d4, pos);
        m.write32(0x4d8, 0);
        m.write32(0x4dc, step);
        m.write32(0x4e0, maxSpeed);
        m.write32(0x4e4, goal);
        m.write32(0x4e8, goal - quarter);
    }

    /** The registers $9E2 leaves: d0-d5 = the 6 longs of $4D4, d6 the swapped quarter. */
    private static void scrollToRegisters(M68k c) {
        GameMemory m = c.mem;
        for (int i = 0; i < 6; i++) {
            c.d[i] = m.read32(0x4d4 + 4 * i);
        }
        c.d[6] = swap((c.d[4] - c.d[0]) >> 2);
        c.a[0] = 0x4d4;
    }

    /**
     * $A14: one step of the scroll ($4D4: speed up to the max, slow down after the slowing
     * point, stop on the target), then the bitplane pointers of both playfields and of the
     * lower part in the copper list, the scroll delays, new colours when a 16-pixel column is
     * crossed, the sprite x of the map's objects, and two blits (a new column of the picture,
     * the matching column of the lower part).
     */
    static void scrollStep(GameMemory m, Exit exit) {
        int pos = m.read32(0x4d4), speed = m.read32(0x4d8), accel = m.read32(0x4dc), maxSpeed = m.read32(0x4e0);
        int goal = m.read32(0x4e4), slowAt = m.read32(0x4e8);
        if (goal > pos) {
            if (pos < slowAt) {
                speed += accel;
                if (speed > maxSpeed) {
                    speed = maxSpeed;
                }
            } else {
                speed -= accel;
            }
            pos += speed;
        } else {
            pos = goal;
            speed = 0;
            accel = 0;
        }
        m.write32(0x4d4, pos);
        m.write32(0x4d8, speed);
        m.write32(0x4dc, accel);
        m.write32(0x4e0, maxSpeed);

        // picture 1 scrolls 6 times as fast as picture 2 (the high word of the position)
        int scroll1 = (pos * 6) >>> 16;
        m.write16(0x4ec, scroll1);
        int column1 = m.read32(0x1b82) + ((short) (scroll1 & 0xfff0) >> 3);
        int delay1 = -scroll1 & 0xf;
        int plane1 = delay1 == 0 ? column1 - 2 : column1;
        int scroll2 = pos >>> 16;
        int delay2 = -scroll2 & 0xf;
        int plane2 = m.read32(0x1b86) + ((short) (scroll2 & 0xfff0) >> 3) - (delay2 == 0 ? 2 : 0);
        int bplcon1 = (delay2 << 4) | delay1;
        int lowerColumn = column1 + 0x2f40; // pushed: the source of the lower part's blit
        int lowerPlane = plane1 + 0x2f40;
        int copper = m.read32(0xe66);
        m.write16(copper + 2, bplcon1);

        // past $28, picture 1 is replaced by the scrolling column window of picture 2's speed
        int newColumn = 0;                  // pushed: the source of the new column (< 0: none)
        // register values kept for the exit: the high word of d2, d3, d4, d6, d7
        int d2High = (pos + pos) & 0xffff0000, d3 = maxSpeed, d4 = goal, d6 = in(exit, D6), d7 = in(exit, D7);
        if ((short) (scroll2 - 0x28) >= 0) {
            int col = (scroll2 - 0x20) & 0xffff;
            newColumn = 0xffff8000; // lea $8000.w: sign-extended (no blit of the lower part)
            d7 = 0;
            int old = m.read16(0x4ee);
            d3 = sw(maxSpeed, old >>> 4);
            if (scroll2 >>> 4 != old >>> 4) { // a 16-pixel column crossed: new colours
                d7 = (short) col < 0x40 ? 0xff : 0;
                m.write16(0x4ee, m.read16(0x4d4));
                int colours = m.read32(0x4f6);
                int dst = m.read32(0xe66) - 0x1e;
                for (int k = 0; k < 7; k++) {
                    m.write16(0x632ea + 4 * k, m.read16(colours + 2 * k));
                    m.write16(dst + 4 * k, m.read16(colours + 2 * k));
                }
                newColumn = colours + 14;
            }
            int colIndex = col >>> 4;
            int colOffset = colIndex * 0x240;
            d2High = colOffset & 0xffff0000;
            newColumn += (short) colOffset;
            int word = ((colIndex + 0xf) * 2) & 0xffff;
            plane1 = m.read32(0x1b82) + (short) word;
            column1 = plane1;
            int high = bplcon1 & 0xf0;
            if (high == 0) {
                plane1 -= 2;
            }
            bplcon1 = high | high >>> 4;
            if ((d7 & 0xff) != 0) { // the animated parts of the lower part follow the column
                d6 = plane1;
                d7 = newColumn;
                int index = (((word - 0x1e) & 0xffff) * 2) & 0xffff;
                d3 = (short) m.read16(0x2260 + (short) index); // movem.w: sign-extended
                d4 = (short) m.read16(0x2260 + (short) index + 2);
                int tile = m.read32(0x2270);
                int offsets = 0x2242 + (short) d4;
                for (int k = d3 & 0xffff; k > 0; k--) {
                    m.write32(tile + 6, column1 + 0x28 + (short) m.read16(offsets));
                    offsets += 2;
                    tile += 0xe;
                }
                d3 |= 0xffff;
                m.write32(0x2270, tile);
            }
        }
        m.write16(0x632ae, bplcon1);
        for (int k = 0; k < 3; k++) {
            writePointer(m, 0x6327e + 8 * k, plane1 + 0x2a * k);
            writePointer(m, 0x63296 + 8 * k, plane2 + 0x40 * k);
            writePointer(m, copper + 6 + 8 * k, lowerPlane + 0x2a * k);
        }

        // the sprites' x of the lower part's lines and of the objects follow picture 2
        int negScroll = -(m.read16(0x4d4) & 0xfffc) & 0xffff;
        int hstart1 = (((negScroll + 0x180) & 0xffff) >>> 1) | 1;
        int spriteList = m.read32(0x1b8a);
        for (int k = 0; k < 69; k++) {
            m.write8(spriteList + (short) m.read16(0x1af6 + 2 * k) + 1, hstart1);
        }
        int hstart2 = (negScroll + 0x210) & 0xffff;
        if ((short) hstart2 > 0x1fc) {
            hstart2 = 0x1fc;
        }
        hstart2 = (hstart2 >>> 1) | 1;
        for (int k = 0; k < 24; k++) {
            m.write8(spriteList + (short) m.read16(0x1b0c + 2 * k) + 0xd, hstart2);
        }
        int d1 = (lowerPlane + 0x54) << 16 | m.read16(0x1b0c + 2 * 23);
        d1 = sb(d1, m.read8(0x1b80));
        boolean blit = (d1 & 0xff) == 0;
        int d0 = 0xffff, a1 = 0x1b3c, a2 = 0x63296;
        if (blit) {
            m.write32(CUSTOM + 0x44, -1);
            m.write16(CUSTOM + 0x66, 0x28);
            m.write32(CUSTOM + 0x40, 0x09000000);
            if (newColumn >= 0) { // a new column of the picture (none: cleared)
                if (newColumn != 0) {
                    m.write16(CUSTOM + 0x40, 0x9f0);
                }
                m.write16(CUSTOM + 0x64, 0);
                m.write32(CUSTOM + 0x50, newColumn);
                m.write32(CUSTOM + 0x54, column1 + 0x28);
                m.write16(CUSTOM + 0x58, 0x4801);
            }
            a2 = lowerColumn + 0x28;
            a1 = 0;
            d1 = sw(d1, 0x900);
            int scroll = m.read16(0x4ec);
            if ((short) scroll >= 0x430) { // the lower part's own picture ($52A) from $430 on
                d0 = (((scroll - 0x430) >>> 4) & 0xffff) * 0x300;
                a1 = m.read32(0x52a) + (short) d0;
                d1 = sw(d1, 0x9f0);
            } else {
                d0 = sw(newColumn, scroll - 0x430);
            }
            m.write16(CUSTOM + 0x40, d1);
            m.write16(CUSTOM + 0x64, 0);
            m.write32(CUSTOM + 0x50, a1);
            m.write32(CUSTOM + 0x54, a2);
            m.write16(CUSTOM + 0x58, 0x6001);
        }
        if (exit != null) {
            int[] r = exit.r;
            r[D0] = d0;
            r[D1] = d1;
            r[D2] = d2High | (hstart2 & 0xffff);
            r[D3] = d3;
            r[D4] = d4;
            r[D5] = slowAt;
            r[D6] = d6;
            r[D7] = sw(d7, hstart1);
            r[A0] = spriteList;
            r[A1] = a1;
            r[A2] = a2;
            r[A3] = 0x632ae;
            r[A4] = lowerPlane + 0x7e;
            r[A5] = blit ? CUSTOM : copper + 6 + 24;
            r[A6] = column1;
        }
    }
}
