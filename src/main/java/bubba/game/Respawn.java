package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * Bubba back at the check point and the level's objects reloaded, exact ports:
 * <ul>
 *   <li>0xCAEA: hero, camera and status reset at the check point ($108EE / $108F2), level init
 *       routine of the set (offset table $10B16), then 0x102C4;</li>
 *   <li>0x102C4: trigger list $178C8.. rebuilt from the records at (L_082AA) (sentinels before
 *       and after), object pools cleared, 0x10354, 0x103AA, 0x10268;</li>
 *   <li>0x10354: every active / big object into the kill list $17782, then 0xDCB6;</li>
 *   <li>0x103AA: triggers of types $B-$C and above $14 re-armed (bit 15 cleared);</li>
 *   <li>0x10268 and 0x10184 / 0x101BC / 0x101F4 / 0x1022E: the window cursors $17CD0 /
 *       $17CD4 over the trigger list, along y ($178C6 = 0) or x, then activation (0xFEAA).</li>
 * </ul>
 */
final class Respawn {

    private static final int HERO = 0x10910;
    private static final int TRIGGERS = 0x178c8;
    private static final int CURSOR_LOW = 0x17cd0, CURSOR_HIGH = 0x17cd4;

    private Respawn() {
    }

    /**
     * A hook: the routine then registers as garbage in the scramble check (no caller reads what
     * the original leaves in them).
     */
    private static void add(Map<Integer, Ports.Port> ports, int addr, M68k.Hook h) {
        ports.put(addr, c -> {
            h.run(c);
            Calls.scramble(c);
        });
    }

    static void register(Map<Integer, Ports.Port> ports) {
        add(ports, 0xcaea, Respawn::checkPoint);
        add(ports, 0x102c4, Respawn::loadObjects);
        add(ports, 0x10354, Respawn::killAll);
        add(ports, 0x103aa, c -> rearm(c.mem));
        add(ports, 0x10268, Respawn::window);
        add(ports, 0x10184, c -> forward(c.mem, 0x108ce, 4, 0x160));
        add(ports, 0x101bc, c -> forward(c.mem, 0x108ca, 2, 0x1a0));
        add(ports, 0x101f4, c -> backward(c.mem, 0x108ce, 4, 0x160));
        add(ports, 0x1022e, c -> backward(c.mem, 0x108ca, 2, 0x1a0));
    }

    // ------------------------------------------------------------------ 0xCAEA

    /** 0xCAEA: Bubba, the camera and the status back at the check point, objects reloaded. */
    static void checkPoint(M68k c) {
        GameMemory m = c.mem;
        int h = HERO;
        int dx = m.read32(0x108ee) - m.read32(h + 2);
        m.write32(h + 2, m.read32(h + 2) + dx);
        m.write32(0xcada, m.read32(h + 2));
        m.write32(0x108ca, m.read32(0x108ca) + dx);
        int camX = m.read16(0x108ca);
        m.write16(0x108c6, camX);
        m.write16(0x828a, camX >>> 4);
        int y = m.read32(0x108f2);
        m.write32(h + 6, y);
        m.write32(0xcade, y);
        int camY = y - 0x900000;
        m.write32(0x108ce, camY);
        m.write16(0x108c8, camY >>> 16);
        m.write16(0x828c, (camY >>> 16 & 0xffff) >>> 4);
        m.write32(0x828e, 0);
        m.write16(0x8292, 0);
        m.write32(0x8264, 0);
        m.write32(0x108d2, 0);
        m.write32(0x108d6, 0);
        m.write16(0x51bc, 0);
        m.write16(h + 0x14, 0xfff0);
        m.write16(h + 0x16, 0xffc0);
        m.write16(h + 0x18, 0x20);
        m.write16(h + 0x1a, 0x40);
        m.write32(h + 0x60, 0x10000);
        m.write32(h + 0x2c, m.read32(h + 0x60));
        m.write32(h + 0x5c, 0xe400);
        m.write16(h + 0x3a, 0);
        m.write32(h + 0x28, 0);
        m.write8(h + 0x72, 0xff);
        m.write8(h + 0x74, 0);
        m.write8(h + 0x56, 0xff);
        m.write16(h + 0xfa, 0);
        m.write16(h + 0x68, 0);
        m.write8(0x8e26, 0xff);
        m.write8(0x8e2a, 0xff);
        m.write32(0x10ac6, 0xffff0000);
        m.write16(0x10ac0, 0x1d00);
        m.write16(0x10a42, m.read16(0x10b14));
        m.write16(0x10a54, m.read16(0x108f8));
        m.write32(0x10a58, m.read32(0x10a50) != m.read32(0x10a54) ? 0x80000 : 0);
        for (int i = 0; i < 14; i++) { // $10AD2-$10B09
            m.write32(0x10ad2 + 4 * i, 0);
        }
        m.write32(0x1090a, 0);
        m.write16(0x1090e, 0);
        m.write8(0x1112e, 0);
        m.write8(0x1112f, 0);
        m.write8(0x10a67, 0);
        m.write16(0x10abe, 0);
        Calls.plain(c, 0x10b16 + (short) m.read16(0x10b16)); // the level's own init
        if ((m.read8(0x8276) & 0x80) != 0 && m.read8(0x8279) == 0) {
            m.write8(0x108e2, 0xff);
            m.write8(0x108e3, 0xec);
            m.write16(0xcc7c + 0x4c, 0);
            m.write32(0x5a72, 0xcc7c);
        }
        m.write8(0x8279, 0);
        m.write8(0x11139, 0xff);
        loadObjects(c);
    }

    // ------------------------------------------------------------------ 0x102C4

    /**
     * 0x102C4: the trigger list $178C8 rebuilt from the records at (L_082AA): pointers to every
     * record, a sentinel record before (y $8000) and one after ($7FFF), then the objects cleared.
     */
    static void loadObjects(M68k c) {
        GameMemory m = c.mem;
        int rec = m.read32(0x82aa) - 8; // the sentinel before: 0, $8000, $8000, 0
        m.write16(rec, 0);
        m.write16(rec + 2, 0x8000);
        m.write16(rec + 4, 0x8000);
        m.write16(rec + 6, 0);
        int list = TRIGGERS;
        m.write32(list, rec);
        list += 4;
        rec += 8;
        while (true) {
            m.write32(list, rec);
            list += 4;
            if (m.read16(rec) == 0) {
                rec += 2;
                break;
            }
            int extra = (m.read8(rec + 6) & 3) * 10; // 0-3 parameter words of 5 words
            rec = rec + 8 + (short) extra;
        }
        m.write16(rec, 0x7fff);
        m.write16(rec + 2, 0x7fff);
        m.write16(rec + 4, 0);
        killAll(c);
        for (int i = 0; i < 32; i++) {
            m.write16(0x17ed8 + i * 0xba, 0);
        }
        for (int i = 0; i < 16; i++) {
            m.write16(0x1a0ba + i * 0xba, 0);
        }
        for (int i = 0; i < 40; i++) {
            m.write16(0x1961a + i * 0x44, 0);
        }
        m.write8(0x19618, 0xff);
        m.write8(0x1ac5a, 0xff);
        rearm(m);
        window(c);
    }

    /** 0x10354: every active object ($17514) and big object ($17596) into the kill list $17782. */
    static void killAll(M68k c) {
        GameMemory m = c.mem;
        m.write16(0x17782, 0);
        m.write16(0x17844, 0);
        int active = m.read16(0x17514), big = m.read16(0x17596);
        m.write16(0x17782, (active + big) & 0xffff);
        int dst = 0x17784;
        for (int i = 0; i < active; i++, dst += 4) {
            m.write32(dst, m.read32(0x17516 + 4 * i));
        }
        for (int i = 0; i < big; i++, dst += 4) {
            m.write32(dst, m.read32(0x17598 + 4 * i));
        }
        ObjectLife.endOfFrame(c); // 0xDCB6
        m.write16(0x17514, 0);
        m.write16(0x17596, 0);
        m.write16(0x175d8, 0);
        m.write16(0x1767a, 0);
        m.write16(0x176c0, 0);
    }

    /** 0x103AA: triggers of types $B-$C and above $14 re-armed (bit 15 cleared). */
    static void rearm(GameMemory m) {
        if (m.read8(0x11139) == 0) {
            return;
        }
        for (int p = TRIGGERS + 4; ; p += 4) {
            int rec = m.read32(p);
            int type = m.read16(rec);
            if (type == 0) {
                return;
            }
            type &= 0x7fff;
            if (type == 0xb || type == 0xc || type > 0x14) {
                m.write8(rec, m.read8(rec) & 0x7f);
            }
        }
    }

    /** 0x10268: the window cursors over the trigger list, then activation (0xFEAA). */
    static void window(M68k c) {
        GameMemory m = c.mem;
        m.write32(CURSOR_LOW, TRIGGERS + 4);
        m.write32(CURSOR_HIGH, TRIGGERS + 4);
        boolean vertical = m.read16(0x178c6) == 0;
        if (vertical) {
            forward(m, 0x108ce, 4, 0x160);
        } else {
            forward(m, 0x108ca, 2, 0x1a0);
        }
        m.write32(CURSOR_HIGH, m.read32(CURSOR_LOW) - 4);
        int flag = vertical ? 0x8266 : 0x8264;
        m.write16(flag, 1);
        ObjectLife.activate(c);   // 0xFEAA
        m.write16(flag, 0);
    }

    /** 0x10184 / 0x101BC: cursors moved forward to camera - $40 and camera + span. */
    static void forward(GameMemory m, int cam, int field, int span) {
        short low = (short) (m.read16(cam) - 0x40);
        m.write32(CURSOR_LOW, skipForward(m, m.read32(CURSOR_LOW), low, field) - 4);
        m.write32(CURSOR_HIGH, skipForward(m, m.read32(CURSOR_HIGH), (short) (low + span), field) - 8);
    }

    /** The cursor after the first record whose coordinate is above {@code limit}. */
    private static int skipForward(GameMemory m, int p, short limit, int field) {
        int rec;
        do {
            rec = m.read32(p);
            p += 4;
        } while (limit >= (short) m.read16(rec + field));
        return p;
    }

    /** 0x101F4 / 0x1022E: the same, backwards. */
    static void backward(GameMemory m, int cam, int field, int span) {
        short low = (short) (m.read16(cam) - 0x40);
        m.write32(CURSOR_LOW, skipBackward(m, m.read32(CURSOR_LOW), low, field) + 4);
        m.write32(CURSOR_HIGH, skipBackward(m, m.read32(CURSOR_HIGH), (short) (low + span), field));
    }

    /** The cursor on the last record (going back) whose coordinate is below {@code limit}. */
    private static int skipBackward(GameMemory m, int p, short limit, int field) {
        p += 4;
        do {
            p -= 4;
        } while (limit <= (short) m.read16(m.read32(p) + field));
        return p;
    }
}
