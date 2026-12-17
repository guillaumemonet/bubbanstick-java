package bubba.game;

import bubba.world.Actor;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.entity.natives.NativeContext;

/**
 * The final boss of stage 5 (level file "6"): the object-script natives of its parts. The parts
 * are the objects whose addresses are kept at $10AEA, $10AEE, $10AF2, $10AF6, $10AFA (body
 * pieces) and $10AFE (the brain: its +$9D is the boss energy, beaten at $6C or below). $10AD6 =
 * the phase, $10ADA = the sequencer counter (0x14E9C clears it).
 * <p>
 * $12356 is the end of the game: $108E9 set, then 1000 frames of the recorded exit walk
 * ($BDA1 / $BDA2), after which the level ends and the ending starts.
 * <p>
 * The routines are plain Java methods: the object and the script position in, the next script
 * position out ({@link LevelRoutines}).
 */
final class Stage5Boss {

    private static final int P0 = 0x10aea, P1 = 0x10aee, P2 = 0x10af2, P3 = 0x10af6, P4 = 0x10afa,
            BRAIN = 0x10afe, PHASE = 0x10ad6;
    /** The sequencer counter. */
    private static final int SEQUENCER = 0x10ada;
    /** The boss energy (byte, in the brain). */
    private static final int ENERGY = 0x9d;
    /** The fields given a script: animation +$C, behaviour +$10. */
    private static final int ANIMATION = 0x0c, BEHAVIOUR = 0x10;

    private Stage5Boss() {
    }

    static void register(LevelRoutines r) {
        r.action(0x12356, (m, o) -> endOfGame(m));
        r.particle(0x12414, (m, p) -> { // x + random -8..7, no callback
            random(m);
            m.write16(p + 0x38, m.read16(p + 0x38) + (m.read32(RND) & 0xf) - 8);
            m.write32(p + 2, 0);
        });
        r.particle(0x124d2, (m, p) -> nearPart1(m, p, 0x1e));
        r.particle(0x124d6, (m, p) -> nearPart1(m, p, 7));
        r.action(0x1380e, (m, o) -> restoreSavedPosition(m));
        r.script(0x148e2, Stage5Boss::spawnRandom);
        r.action(0x14aba, Stage5Boss::newRandomFrame);
        r.action(0x14b44, (m, o) -> leap(m, o, 1));
        r.action(0x14b82, (m, o) -> leap(m, o, -1));
        r.action(0x14bda, (m, o) -> atPart1(m, o, -0xf5));
        r.action(0x14be0, (m, o) -> atPart1(m, o, 0x22));
        r.script(0x14c36, (c, o, next) -> { // on part 1 (left or right of it), or the script waits
            boolean left = (part(c.ram, P1).facing() & 0x80) != 0;
            if ((c.ram.read8(0x10ad4) & 0x80) == 0) {
                return left ? 0x14c2c : 0x14c22;
            }
            atPart1(c.ram, o, left ? -0xf5 : 0x22);
            return next;
        });
        r.action(0x14dbe, (m, o) -> { // at part 2's position
            o.x(part(m, P2).x());
            o.y(part(m, P2).y());
        });
        r.script(0x14e46, Stage5Boss::sequencer);
        r.action(0x1505a, (m, o) -> belowPart0(m, P4));
        for (int a : new int[]{0x15146, 0x15872, 0x15f88}) {
            r.action(a, (m, o) -> o.landed(brainBeaten(m) ? 0xff : 0));
        }
        for (int a : new int[]{0x161aa, 0x1635a}) {
            r.action(a, (m, o) -> o.var2Byte(brainBeaten(m) ? 0xff : 0));
        }
        r.action(0x16618, (m, o) -> o.varByte(brainBeaten(m) ? 0xff : 0));
        r.action(0x1529c, (m, o) -> m.write8(PHASE, o.landed()));
        r.action(0x15440, (m, o) -> { // y speed -(4 - n), n (+$44) counting up
            int n = o.varByte();
            o.varByte(n + 1);
            o.vy(-((4 - n) & 0xff) << 16);
        });
        r.action(0x154a2, (m, o) -> o.px(part(m, P4).px() + 6));
        r.script(0x154d0, (c, o, next) -> // parts 0-2 to part 3's x
                arrange(c.ram, o, next, P3, P0, P1, P2));
        r.script(0x154e4, (c, o, next) -> // parts 0 and 2-4 to part 1's x
                arrange(c.ram, o, next, P1, P0, P2, P3, P4));
        r.script(0x15506, (c, o, next) -> // parts 1-4 to part 0's x
                arrange(c.ram, o, next, P0, P1, P2, P3, P4));
        r.script(0x155ee, (c, o, next) -> hitSparks(c.ram, o, next));
        r.action(0x157c0, (m, o) -> o.var2Byte(part1LowAndFacing(part(m, P1)) ? 0xff : 0));
        r.action(0x15882, (m, o) -> o.vx(o.vx() >> 1));
        r.action(0x1588e, Stage5Boss::aimAtHero);
        r.script(0x1592c, Stage5Boss::slowFall);
        r.action(0x15948, (m, o) -> o.varLong(o.vy()));
        r.action(0x159ec, Stage5Boss::choosePhase);
        r.action(0x15b0c, (m, o) -> o.vx(o.vx() - (o.vx() >> 2)));
        r.action(0x15f98, (m, o) -> // +$64 = parts 1 and 2 face different ways
                o.landed(part(m, P1).facing() != part(m, P2).facing() ? 0xff : 0));
        r.action(0x15fae, (m, o) -> part(m, BRAIN).byteAt(ENERGY, 0x78));
        r.action(0x15fba, (m, o) -> {
            setScript(m, P4, ANIMATION, 0x15fcc);
            part(m, P4).animationCounters(0);
        });
        r.action(0x15fec, (m, o) -> o.var(o.py()));
        r.action(0x15ff4, (m, o) -> setY(o, o.var() << 16));
        r.action(0x15250, (m, o) -> setY(o, 0x14b0000));
        r.action(0x16786, (m, o) -> setY(o, 0x1770000));
        r.action(0x166d2, (m, o) -> {
            o.x(0x21a0000);
            o.lastX(0x21a0000);
        });
        r.action(0x16a9c, Stage5Boss::moveToStart);
        r.action(0x13e2a, (m, o) -> { // the held object +$44 released
            if (o.varLong() != 0) {
                m.actor(o.varLong()).kept(0);
            }
        });
        r.action(0x161de, (m, o) -> o.var2(drawRandomWord(m) & 1));
        r.action(0x16202, (m, o) -> o.var2(drawRandomWord(m) & 3));
        r.action(0x16460, (m, o) -> setScript(m, P4, ANIMATION, 0x1646e));
        r.action(0x16ab8, (m, o) -> o.facing(part(m, P1).facing()));
        r.action(0x16ad0, (m, o) -> { // the position kept
            m.write16(0x10ade, o.px());
            m.write16(0x10ae0, o.py());
        });
        r.action(0x16c34, (m, o) -> { // and given back
            o.px(m.read16(0x10ade));
            o.py(m.read16(0x10ae0));
        });
    }

    // ------------------------------------------------------------------ sequencer

    /**
     * $14E46: one step of the fight, by $10ADA (4 x its number): the scripts of the parts are
     * changed together, then $10ADA is back to 0 (nothing to do) or at the next step.
     */
    private static int sequencer(NativeContext c, Actor o, int next) {
        GameMemory m = c.ram;
        switch ((short) m.read16(SEQUENCER) >> 2) {
            case 0 -> {
            }
            case 1 -> { // $14EA4
                setScript(m, P0, ANIMATION, 0x14f82);
                setScript(m, P0, BEHAVIOUR, 0x14fd0);
                resetSequencer(m);
            }
            case 2 -> { // $14EBA: the parts gather on part 0 (x), 30 lower
                gatherOnPart0(m, o);
                belowPart0(m, P4);
            }
            case 3 -> { // $1507C
                setScript(m, P0, BEHAVIOUR, 0x150a0);
                setScript(m, P4, ANIMATION, 0x152a6);
                setScript(m, P4, BEHAVIOUR, 0x152b2);
                resetSequencer(m);
            }
            case 4 -> { // $1576C: part 4 follows part 0's y speed
                Actor part4 = part(m, P4);
                part4.y(part4.y() + part(m, P0).vy());
            }
            case 5 -> startScripts(m, 0x157e6, 0x158ca); // $1577E
            case 6 -> startScripts(m, 0x15974, 0x15a58); // $15950
            case 7 -> { // $15AD0
                setScript(m, P0, BEHAVIOUR, 0x15ae0);
                resetSequencer(m);
            }
            case 8 -> { // $15B18
                setScript(m, P3, BEHAVIOUR, 0x15b34);
                setScript(m, P4, BEHAVIOUR, 0x15b44);
                resetSequencer(m);
            }
            case 9 -> { // $15BE2
                setScript(m, P4, BEHAVIOUR, 0x15bf2);
                resetSequencer(m);
            }
            case 10 -> followPart4Y(m); // $15C74
            case 11 -> { // $15C92
                o.var2(0xffff);
                setScript(m, P0, BEHAVIOUR, 0x15cb4);
                setScript(m, P3, BEHAVIOUR, 0x16370);
                resetSequencer(m);
            }
            case 12 -> { // $1648A
                o.animation(0x154bc);
                setScript(m, P1, BEHAVIOUR, 0x164a8);
                o.byteAt(ENERGY, 0x78);
                resetSequencer(m);
            }
            case 13 -> belowPart0(m, P3); // $16628
            case 14 -> { // $162A0
                o.animation(0x15644);
                setScript(m, P2, BEHAVIOUR, 0x162b8);
                resetSequencer(m);
            }
            case 15 -> { // $166E2
                o.animation(0x154c6);
                setScript(m, P0, BEHAVIOUR, 0x16706);
                setScript(m, P3, BEHAVIOUR, 0x16796);
                resetSequencer(m);
            }
            case 16 -> { // $167F6
                o.var2(0);
                setScript(m, P0, BEHAVIOUR, 0x16816);
                setScript(m, P3, BEHAVIOUR, 0x16a22);
                resetSequencer(m);
            }
            case 17 -> { // $16C42: every part stops
                stopAllParts(m, o);
                return 0x16c70;
            }
            case 18 -> belowPart0(m, P4); // $1505A
            default -> throw new IllegalStateException("boss sequence " + m.read16(SEQUENCER));
        }
        return next;
    }

    /** The generator of $148E2 / $161DE / $16202, as four words; returns the first. */
    private static int drawRandomWord(GameMemory g) {
        int d0 = g.read16(RND), d1 = g.read16(RND + 2), d2 = g.read16(RND + 4), d3 = g.read16(RND + 6);
        d1 ^= d0;
        d2 ^= d1;
        d3 = rorw(d3 ^ d2);
        d0 ^= d3;
        g.write16(RND, d0);
        g.write16(RND + 2, d1 - d3);
        g.write16(RND + 4, d2 + d0);
        g.write16(RND + 6, d3);
        return d0;
    }

    // ------------------------------------------------------------------ helpers

    /** The part whose address is kept at {@code ptr}. */
    private static Actor part(GameMemory g, int ptr) {
        return g.actor(g.read32(ptr));
    }

    /** The part at {@code ptr}: its script field {@code off} = script. */
    private static void setScript(GameMemory g, int ptr, int off, int script) {
        part(g, ptr).longAt(off, script);
    }

    /** 0x14E9C. */
    private static void resetSequencer(GameMemory g) {
        g.write16(SEQUENCER, 0);
    }

    /** Part 0's script +$10 and part 4's, their +$4E / +$4C cleared, the sequencer reset. */
    private static void startScripts(GameMemory g, int part0Script, int part4Script) {
        setScript(g, P0, BEHAVIOUR, part0Script);
        setScript(g, P4, BEHAVIOUR, part4Script);
        part(g, P4).step(0);
        part(g, P4).loop(0);
        resetSequencer(g);
    }

    /** x (16.16) at +2, the move in the x speed +$28. */
    private static void moveX(Actor obj, int x) {
        obj.vx(x - obj.x());
        obj.x(x);
    }

    /** y (16.16) at +6, the move in the y speed +$2C. */
    private static void moveY(Actor obj, int y) {
        obj.vy(y - obj.y());
        obj.y(y);
    }

    /** $16A9C: x = $219, the start x +$20 too, the x speed +$28 = old x - x (the move reversed). */
    private static void moveToStart(GameMemory g, Actor obj) {
        int x = 0x2190000;
        obj.vx(obj.x() - x);
        obj.x(x);
        obj.lastX(x);
    }

    /** y and the start y +$24. */
    private static void setY(Actor obj, int y) {
        obj.y(y);
        obj.lastY(y);
    }

    /** {@code divs.w}: the quotient, a signed word. */
    private static int divs(int dividend, int divisor) {
        return (short) (dividend / divisor);
    }

    // ------------------------------------------------------------------ routines

    /** $12356. */
    private static void endOfGame(GameMemory g) {
        g.write8(0x108e9, 0xff);
        g.write8(0xbda1, 0);
        g.write16(0xbda2, 1000);
    }

    /** $1380E: $10A60 = $40, $10A62 = the word $12D58, $1089C = the long $12D5A. */
    private static void restoreSavedPosition(GameMemory g) {
        g.write16(0x10a60, 0x40);
        g.write16(0x10a62, g.read16(0x12d58));
        g.write32(0x1089c, g.read32(0x12d5a));
    }

    /** $148E2: one time in 5, a new object $9A-$9D (in turn), the script waiting at $14930. */
    private static int spawnRandom(NativeContext c, Actor obj, int next) {
        if (drawRandomWord(c.ram) >= 0x3333) {
            return next;
        }
        int slot = obj.var2();
        obj.var2((short) (slot + 1) >= 4 ? 0 : slot + 1);
        c.spawn(obj, 0x9a + slot);
        obj.animationReturn(next);
        return 0x14930;
    }

    /** $14ABA: +$44 = a random frame 2, 4 or 6 other than the current one, +$A its image. */
    private static void newRandomFrame(GameMemory g, Actor obj) {
        random(g);
        int current = obj.var();
        int frame = g.read32(RND) & 6;
        while (frame == 0 || frame == current) {
            frame = (frame - 6) & 6;
        }
        obj.var(frame);
        obj.sprite(frame + 0x104);
    }

    /** $14B44 / $14B82: random speed, x 5 to 8.75 (to the left when side < 0), y up 4 to 5.9. */
    private static void leap(GameMemory g, Actor obj, int side) {
        obj.vx(side * ((random(g) & 0x3c000) + 0x50000));
        obj.vy(-((g.read32(RND) & 0x1f000) + 0x40000));
    }

    /**
     * $124D2 / $124D6: the particle at part 1's position + (dx, -18); unless $10AD4 is negative
     * it is then released: +$40 = 0, motion $16DB4, no callback.
     */
    private static void nearPart1(GameMemory g, int p, int dx) {
        Actor part1 = part(g, P1);
        g.write16(p + 0x38, part1.px() + dx);
        g.write16(p + 0x3c, part1.py() - 18);
        if ((g.read8(0x10ad4) & 0x80) == 0) {
            g.write16(p + 0x40, 0);
            g.write32(p + 0x14, 0x16db4);
            g.write32(p + 2, 0);
        }
    }

    /** $14BDA / $14BE0: the object at part 1's position + (dx, -18). */
    private static void atPart1(GameMemory g, Actor obj, int dx) {
        Actor part1 = part(g, P1);
        obj.px(part1.px() + dx);
        obj.py(part1.py() - 18);
    }

    /**
     * $14EBA: the object's script $154B2, the sequencer at $48, part 0 given the scripts
     * $14F2E / $14F6E, parts 1-4 on part 0's x, 30 lower, with the frames of $14F12 and the
     * script $14F1A.
     */
    private static void gatherOnPart0(GameMemory g, Actor obj) {
        obj.animation(0x154b2);
        g.write16(SEQUENCER, 0x48);
        Actor part0 = g.actor(g.read32(P0));
        part0.animation(0x14f2e);
        part0.behaviour(0x14f6e);
        int x = part0.px();
        for (int i = 0; i < 4; i++) {
            Actor part = g.actor(g.read32(P1 + 4 * i));
            part.sprite(g.read16(0x14f12 + 2 * i));
            part.px(x);
            part.py(part.py() + 0x1e);
            part.behaviour(0x14f1a);
        }
    }

    /** $1505A / $16628: the part at {@code ptr} 32 lines below part 0. */
    private static void belowPart0(GameMemory g, int ptr) {
        moveY(part(g, ptr), part(g, P0).y() + 0x200000);
    }

    /** $15146...: the brain's energy is $6C or below. */
    private static boolean brainBeaten(GameMemory g) {
        return (byte) part(g, BRAIN).byteAt(ENERGY) <= 0x6c;
    }

    /** $154D0 / $154E4 / $15506: {@code parts} to the x of the part {@code on}, the column, then $155EE. */
    private static int arrange(GameMemory g, Actor obj, int next, int on, int... parts) {
        int x = part(g, on).x();
        for (int ptr : parts) {
            moveX(part(g, ptr), x);
        }
        stackParts(g, obj);
        return hitSparks(g, obj, next);
    }

    /**
     * $15514: the column below part 0: part 1 30 lower, a reference part (by the mode +$46: 0 =
     * part 3 at most $7F below part 1; > 0 = part 4 at most $54 below; < 0 = part 3 at most
     * $38 below) pulled up if too far, part 2 (and part 3, or part 4 under part 3 in mode < 0)
     * spread evenly between; the object on part 0, its +$1A = the last y - part 0's - its +$16.
     */
    private static void stackParts(GameMemory g, Actor obj) {
        Actor part0 = part(g, P0), part1 = part(g, P1), part3 = part(g, P3), part4 = part(g, P4);
        moveY(part1, part0.y() + 0x1e0000);
        int mode = (short) obj.var2();
        int maxGap = mode == 0 ? 0x7f0000 : mode > 0 ? 0x540000 : 0x380000;
        Actor ref = mode > 0 ? part4 : part3;
        int top = part1.y();
        int gap = ref.y() - top;
        if (gap > maxGap) {
            ref.y(ref.y() - (gap - maxGap));
            gap = maxGap;
        }
        int step = divs((short) (gap >> 8), mode > 0 ? 3 : 2) << 8;
        moveY(part(g, P2), top + step);
        if (mode < 0) {
            moveY(part4, part3.y() + 0x180000);
        } else {
            moveY(part3, top + 2 * step);
        }
        obj.px(part0.px());
        obj.py(part0.py());
        obj.boxHeight(ref.py() - part0.py() - obj.boxY());
    }

    /** $155EE: in state 7, the script waits at $1563C; sparks $AF and $B0 at the hit point $12D5E. */
    private static int hitSparks(GameMemory g, Actor obj, int next) {
        if (obj.timer() != 7) {
            return next;
        }
        obj.animationReturn(next);
        if (g.read32(0x12d5e) != 0) {
            int x = obj.px(), y = obj.py();
            obj.px(g.read16(0x12d5e));
            obj.py(g.read16(0x12d60));
            g.write32(0x12d5e, 0);
            ObjectLoop.effect(g, obj, 0xaf);
            ObjectLoop.effect(g, obj, 0xb0);
            obj.py(y);
            obj.px(x);
        }
        return 0x1563c;
    }

    /** $157C0: part 1 is low (+$86 below -$16) exactly when it faces right (+$30 positive). */
    private static boolean part1LowAndFacing(Actor part1) {
        boolean low = (short) part1.dx() < -0x16;
        boolean left = (part1.facing() & 0x80) != 0;
        return left == low;
    }

    /** $1588E: x speed towards Bubba's x (kept within $1B0..$2B0), over 24 steps. */
    private static void aimAtHero(GameMemory g, Actor obj) {
        int x = Math.max(0x1b0, Math.min(0x2b0, (short) g.bubba.px()));
        int target = x << 16 | g.bubba.x() & 0xffff;
        int distance = target - obj.x() - 0x160000;
        obj.vx(divs((short) (distance >> 12), 24) << 12);
    }

    /** $1592C: +$44 halved; once at -1.0 or less it is the y speed and the script $15902. */
    private static int slowFall(NativeContext c, Actor obj, int next) {
        int v = obj.varLong() >> 1;
        obj.varLong(v);
        if (v > -0x10000) {
            return next;
        }
        obj.vy(v);
        return 0x15902;
    }

    /** $159EC: the phase: 3 when the brain is beaten, 2 when the object is in one of the x ranges. */
    private static void choosePhase(GameMemory g, Actor obj) {
        if (brainBeaten(g)) {
            g.write8(PHASE, 3);
        } else if (inXRange(g, obj.px())) {
            g.write8(PHASE, 2);
        }
    }

    /** $15A28: three x ranges (long = min word, max word). */
    private static final int X_RANGES = 0x15a28;

    /** $159EC: x is in one of the ranges $15A28. */
    private static boolean inXRange(GameMemory g, int x) {
        for (int i = 0; i < 3; i++) {
            int range = X_RANGES + 4 * i;
            if ((short) g.read16(range) <= (short) x && (short) x <= (short) g.read16(range + 2)) {
                return true;
            }
        }
        return false;
    }

    /** $15C74: parts 0-2 move by part 4's y speed. */
    private static void followPart4Y(GameMemory g) {
        int speed = part(g, P4).vy();
        for (int ptr : new int[]{P0, P1, P2}) {
            Actor part = part(g, ptr);
            part.vy(speed);
            part.y(part.y() + speed);
        }
    }

    /** $16C42: no script for the object, every part to the script $16C64, no +$10. */
    private static void stopAllParts(GameMemory g, Actor obj) {
        obj.animation(0);
        for (int i = 0; i < 5; i++) {
            Actor part = g.actor(g.read32(P0 + 4 * i));
            part.animation(0x16c64);
            part.behaviour(0);
        }
    }
}
