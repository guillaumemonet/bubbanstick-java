package bubba.game;

import bubba.cpu.GameMemory;

/**
 * The water of a level, moved by the display interrupt (code 0x4CB8, part 0x5008-0x505C) at
 * every VBL, except during the pause: the surface $10A50 (long, y.w:frac) goes toward the
 * target $10A54 at the speed $10A58 ($10A5C = direction: $FF up, 1 down, 0 still), and the
 * line $10A5E used by the game (and the display) is the surface plus a swell (table $10A68,
 * 32 words, index $10A5D turning backwards). A level has water when bit 14 of $10A5E is clear.
 */
public final class Water {

    private Water() {
    }

    /** True when the level has water (code 0x6844: add.w / bmi). */
    public static boolean present(GameMemory m) {
        return (short) (m.read16(0x10a5e) << 1) >= 0;
    }

    /** One VBL of the water. */
    public static void vbl(GameMemory m) {
        int d7 = 0;
        long d2 = (long) m.read32(0x10a50) - m.read32(0x10a54);
        if ((int) d2 != 0) {
            int d0 = m.read32(0x10a58);
            boolean reached;
            if ((int) d2 > 0) { // sub.l / ble: signed
                reached = (long) (int) d2 - d0 <= 0;
                if (!reached) {
                    d7 = -1;
                    d0 = -d0;
                }
            } else { // add.l / bmi
                d7 = 1;
                reached = (int) d2 + d0 >= 0;
            }
            if (reached) {
                m.write32(0x10a50, m.read32(0x10a54));
                d7 = 0;
            } else {
                m.write32(0x10a50, m.read32(0x10a50) + d0);
            }
            m.write16(0x10a5e, m.read16(0x10a50));
        }
        m.write8(0x10a5c, d7);
        if ((d7 & 0xff) == 0) {
            m.write32(0x10a58, 0);
        }
        int t = (m.read8(0x10a5d) - 1) & 0x3f;
        m.write8(0x10a5d, t);
        m.write16(0x10a5e, m.read16(0x10a68 + (t & 0x3e)) + m.read16(0x10a50));
    }

    /**
     * 0x583A: the two underwater palettes of COLOR00-31 ($8162): $81E2 (red halved, green - 1/4,
     * blue + 2) and $8222 (the same with blue + 5), components clamped.
     */
    public static void palettes(GameMemory m) {
        for (int i = 0; i < 32; i++) {
            int c = m.read16(0x8162 + 2 * i);
            int r = Math.max(0, ((c >> 8 & 15) + 2) >> 1);
            int g = c >> 4 & 15;
            g = Math.max(0, g - (g >> 2));
            int b = Math.min(15, (c & 15) + 2);
            int w = r << 8 | g << 4 | b;
            m.write16(0x81e2 + 2 * i, w);
            m.write16(0x8222 + 2 * i, (w - b) | Math.min(15, b + 3));
        }
    }
}
