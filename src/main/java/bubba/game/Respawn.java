package bubba.game;

import bubba.cpu.GameMemory;
import bubba.world.Actor;
import bubba.world.Actors;
import bubba.world.Particle;
import bubba.world.Triggers;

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
        Triggers triggers = m.triggers;
        int count = 0;
        triggers.record(count++, rec);
        rec += 8;
        while (true) {
            triggers.record(count++, rec);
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
        for (int i = 0; i < Actors.PARTICLE_COUNT; i++) {
            m.particle(Actors.PARTICLES + i * Particle.SIZE).state(0);
        }
        m.write8(0x19618, 0xff); // ends of the two pools of objects
        m.write8(0x1ac5a, 0xff);
        rearm(m);
        window(m);
    }

    /** 0x10354: every small and big object into the list of those to remove. */
    static void killAll(GameMemory m) {
        m.removedObjects.count(0);
        m.newObjects.count(0);
        int active = m.objects.count(), big = m.bigObjects.count();
        m.removedObjects.count(active + big);
        for (int i = 0; i < active; i++) {
            m.removedObjects.slot(i, m.objects.slot(i));
        }
        for (int i = 0; i < big; i++) {
            m.removedObjects.slot(active + i, m.bigObjects.slot(i));
        }
        ObjectLife.endOfFrame(m); // 0xDCB6
        m.objects.count(0);
        m.bigObjects.count(0);
        m.particles.count(0);
        m.solidObjects.count(0);
        m.contactObjects.count(0);
    }

    /** 0x103AA: triggers of types $B-$C and above $14 re-armed (bit 15 cleared). */
    static void rearm(GameMemory m) {
        if (m.contacts.reload() == 0) {
            return;
        }
        for (int i = 1; ; i++) {
            int rec = m.triggers.record(i);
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
        m.triggers.low(1);
        m.triggers.high(1);
        boolean vertical = m.triggers.byX() == 0;
        forward(m, !vertical);
        m.triggers.high(m.triggers.low() - 1);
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

    /** 0x101BC (by x) / 0x10184 (by y): the window moved forward, from camera - $40 on. */
    static void forward(GameMemory m, boolean byX) {
        short low = (short) ((byX ? m.camera.px() : m.camera.py()) - 0x40);
        m.triggers.low(firstAfter(m, m.triggers.low(), low, byX));
        m.triggers.high(firstAfter(m, m.triggers.high(), (short) (low + (byX ? 0x1a0 : 0x160)), byX) - 1);
    }

    /** The first record from {@code i} on whose coordinate is above {@code limit}. */
    private static int firstAfter(GameMemory m, int i, short limit, boolean byX) {
        while (limit >= coordinate(m, i, byX)) {
            i++;
        }
        return i;
    }

    /** 0x1022E / 0x101F4: the same, backwards. */
    static void backward(GameMemory m, boolean byX) {
        short low = (short) ((byX ? m.camera.px() : m.camera.py()) - 0x40);
        m.triggers.low(lastBefore(m, m.triggers.low(), low, byX) + 1);
        m.triggers.high(lastBefore(m, m.triggers.high(), (short) (low + (byX ? 0x1a0 : 0x160)), byX));
    }

    /** The last record up to {@code i} whose coordinate is below {@code limit}. */
    private static int lastBefore(GameMemory m, int i, short limit, boolean byX) {
        while (limit <= coordinate(m, i, byX)) {
            i--;
        }
        return i;
    }

    /** x or y of a record, signed. */
    private static int coordinate(GameMemory m, int i, boolean byX) {
        return (short) m.read16(m.triggers.record(i) + (byX ? 2 : 4));
    }
}
