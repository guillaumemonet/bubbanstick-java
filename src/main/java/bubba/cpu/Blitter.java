package bubba.cpu;

/**
 * Amiga blitter (OCS, copy and area-fill modes; no line mode), run at once when BLTSIZE is
 * written. Plugged into {@link GameMemory} only for the screens whose original code blits
 * straight to the hardware (the map between stages); the levels' blits are done in Java.
 */
public final class Blitter {

    /** Dev: -Dbubba.blitLog=true prints every blit. */
    private static final boolean LOG = Boolean.getBoolean("bubba.blitLog");
    private final GameMemory m;
    /** Custom registers $DFF000-$DFF1FF (bytes, as written). */
    private final byte[] regs = new byte[0x200];

    Blitter(GameMemory m) {
        this.m = m;
    }

    private int w(int off) {
        return ((regs[off] & 0xff) << 8) | (regs[off + 1] & 0xff);
    }

    private int l(int off) {
        return (w(off) << 16 | w(off + 2)) & 0x1ffffe;
    }

    private void setL(int off, int v) {
        regs[off] = (byte) (v >> 24);
        regs[off + 1] = (byte) (v >> 16);
        regs[off + 2] = (byte) (v >> 8);
        regs[off + 3] = (byte) v;
    }

    void write8(int off, int v) {
        regs[off] = (byte) v;
        if (off == 0x59) {
            blit();
        }
    }

    int read8(int off) {
        return 0; // DMACONR: never busy
    }

    private void blit() {
        int con0 = w(0x40), con1 = w(0x42);
        if ((con1 & 1) != 0) {
            return; // line mode: not used by these screens
        }
        int size = w(0x58);
        int height = size >> 6 == 0 ? 1024 : size >> 6, width = (size & 0x3f) == 0 ? 64 : size & 0x3f;
        boolean useA = (con0 & 0x800) != 0, useB = (con0 & 0x400) != 0, useC = (con0 & 0x200) != 0, useD = (con0 & 0x100) != 0;
        int minterm = con0 & 0xff, ash = con0 >>> 12, bsh = con1 >>> 12;
        boolean desc = (con1 & 2) != 0;
        int fill = con1 & 0x18;
        int step = desc ? -2 : 2;
        int apt = l(0x50), bpt = l(0x4c), cpt = l(0x48), dpt = l(0x54);
        int amod = (short) w(0x64), bmod = (short) w(0x62), cmod = (short) w(0x60), dmod = (short) w(0x66);
        if (desc) {
            amod = -amod;
            bmod = -bmod;
            cmod = -cmod;
            dmod = -dmod;
        }
        if (LOG) {
            System.out.printf("blit con %04X %04X size %dx%d A %05X D %05X mod %d/%d frame %d%n", con0, con1, width, height,
                    apt, dpt, amod, dmod, GameMemory.frame);
        }
        int afwm = w(0x44), alwm = w(0x46);
        int adat = w(0x74), bdat = w(0x72), cdat = w(0x70);
        int prevA = 0, prevB = 0;
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int a = adat;
                if (useA) {
                    a = m.read16(apt);
                    apt += step;
                }
                if (x == 0) {
                    a &= afwm;
                }
                if (x == width - 1) {
                    a &= alwm;
                }
                int b = bdat;
                if (useB) {
                    b = m.read16(bpt);
                    bpt += step;
                }
                int c = cdat;
                if (useC) {
                    c = m.read16(cpt);
                    cpt += step;
                }
                int as, bs;
                if (desc) {
                    as = (a << ash | prevA >>> (16 - ash)) & 0xffff;
                    bs = (b << bsh | prevB >>> (16 - bsh)) & 0xffff;
                } else {
                    as = ((prevA << 16 | a) >>> ash) & 0xffff;
                    bs = ((prevB << 16 | b) >>> bsh) & 0xffff;
                }
                if (ash == 0) {
                    as = a;
                }
                if (bsh == 0) {
                    bs = b;
                }
                prevA = a;
                prevB = b;
                int d = 0;
                if ((minterm & 0x80) != 0) d |= as & bs & c;
                if ((minterm & 0x40) != 0) d |= as & bs & ~c;
                if ((minterm & 0x20) != 0) d |= as & ~bs & c;
                if ((minterm & 0x10) != 0) d |= as & ~bs & ~c;
                if ((minterm & 0x08) != 0) d |= ~as & bs & c;
                if ((minterm & 0x04) != 0) d |= ~as & bs & ~c;
                if ((minterm & 0x02) != 0) d |= ~as & ~bs & c;
                if ((minterm & 0x01) != 0) d |= ~as & ~bs & ~c;
                row[x] = d & 0xffff;
            }
            if (fill != 0) { // area fill, right to left (descending mode)
                int carry = (con1 & 4) != 0 ? 1 : 0;
                for (int x = 0; x < width; x++) {
                    int d = row[x], o = 0;
                    for (int bit = 0; bit < 16; bit++) {
                        int v = d >> bit & 1;
                        int out = (fill & 0x10) != 0 ? carry ^ v : carry | v;
                        carry ^= v;
                        o |= out << bit;
                    }
                    row[x] = o;
                }
            }
            for (int x = 0; x < width; x++) {
                if (useD) {
                    m.write16(dpt, row[x]);
                    dpt += step;
                }
            }
            if (useA) apt += amod;
            if (useB) bpt += bmod;
            if (useC) cpt += cmod;
            if (useD) dpt += dmod;
        }
        setL(0x50, apt);
        setL(0x4c, bpt);
        setL(0x48, cpt);
        setL(0x54, dpt);
    }
}
