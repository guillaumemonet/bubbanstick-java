package bubba.game;

import bubba.cpu.GameMemory;
import bubba.world.Actor;
import bubba.world.Actors;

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

    private static final int TRIGGERS = 0x178c8;
    private static final int CURSOR_LOW = 0x17cd0, CURSOR_HIGH = 0x17cd4;

    private Respawn() {
    }

    // ------------------------------------------------------------------ 0xCAEA

    /** 0xCAEA: Bubba, the camera and the status back at the check point, objects reloaded. */
    static void checkPoint(GameMemory m) {
        bubba.world.Bubba h = m.bubba;
        int dx = m.checkPoint.x() - h.x();
        h.x(h.x() + dx);
        m.motion.lastX(h.x());
        m.camera.x(m.camera.x() + dx);
        int camX = m.camera.px();
        m.camera.lastPx(camX);
        m.screen.column(camX >>> 4);
        int y = m.checkPoint.y();
        h.y(y);
        m.motion.lastY(y);
        int camY = y - 0x900000;
        m.camera.y(camY);
        m.camera.lastPy(camY >>> 16);
        m.screen.row((camY >>> 16 & 0xffff) >>> 4);
        m.screen.fineBoth(0);
        m.screen.fineY(0);
        m.screen.scroll(0);
        m.camera.vx(0);
        m.camera.dyLong(0);
        m.write16(0x51bc, 0);
        h.boxX(0xfff0);
        h.boxY(0xffc0);
        h.boxWidth(0x20);
        h.boxHeight(0x40);
        h.climbSpeed(0x10000);
        h.vy(h.climbSpeed());
        h.gravity(0xe400);
        h.timer(0);
        h.vx(0);
        h.onGround(0xff);
        h.slowed(0);
        h.holdsStix(0xff);
        m.stix.flags(0);
        h.lastContacts(0);
        m.write8(0x8e26, 0xff);
        m.write8(0x8e2a, 0xff);
        m.status.faceShownLong(0xffff0000);
        m.status.air(0x1d00);
        m.level.section(m.clock.section());
        m.level.waterGoalPy(m.checkPoint.waterLevel());
        m.level.waterSpeed(m.level.water() != m.level.waterGoal() ? 0x80000 : 0);
        m.script.clear();
        m.cameraLimits.shake(0);
        m.cameraLimits.bubbaY(0);
        m.contacts.guardActive(0);
        m.contacts.caught(0);
        m.level.push(0);
        m.status.airDelay(0);
        m.levelCode.start(0x10b16 + (short) m.read16(0x10b16)); // the level's own init
        if ((m.screen.music() & 0x80) != 0 && m.screen.musicKept() == 0) {
            m.levelEnd.musicFade(0xff);
            m.levelEnd.musicStep(0xec);
            m.write16(0xcc7c + 0x4c, 0);
            m.write32(0x5a72, 0xcc7c);
        }
        m.screen.musicKept(0);
        m.contacts.reload(0xff);
        loadObjects(m);
    }

    // ------------------------------------------------------------------ 0x102C4

    /**
     * 0x102C4: the trigger list $178C8 rebuilt from the records at (L_082AA): pointers to every
     * record, a sentinel record before (y $8000) and one after ($7FFF), then the objects cleared.
     */
    static void loadObjects(GameMemory m) {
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
        killAll(m);
        for (int i = 0; i < Actors.SMALL_COUNT; i++) {
            m.actor(Actors.SMALL + i * Actor.SIZE).state(0);
        }
        for (int i = 0; i < Actors.BIG_COUNT; i++) {
            m.actor(Actors.BIG + i * Actor.SIZE).state(0);
        }
        for (int i = 0; i < 40; i++) {
            m.write16(0x1961a + i * 0x44, 0);
        }
        m.write8(0x19618, 0xff);
        m.write8(0x1ac5a, 0xff);
        rearm(m);
        window(m);
    }

    /** 0x10354: every active object ($17514) and big object ($17596) into the kill list $17782. */
    static void killAll(GameMemory m) {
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
        ObjectLife.endOfFrame(m); // 0xDCB6
        m.write16(0x17514, 0);
        m.write16(0x17596, 0);
        m.write16(0x175d8, 0);
        m.write16(0x1767a, 0);
        m.write16(0x176c0, 0);
    }

    /** 0x103AA: triggers of types $B-$C and above $14 re-armed (bit 15 cleared). */
    static void rearm(GameMemory m) {
        if (m.contacts.reload() == 0) {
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
    static void window(GameMemory m) {
        m.write32(CURSOR_LOW, TRIGGERS + 4);
        m.write32(CURSOR_HIGH, TRIGGERS + 4);
        boolean vertical = m.read16(0x178c6) == 0;
        if (vertical) {
            forward(m, m.camera.py(), 4, 0x160);
        } else {
            forward(m, m.camera.px(), 2, 0x1a0);
        }
        m.write32(CURSOR_HIGH, m.read32(CURSOR_LOW) - 4);
        if (vertical) {
            m.screen.scrollY(1);
        } else {
            m.screen.scrollX(1);
        }
        ObjectLife.activate(m);   // 0xFEAA
        if (vertical) {
            m.screen.scrollY(0);
        } else {
            m.screen.scrollX(0);
        }
    }

    /** 0x10184 / 0x101BC: cursors moved forward to camera - $40 and camera + span. */
    static void forward(GameMemory m, int cam, int field, int span) {
        short low = (short) (cam - 0x40);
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
        short low = (short) (cam - 0x40);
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
