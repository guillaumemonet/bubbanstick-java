package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * End of the level start and status bar init, exact ports (register level):
 * <ul>
 *   <li>0x6C18: work pointers, sound driver entry $108EA, block animation queue cleared
 *       (0xC666), the level's own start routine (offset table $10B18, set code), the check
 *       point (0xCAEA), the input routine $833E (0x6CD8: none), then Bubba standing (0xA652)
 *       or the end-of-level state (0xB96E), through the epilogue 0x9FD8;</li>
 *   <li>0x8638: status bar sprites drawn (score digits, energy boxes, lives) and the values
 *       reset ($10AB0.., energy refilled step by step from $108BE).</li>
 * </ul>
 * Some immediates of the original are relocated pointers (chip hunk): they are read from the
 * code image.
 */
final class LevelStart {

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};

    private LevelStart() {
    }

    private static void add(Map<Integer, Ports.Port> ports, int addr, M68k.Hook h) {
        ports.put(addr, new Ports.Port() {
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

    static void register(Map<Integer, Ports.Port> ports) {
        add(ports, 0x6c18, LevelStart::start);
        ports.put(0x8638, c -> statusBar(c.mem));
        ports.put(0xc666, new Ports.Port() {
            @Override
            public void run(M68k c) {
                clearAnims(c);
            }

            @Override
            public int[] outputs() {
                return new int[]{0, 8};
            }
        });
        ports.put(0x6cd8, c -> { }); // input routine: nothing (rts)
    }

    /** 0x6C18. */
    static void start(M68k c) {
        GameMemory m = c.mem;
        int[] d = c.d, a = c.a;
        m.write32(0x1113a, m.read32(0x6c1a)); // relocated immediates
        m.write32(0x1113e, m.read32(0x6c24));
        m.write8(0x10a66, 0);
        a[0] = 0x1114a;
        m.write32(a[0], m.read32(0x108fa));
        m.write32(a[0] + 4, m.read32(0x10902));
        a[0] += 8;
        m.write32(0x108ea, 0x7bc8);
        clearAnims(c);
        a[0] = 0x10b18 + (short) m.read16(0x10b18);
        Calls.call(c, a[0]); // the level's start routine
        m.write32(0x42a2, m.read32(0x6c5e));
        m.write32(0x108ca, 0);
        m.write32(0x10912, 0x900000);
        Calls.call(c, 0xcaea);
        m.write16(0x108c2, 0);
        m.write16(0x108c4, 0);
        d[0] = sb(d[0], m.read8(0x108e8));
        if ((d[0] & 0xff) == 0) {
            a[0] = 0x6cd8;
            m.write32(0x833e, a[0]);
            m.write32(0x10aa8, 0x17596);
            m.write32(0x10aac, 0x17514);
            m.write16(0x10b0a, 0);
        }
        m.write32(0x5a6e, 0);
        // 0x6CB8: Bubba standing (0xA652) or jumping for joy (0xB96E), then the epilogue 0x9FD8
        int sub = m.read8(0x108e7) == 0 ? HeroHandlers.standing(c) : HeroHandlers.levelEndStart(c);
        HeroStates.epilogue(m, HeroHandlers.HERO, HeroHandlers.STATE, sub);
    }

    /** 0xC666: block animation queue cleared (the count at $C750, then 20 entries of $16 bytes). */
    static void clearAnims(GameMemory m) {
        m.write16(0xc750, 0);
        for (int i = 0; i < 20; i++) {
            m.write16(0xc752 + i * 0x16, 0);
        }
    }

    /** The adapter of 0xC666: registers as the original leaves them. */
    private static void clearAnims(M68k c) {
        clearAnims(c.mem);
        c.a[0] = 0xc752 + 20 * 0x16;
        c.d[0] = 0xffff;
    }

    /** Font of the status bar (chip hunk): digits 0-9 then the "x", 24 bytes each. */
    private static final int FONT = 0x45fbc;
    private static final int FULL_BOX = 0x45f8c, EMPTY_BOX = 0x45fa4;
    private static final int GLYPH = 24;

    /**
     * 0x8638: status bar drawn into its sprite data (L_082A6), the values reset.
     * The sprite data interleaves the two words of each line: a glyph is 24 bytes copied every
     * other byte, and the next position alternates between 1 and $6B bytes away.
     */
    static void statusBar(GameMemory m) {
        for (int k = 0; k < 8; k++) { // movem.l $8618(pc) (shown $8616 by the disassembly)
            m.write32(0x83cc + 4 * k, m.read32(0x8618 + 4 * k));
        }
        int bar = m.read32(0x82a6);
        m.write32(0x10ab0, 0);
        m.write16(0x10ab4, 0);
        m.write16(0x10ab6, 1);
        m.write16(0x10ab8, m.read16(0x108be)); // energy refilled step by step from there
        m.write16(0x108be, 0);
        m.write32(0x10aba, 0);
        // score: 6 BCD digits, from the right
        int step = 0x6b0001; // the low word is the next step, swapped after each glyph
        int score = m.read32(0x108b8) >>> 8;
        int pos = bar + 0x1519;
        for (int i = 0; i < 6; i++) {
            copyGlyph(m, FONT + (score & 0xf) * GLYPH, pos);
            score >>>= 4;
            pos -= (short) step;
            step = swap(step);
        }
        // energy: full boxes then empty ones (6 in all)
        int full = m.read16(0x108be);
        int empty = (6 - full) & 0xffff;
        pos = bar + 0x1478;
        for (int i = 0; i < full; i++) {
            copyGlyph(m, FULL_BOX, pos);
            pos += (short) step;
            step = swap(step);
        }
        for (int i = 0; i < empty; i++) {
            copyGlyph(m, EMPTY_BOX, pos);
            pos += (short) step;
            step = swap(step);
        }
        // lives: the "x" and the digit, interleaved
        int lives = (short) m.read16(0x108bc);
        if (lives > 10) {
            lives = 10;
        }
        int digit = FONT + (short) (lives * GLYPH), x = FONT + 0xf0;
        int dst = bar + 0x1584;
        for (int i = 0; i < GLYPH; i++) {
            m.write8(dst++, m.read8(x + i));
            m.write8(dst++, m.read8(digit + i));
        }
        m.write32(0x10ac6, 0xffff0000);
    }

    private static void copyGlyph(GameMemory m, int src, int dst) {
        for (int i = 0; i < GLYPH; i++) {
            m.write8(dst + 2 * i, m.read8(src + i));
        }
    }
}
