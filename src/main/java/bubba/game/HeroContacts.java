package bubba.game;

import bubba.world.Actor;
import bubba.world.Bubba;

import bubba.cpu.GameMemory;

/**
 * Contacts between Bubba and the objects, exact ports:
 * <ul>
 *   <li>0xF5F6: Bubba's box against the objects of list $176C0. Bonus objects (+$83 bit 3) are
 *       collected (handler of the table 0xF6E2 by kind +$5C, score of the record +$58, effect
 *       $15, destroyed); harmful ones (+$83 bit 2) hurt him (0xD850) unless he is invulnerable
 *       (+$3A) - the objects he holds ($1112A / $11130) give the special hits -1 / -2;</li>
 *   <li>0xD850: Bubba hurt, d6 = kind (2 = normal, -1 = by the object he holds, -2 = special
 *       death); energy $10AB6 - 1, sound, state $BDA4 changed;</li>
 *   <li>0x85D8: score += the 3 BCD bytes before a0.</li>
 * </ul>
 */
final class HeroContacts {

    private static final int LIST = 0x176c0;

    private HeroContacts() {
    }

    private static int w(GameMemory m, int a) {
        return (short) m.read16(a);
    }

    // ------------------------------------------------------------------ 0xF5F6

    static void contacts(GameMemory m) {
        if (m.status.dead() != 0) {
            return; // the tail calls 0xD850, which returns at once in that case
        }
        m.hurtKind.set(0);
        Bubba h = m.bubba;
        int x0 = (short) ((short) h.px() + (short) h.boxX());
        int y0 = (short) ((short) h.py() + (short) h.boxY());
        int x1 = (short) (x0 + (short) h.boxWidth());
        int y1 = (short) (y0 + (short) h.boxHeight());
        int n = m.read16(LIST);
        for (int i = 0; i < n; i++) {
            Actor o = m.actor(m.read32(LIST + 2 + 4 * i));
            int e = (short) ((short) o.px() + (short) o.boxX());
            if (x1 < e) {
                continue;
            }
            e = (short) (e + (short) o.boxWidth());
            if (x0 > e) {
                continue;
            }
            e = (short) ((short) o.py() + (short) o.boxY());
            if (y1 < e) {
                continue;
            }
            e = (short) (e + (short) o.boxHeight());
            if (y0 > e) {
                continue;
            }
            int f = o.solidity();
            if ((f & 0x08) != 0) {
                collect(m, o);
            } else if ((f & 0x04) != 0) {
                int kind = 0;
                if (m.contacts.caught() != 0 && o.address == m.contacts.catcher() && m.heroState.state() != 0x34) {
                    kind = -2;
                } else if (h.timer() != 0) {
                    continue;
                } else if (m.contacts.guardActive() != 0 && o.address == m.contacts.guard()) {
                    kind = -1;
                } else if (m.hurtKind.get() != 0) {
                    continue;
                } else {
                    kind = 2;
                }
                o.mark68(0xff);
                m.hurtKind.set(kind);
            }
        }
        int kind = m.hurtKind.get();
        if (kind != 0) {
            hurt(m, kind);
        }
    }

    /** 0xF66E: a bonus touched. */
    private static void collect(GameMemory m, Actor o) {
        int kind = (short) o.type();
        if (kind <= 15) {
            int handler = m.read32(0xf6e2 + 4 * kind);
            int d2 = random(m);
            int dir = direction((short) m.bonusDirection.get(), d2);
            m.bonusDirection.set(dir);
            int pan = dir < 0 ? -0x78 : 0xff74;
            int snd = (dir + 3) & 0xffff;
            switch (handler) {
                case 0xf7d4 -> sound(m, snd, pan);
                case 0xf776, 0xf77a, 0xf77e -> {
                    int k = handler == 0xf776 ? 1 : handler == 0xf77a ? 2 : 3;
                    int i = (short) m.player.bonusCount();
                    m.player.bonusCount(i + 1);
                    m.player.bonus(i, k);
                    sound(m, 0xb, 0);
                }
                case 0xf794 -> {
                }
                case 0xf796 -> {
                    m.player.collected(m.player.collected() + 1);
                    sound(m, 0x1d, 0);
                }
                case 0x85f0 -> {
                    m.status.energyChange(1);
                    m.status.energySteps(m.status.energySteps() + 1);
                    sound(m, snd, pan);
                }
                case 0x8602 -> {
                    m.status.airDelay(0x1d);
                    sound(m, snd, pan);
                }
                case 0x860e -> {
                    m.status.livesChange(m.status.livesChange() + 1);
                    sound(m, snd, pan);
                }
                case 0xf7a4 -> {
                    m.checkPoint.x(o.x());
                    m.checkPoint.y(o.y());
                    m.clock.section(m.level.section());
                    m.checkPoint.waterLevel(m.level.waterGoalPy());
                    sound(m, snd, pan);
                }
                case 0xf7c8 -> {
                    m.levelEnd.done(0xff);
                    m.screen.bonusLevel(0xff);
                    sound(m, snd, pan);
                }
                default -> throw new IllegalStateException(String.format("bonus handler $%X", handler));
            }
        }
        addScore(m, o.definition() + 0x14);
        o.record(0);
        ObjectLoop.effect(m, o, 0x15);
        ObjectLoop.destroyLater(m, o);
    }

    // ------------------------------------------------------------------ 0xD850

    /** {@link #hurt}: nothing done (the level is over). */
    static final int NOT_HURT = Integer.MIN_VALUE;

    /**
     * 0xD850: Bubba (a5) hurt. kind (word): 0 wall, 2 object, 8 spikes under, $C / $E crushed,
     * -1 / -2 special objects. Returns the animation offset it leaves in d6, or {@link #NOT_HURT}.
     */
    static int hurt(GameMemory m, int kind) {
        Bubba h = m.bubba;
        if (m.status.dead() != 0) {
            return NOT_HURT;
        }
        int d6 = (short) kind;
        if (d6 != -2) {
            m.status.energyChange(m.status.energyChange() - 1);
            if (m.player.energy() == 1) {
                m.heroState.scriptJoystick(0);
                m.heroState.scriptTime(0x3e8);
            }
            int d2 = random(m);
            int dir = direction((short) m.hurtDirection.get(), d2);
            m.hurtDirection.set(dir);
            Sound.play(m, (dir + 3) & 0xffff, 0, h);
        }
        m.status.face((m.random.word(2) & 0x80) != 0 ? 0x740 : 0x3a0);
        int state = m.heroState.state();
        if (d6 >= 0) {
            if (state == 0x14) {
                d6 = 4;
            }
            if ((state == 4 || state == 8 || state == 0x1a) && h.boxHeight() == 0x20) {
                d6 = 6;
            } else if (state == 0xc) {
                d6 = 6;
            }
        }
        h.gestureCount(0);
        h.fireHeld(0x00ff);
        h.walking(0);
        boolean clearVy = true, clearX = true;
        if (d6 == -2) {
            h.subState(m.contacts.swallowed() != 0 ? 0 : 4);
            d6 = 0x34;
            m.status.dead(0xff);
        } else if (state == 0x2e) {
            d6 = 0x30;
            clearVy = false;
        } else if (d6 >= 0) {
            h.subState(m.read16(0xd9a4 + d6));
            m.heroWork.wordAt(0, m.read16(0xd9b4 + d6));
            h.timer(0x23);
            d6 = 0x12;
            clearX = false;
        } else {
            m.heroWork.wordAt(0x12, h.pvx());
            int b = (byte) m.contacts.guardActive();
            if (b >= 0) {
                m.heroWork.byteAt(0x12, b - 2);
            }
            d6 = 0x32;
        }
        if (clearX) {
            if (clearVy) {
                h.vy(0);
                h.gravity(0);
            }
            h.vx(0);
            h.timer(0x7fff);
            h.boxY(0xffc0);
            h.boxHeight(0x40);
            if (d6 != 0x34) {
                h.subState(0);
            }
        }
        m.heroWork.wordAt(0x10, m.heroState.state());
        m.heroState.state(d6);
        int t = (m.read16(0xa04c + d6) + h.subState()) & 0xffff;
        h.frame(m.read16(0xa04c + 0x38 + (short) t));
        return t; // moveq (upper word 0), then move.w / add.w
    }

    // ------------------------------------------------------------------ helpers

    /** 0x85D8: score (3 BCD bytes at $10AB0) += the 3 bytes before a0 ($10ABD adds to the top). */
    static void addScore(GameMemory m, int a0) {
        addScore(m, m.read8(a0 - 1), m.read8(a0 - 2));
    }

    /** The two BCD bytes {@code low} and {@code high}, then $10ABD, added to the score. */
    private static void addScore(GameMemory m, int low, int high) {
        boolean x = false;
        int[] src = {low, high, m.status.pointsHigh()};
        for (int i = 0; i < 3; i++) {
            int s = src[i], d = m.status.pointsDigits(2 - i);
            int t = (d & 0x0f) + (s & 0x0f) + (x ? 1 : 0);
            if (t > 9) {
                t += 6;
            }
            t += (d & 0xf0) + (s & 0xf0);
            x = t > 0x99;
            if (x) {
                t -= 0xa0;
            }
            m.status.pointsDigits(2 - i, t & 0xff);
        }
    }

    /** The same for an object: the score of its record, its word {@link Actor#score}. */
    static void addScore(GameMemory m, Actor o) {
        addScore(m, o.score() & 0xff, o.score() >> 8);
    }

    /** RNG step of $10894/$10898 (as in 0xF68A / 0xD87A); returns the new d2 word. */
    static int random(GameMemory m) {
        m.random.next();
        return (short) m.random.word(1);
    }

    /** 0xF7E2: next pan step from the previous one v (-1, 0, 1) and a random word. */
    static int direction(int v, int r) {
        if (v < 0) {
            return r < 0 ? 1 : 0;
        }
        if (v == 0) {
            return r >= 0 ? -1 : 1;
        }
        return r >= 0 ? -1 : 0;
    }

    /** A bonus sound: from Bubba (a5 = $10910 from 0xF602 on; the old port used a leftover a5). */
    private static void sound(GameMemory m, int d0, int d1) {
        Sound.play(m, d0, d1, m.bubba);
    }
}
