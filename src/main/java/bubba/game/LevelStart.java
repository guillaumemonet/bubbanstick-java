package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;

/**
 * End of the level start and status bar init:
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
public final class LevelStart {

    private LevelStart() {
    }

    /** 0x6C18. */
    public static void start(GameMemory m) {
        m.contacts.protection(m.read32(0x6c1a)); // relocated immediates
        m.contacts.colours(m.read32(0x6c24));
        m.level.checked(0);
        m.contacts.minX(m.cameraLimits.minX());
        m.contacts.maxX(m.cameraLimits.maxX());
        m.levelEnd.soundDriver(0x7bc8);
        clearAnims(m);
        m.levelCode.start(0x10b18 + (short) m.read16(0x10b18)); // the level's start routine
        m.fade.list(m.read32(0x6c5e));
        m.camera.x(0);
        m.bubba.x(0x900000);
        Respawn.checkPoint(m); // 0xCAEA
        m.heroPicture.frame(0);
        m.heroPicture.facingWord(0);
        if (m.levelEnd.again() == 0) {
            m.write32(0x833e, 0x6cd8); // the input routine: none
            m.write32(0x10aa8, m.bigObjects.address); // the original code finds its lists there
            m.write32(0x10aac, m.objects.address);
            m.clock.frames(0);
        }
        m.write32(0x5a6e, 0);
        // 0x6CB8: Bubba standing (0xA652) or jumping for joy (0xB96E), then the epilogue 0x9FD8
        int sub = m.levelEnd.done() == 0 ? HeroHandlers.standing(m) : HeroHandlers.levelEndStart(m);
        HeroStates.epilogue(m, sub);
    }

    /** 0xC666: block animation queue cleared (the count at $C750, then 20 entries of $16 bytes). */
    static void clearAnims(GameMemory m) {
        m.write16(0xc750, 0);
        for (int i = 0; i < 20; i++) {
            m.write16(0xc752 + i * 0x16, 0);
        }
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
    public static void statusBar(GameMemory m) {
        for (int k = 0; k < 8; k++) { // movem.l $8618(pc) (shown $8616 by the disassembly)
            m.write32(0x83cc + 4 * k, m.read32(0x8618 + 4 * k));
        }
        int bar = m.read32(0x82a6);
        m.status.points(0);
        m.status.livesChange(0);
        m.status.energyChange(1);
        m.status.energySteps(m.player.energy()); // energy refilled step by step from there
        m.player.energy(0);
        m.status.deadLong(0);
        // score: 6 BCD digits, from the right
        int step = 0x6b0001; // the low word is the next step, swapped after each glyph
        int score = m.player.score() >>> 8;
        int pos = bar + 0x1519;
        for (int i = 0; i < 6; i++) {
            copyGlyph(m, FONT + (score & 0xf) * GLYPH, pos);
            score >>>= 4;
            pos -= (short) step;
            step = swap(step);
        }
        // energy: full boxes then empty ones (6 in all)
        int full = m.player.energy();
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
        int lives = (short) m.player.lives();
        if (lives > 10) {
            lives = 10;
        }
        int digit = FONT + (short) (lives * GLYPH), x = FONT + 0xf0;
        int dst = bar + 0x1584;
        for (int i = 0; i < GLYPH; i++) {
            m.write8(dst++, m.read8(x + i));
            m.write8(dst++, m.read8(digit + i));
        }
        m.status.faceShownLong(0xffff0000);
    }

    private static void copyGlyph(GameMemory m, int src, int dst) {
        for (int i = 0; i < GLYPH; i++) {
            m.write8(dst + 2 * i, m.read8(src + i));
        }
    }
}
