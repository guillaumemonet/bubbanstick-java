package bubba.level;

import bubba.cpu.GameMemory;
import bubba.world.BlockTable;
import bubba.world.LevelMap;

/**
 * Builds the level structures in the emulated game memory exactly like the level start code of
 * the original, so that the native routines and the game's collision routines (which read them)
 * run unchanged on the 68000 interpreter:
 * <ul>
 *   <li>level variables (code 0x65BA): width $10A4A, height $10A4C, cells $10A4E, row bytes $10A48,
 *       water level $10A50/$10A54/$10A5E;</li>
 *   <li>the {@link BlockTable} and the {@link bubba.world.BlockIndex} (code 0x6A62): for each block
 *       the attribute word, the graphics pointers and, for slopes, 16 bytes "15 - height";</li>
 *   <li>graphics pointer overrides from info+[$E2] (code 0x6B0C);</li>
 *   <li>the {@link LevelMap}, each cell replaced by the offset of its block entry (code 0x6B48).</li>
 * </ul>
 */
public final class LevelMemory {

    /** Buffers placed in spare RAM (the original allocates them at boot). */
    public static final int BLOCK_GFX = 0x80000;   // L_1088c: 0x80 bytes per block
    public static final int BLOCK_TABLE = BlockTable.ADDRESS; // L_10890
    public static final int MAP = LevelMap.ADDRESS;           // L_10888

    private LevelMemory() {
    }

    public static void build(GameMemory ram, byte[] info, int[] rawMap) {
        int width = u16(info, 0), height = u16(info, 2);
        // level variables (0x65BA)
        ram.level.waterGoalPy(u16(info, 0x4a));
        ram.level.surfacePy(u16(info, 0x4a));
        ram.level.water(u16(info, 0x4a) << 16);
        ram.level.waterSpeedPx(0);
        ram.level.waterMoveWord(0);
        ram.level.dimensions((width << 16) | height);
        ram.level.cellCount(width * height);
        ram.level.rowBytes(width * 2);
        ram.level.rows(height);
        // L_1113A = C_000D0 (code 0x6C18) and the protection key written at boot (code 0x38EE):
        // some object scripts check (L_1113A)+$4098 == $38891291 and sabotage themselves otherwise
        ram.contacts.protection(0x60000 + 0xd0);
        ram.write32(0x60000 + 0x4168, 0x38891291);
        ram.write32(0xf4, 0x38891291);
        ram.map.graphics(BLOCK_GFX);
        ram.map.blocks(BLOCK_TABLE);
        ram.map.cells(MAP);

        // block table (0x6A62)
        int count = u16(info, 4);
        int attrs = 0xe6;
        int profiles = u16(info, 0xde);
        int pairs = u16(info, 0xe0);
        int pointersPerBlock = 0x10;
        int nextProfileBlock = u16(info, pairs);
        int pairPos = pairs + 2;
        if (nextProfileBlock == 0) {
            pointersPerBlock = u16(info, 0x0a) >> 2;
        }
        int a0 = 0; // the entry in the block table
        int gfx = BLOCK_GFX;
        for (int block = 0; block < count; block++) {
            ram.blockIndex.entryAt(2 * block, a0);
            ram.blocks.attributes(a0, u16(info, attrs + 2 * block));
            a0 += 2;
            for (int k = 0; k < pointersPerBlock; k++) {
                ram.blocks.picture(a0, gfx);
                a0 += 4;
            }
            if (block == nextProfileBlock) {
                // "lsl.w #4,d3 / lea (a2,d3.w),a5": 16-bit offset, sign extended ($FFFF -> -16)
                int p = profiles + (short) (u16(info, pairPos) << 4);
                pairPos += 2;
                for (int k = 0; k < 16; k++) {
                    int b = p + k >= 0 && p + k < info.length ? info[p + k] & 0xff : 0;
                    ram.blocks.byteAt(a0++, 15 - b);
                }
                nextProfileBlock = u16(info, pairPos);
                pairPos += 2;
            }
            gfx += 0x80;
        }
        if (a0 > BlockTable.SIZE) {
            throw new IllegalStateException("block table too large: " + Integer.toHexString(a0));
        }

        // graphics pointer overrides (0x6AEE)
        int columns = u16(info, 0x0a) >> 2;
        ram.level.blockRange(u16(info, 0x0a));
        ram.level.blockStep(u16(info, 0x0c));
        ram.level.blockPhase(0);
        int p = u16(info, 0xe2);
        while (p + 2 <= info.length) {
            int b = (short) u16(info, p);
            p += 2;
            if (b < 0) {
                break;
            }
            int a3 = ram.blockIndex.entry(b) + 2;
            for (int k = 0; k < columns && p + 2 <= info.length; k++) {
                ram.blocks.picture(a3, BLOCK_GFX + (u16(info, p) << 7));
                a3 += 4;
                p += 2;
            }
        }

        // map converted to block entry offsets (0x6B48)
        int cells = width * height;
        for (int i = 0; i < cells && i < rawMap.length; i++) {
            ram.levelMap.cellAt(MAP + 2 * i, ram.blockIndex.entry(rawMap[i] & 0x3ff));
        }
        ram.levelMap.cellAt(MAP + 2 * cells, 0);
    }

    private static int u16(byte[] b, int o) {
        return o + 1 < b.length ? ((b[o] & 0xff) << 8) | (b[o + 1] & 0xff) : 0;
    }
}
