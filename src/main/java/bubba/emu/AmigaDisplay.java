package bubba.emu;

import bubba.cpu.GameMemory;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Amiga display of one frame from a copper list in the game memory (OCS, lores): copper MOVE /
 * WAIT / SKIP and the COPJMP strobes, bitplanes (single or dual playfield, BPLCON1 scroll,
 * modulos, pointers changed down the screen), the 8 hardware sprites (DMA, attached pairs,
 * POS / CTL rewritten by the copper) and the BPLCON2 priorities. Copper moves take effect at
 * their beam position, colours down to the pixel.
 * <p>
 * Used by the screens drawn by the original code itself (the map between stages): the 68000
 * code builds the copper list and the bitmaps, this class shows them.
 */
public final class AmigaDisplay {

    /** First and last+1 horizontal beam positions shown (lores pixels). */
    public static final int H0 = 0x81, WIDTH = 320;
    /** First and last+1 lines shown. */
    public static final int V0 = 0x2c, HEIGHT = 256;

    private final GameMemory m;
    private final int[] reg = new int[0x100]; // custom registers, by (offset / 2)
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);

    private record Event(int v, int h, int reg, int value) {
    }

    // sprite DMA state, per channel
    private final int[] sprPtr = new int[8], sprPos = new int[8], sprCtl = new int[8];
    private final int[] sprA = new int[8], sprB = new int[8];
    private final int[] sprState = new int[8]; // 0 read POS/CTL, 1 waiting VSTART, 2 displaying
    private final boolean[] sprShown = new boolean[8];
    /** Dev: -Dbubba.noSprites=true hides the sprites. */
    private static final boolean NO_SPRITES = Boolean.getBoolean("bubba.noSprites");
    /** Dev: lines of sprite data fetched by DMA in the last frame, per channel. */
    public final int[] shownLines = new int[8];

    public AmigaDisplay(GameMemory m) {
        this.m = m;
    }

    private int r(int offset) {
        return reg[offset >> 1];
    }

    private static int argb(int v) {
        return ((v >> 8 & 15) * 0x110000) | ((v >> 4 & 15) * 0x1100) | ((v & 15) * 0x11);
    }

    /** Copper list starting at {@code list} -> the beam-ordered register writes. */
    private List<Event> copper(int list, int cop2) {
        List<Event> out = new ArrayList<>();
        int cop1lc = list, cop2lc = cop2;
        int pc = list, v = 0, h = 0;
        for (int n = 0; n < 20000; n++) {
            int w1 = m.read16(pc), w2 = m.read16(pc + 2);
            pc += 4;
            if ((w1 & 1) == 0) { // MOVE
                int rg = w1 & 0x1fe;
                if (rg == 0x80) {
                    cop1lc = (cop1lc & 0xffff) | w2 << 16;
                } else if (rg == 0x82) {
                    cop1lc = (cop1lc & 0xffff0000) | w2;
                } else if (rg == 0x84) {
                    cop2lc = (cop2lc & 0xffff) | w2 << 16;
                } else if (rg == 0x86) {
                    cop2lc = (cop2lc & 0xffff0000) | w2;
                } else if (rg == 0x88) {
                    pc = cop1lc;
                } else if (rg == 0x8a) {
                    pc = cop2lc;
                } else {
                    out.add(new Event(v, h, rg, w2));
                }
                continue;
            }
            if (w1 == 0xffff && w2 == 0xfffe) {
                break;
            }
            int wv = w1 >> 8, wh = w1 & 0xfe;
            int vv = wv | (v & 0x100);
            if (vv < v && v >= 0xff) { // past line 255: the 8 bits wrap
                vv = wv | 0x100;
            }
            boolean reached = vv < v || (vv == v && wh <= h);
            if ((w2 & 1) != 0) { // SKIP: next instruction skipped when the beam is past
                if (reached) {
                    pc += 4;
                }
            } else if (!reached) { // WAIT
                v = vv;
                h = wh;
            }
        }
        return out;
    }

    /** Renders the frame of the copper list at {@code list} ({@code cop2}: COP2LC at start). */
    public BufferedImage render(int list, int cop2) {
        java.util.Arrays.fill(reg, 0);
        java.util.Arrays.fill(sprState, 0);
        java.util.Arrays.fill(sprPtr, 0);
        java.util.Arrays.fill(sprShown, false);
        java.util.Arrays.fill(shownLines, 0);
        java.util.Arrays.fill(sprPos, 0);
        java.util.Arrays.fill(sprCtl, 0);
        List<Event> events = copper(list, cop2);
        int e = 0;
        int[] planePtr = new int[6];
        int[] words = new int[6 * 24];
        for (int v = 0; v < V0 + HEIGHT; v++) {
            // moves before the bitplane fetch of the line
            while (e < events.size() && (events.get(e).v < v || events.get(e).v == v && events.get(e).h < 0x38)) {
                apply(events.get(e++), planePtr);
            }
            spriteLine(v);
            int diwStart = r(0x8e), diwStop = r(0x90);
            int vStart = diwStart >> 8, vStop = (diwStop >> 8) | ((diwStop & 0x8000) == 0 ? 0x100 : 0);
            int planes = r(0x100) >> 12 & 7;
            boolean dma = v >= vStart && v < vStop && planes > 0;
            int fetch = Math.min(24, ((r(0x94) - r(0x92)) >> 3) + 1);
            if (dma) {
                for (int p = 0; p < planes; p++) {
                    for (int w = 0; w < fetch; w++) {
                        words[p * 24 + w] = m.read16(planePtr[p] + 2 * w);
                    }
                }
            }
            int y = v - V0;
            int lineEnd = v + 1;
            for (int x = 0; x < WIDTH; x++) {
                int hpos = H0 + x;
                // colour and control moves reaching this pixel (copper h in colour clocks)
                while (e < events.size() && events.get(e).v < lineEnd && events.get(e).h * 2 <= hpos) {
                    Event ev = events.get(e);
                    if (isPointer(ev.reg) || ev.reg == 0x108 || ev.reg == 0x10a) {
                        break; // fetch registers: at the end of the line
                    }
                    apply(ev, planePtr);
                    e++;
                }
                if (y >= 0) {
                    pixels[y * WIDTH + x] = pixel(hpos, v, dma, planes, fetch, words);
                }
            }
            if (dma) {
                for (int p = 0; p < planes; p++) {
                    planePtr[p] += 2 * fetch + (short) r((p & 1) == 0 ? 0x108 : 0x10a);
                }
            }
            // the rest of the line's moves
            while (e < events.size() && events.get(e).v == v) {
                apply(events.get(e++), planePtr);
            }
        }
        image.setRGB(0, 0, WIDTH, HEIGHT, pixels, 0, WIDTH);
        return image;
    }

    private static boolean isPointer(int rg) {
        return rg >= 0xe0 && rg < 0xf8;
    }

    private void apply(Event ev, int[] planePtr) {
        int rg = ev.reg;
        reg[rg >> 1] = ev.value;
        if (isPointer(rg)) {
            int p = (rg - 0xe0) >> 2;
            planePtr[p] = (rg & 2) == 0 ? (planePtr[p] & 0xffff) | ev.value << 16 : (planePtr[p] & 0xffff0000) | ev.value;
        } else if (rg >= 0x120 && rg < 0x140) {
            int s = (rg - 0x120) >> 2;
            sprPtr[s] = (rg & 2) == 0 ? (sprPtr[s] & 0xffff) | ev.value << 16 : (sprPtr[s] & 0xffff0000) | ev.value;
        } else if (rg >= 0x140 && rg < 0x180) {
            int s = (rg - 0x140) >> 3;
            switch (rg & 6) {
                case 0 -> sprPos[s] = ev.value;
                case 2 -> { // CTL: disarmed, data from the pointer at VSTART
                    sprCtl[s] = ev.value;
                    sprState[s] = 1;
                    sprShown[s] = false;
                }
                case 4 -> {
                    sprA[s] = ev.value;
                    sprShown[s] = true;
                }
                default -> sprB[s] = ev.value;
            }
        }
    }

    private int vStart(int s) {
        return (sprPos[s] >> 8) | (sprCtl[s] & 4) << 6;
    }

    private int vStop(int s) {
        return (sprCtl[s] >> 8) | (sprCtl[s] & 2) << 7;
    }

    private void readControl(int s) {
        sprPos[s] = m.read16(sprPtr[s]);
        sprCtl[s] = m.read16(sprPtr[s] + 2);
        sprPtr[s] += 4;
        sprState[s] = sprPos[s] == 0 && sprCtl[s] == 0 ? 3 : 1;
    }

    /** Sprite DMA of line v. */
    private void spriteLine(int v) {
        if (v < 0x19) {
            return;
        }
        for (int s = 0; s < 8; s++) {
            if (sprState[s] == 0) {
                readControl(s);
            }
            if (sprState[s] == 1 && v == vStart(s)) {
                sprState[s] = 2;
            }
            if (sprState[s] == 2) {
                if (v == vStop(s)) {
                    sprShown[s] = false;
                    readControl(s);
                    if (sprState[s] == 1 && v == vStart(s)) {
                        sprState[s] = 2;
                    } else {
                        continue;
                    }
                }
                sprA[s] = m.read16(sprPtr[s]);
                sprB[s] = m.read16(sprPtr[s] + 2);
                sprPtr[s] += 4;
                sprShown[s] = true;
                shownLines[s]++;
            }
        }
    }

    private int pixel(int hpos, int v, boolean dma, int planes, int fetch, int[] words) {
        int con1 = r(0x102), con2 = r(0x104);
        boolean dual = (r(0x100) & 0x400) != 0;
        int pf1 = 0, pf2 = 0, single = 0;
        if (dma) {
            int d1 = con1 & 15, d2 = con1 >> 4 & 15;
            for (int p = 0; p < planes; p++) {
                int i = hpos - H0 - ((p & 1) == 0 ? d1 : d2);
                if (i < 0 || i >= fetch * 16) {
                    continue;
                }
                int bit = words[p * 24 + (i >> 4)] >> (15 - (i & 15)) & 1;
                if (bit == 0) {
                    continue;
                }
                single |= 1 << p;
                if ((p & 1) == 0) {
                    pf1 |= 1 << (p >> 1);
                } else {
                    pf2 |= 1 << (p >> 1);
                }
            }
        }
        // window
        int diwStart = r(0x8e), diwStop = r(0x90);
        int hStart = diwStart & 0xff, hStop = (diwStop & 0xff) | 0x100;
        if (hpos < hStart || hpos >= hStop || !dma) {
            pf1 = pf2 = single = 0;
        }
        int spr = 0, pair = 8;
        for (int s = 0; s < 8 && spr == 0 && !NO_SPRITES; s++) {
            if (!sprShown[s]) {
                continue;
            }
            int hs = (sprPos[s] & 0xff) << 1 | (sprCtl[s] & 1);
            int i = hpos - hs - 1;
            if (i < 0 || i >= 16) {
                continue;
            }
            int a = sprA[s] >> (15 - i) & 1, b = sprB[s] >> (15 - i) & 1;
            int val = a | b << 1;
            int odd = s | 1;
            boolean attached = (sprCtl[odd] & 0x80) != 0 && sprShown[odd];
            if (attached) {
                int even = s & ~1;
                int hs2 = (sprPos[even] & 0xff) << 1 | (sprCtl[even] & 1);
                int j = hpos - hs2 - 1;
                int full = 0;
                if (j >= 0 && j < 16) {
                    full = (sprA[even] >> (15 - j) & 1) | (sprB[even] >> (15 - j) & 1) << 1
                            | (sprA[odd] >> (15 - j) & 1) << 2 | (sprB[odd] >> (15 - j) & 1) << 3;
                }
                if (full != 0) {
                    spr = 16 + full;
                    pair = s >> 1;
                }
                continue;
            }
            if (val != 0) {
                spr = 16 + (s >> 1) * 4 + val;
                pair = s >> 1;
            }
        }
        int colour;
        if (dual) {
            int c1 = pf1 == 0 ? 0 : pf1, c2 = pf2 == 0 ? 0 : 8 + pf2;
            boolean pf2Front = (con2 & 0x40) != 0;
            int p1 = con2 & 7, p2 = con2 >> 3 & 7;
            int front = pf2Front ? c2 : c1, back = pf2Front ? c1 : c2;
            int fp = pf2Front ? p2 : p1, bp = pf2Front ? p1 : p2;
            if (spr != 0 && pair < fp) {
                colour = spr;
            } else if (front != 0) {
                colour = front;
            } else if (spr != 0 && pair < bp) {
                colour = spr;
            } else if (back != 0) {
                colour = back;
            } else {
                colour = spr;
            }
        } else {
            int p1 = con2 & 7;
            colour = spr != 0 && (pair < p1 || single == 0) ? spr : single;
        }
        return argb(r(0x180 + 2 * colour));
    }
}
