package bubba.game;

import bubba.world.Actor;
import bubba.world.Actors;
import bubba.world.ObjectList;
import bubba.world.Particle;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;

/**
 * Object update loop and effects: exact ports of
 * <ul>
 *   <li>0xDEE0: every active object (list $17514): timer +$3A, behaviour engine +$1F (table
 *       0xDF2C), position relative to Bubba +$86/+$88, counter +$8B, animation 0xDF38;</li>
 *   <li>0xDC90: put the object a5 in the destruction list $17782 (once);</li>
 *   <li>0xFB58: effect d0 (entry of the type table $111A6): particles ($44 bytes each, pool
 *       $1961A, list $175D8, at most 32), fixed or with random variations (count &lt; 0);</li>
 *   <li>0xFDBA: particles update (callback, animation, motion with acceleration and limits).</li>
 * </ul>
 */
final class ObjectLoop {

    private ObjectLoop() {
    }

    /** 0xDEE0. */
    static void update(GameMemory m) {
        int n = m.objects.count();
        for (int i = 0; i < n; i++) {
            Actor o = m.objects.get(i);
            if (o.timer() != 0) {
                o.timer(o.timer() - 1);
            }
            if (o.behaviour() != 0) {
                int e = 0xdf2c + o.engine();
                BehaviourPort.engine(m, o, e + 2 + (short) m.read16(e + 2)); // the "bra.w" of the table
            }
            o.dx(o.px() - m.bubba.px());
            o.dy(o.py() - m.bubba.py());
            o.phase(o.phase() + 2);
            AnimPort.run(m, o);
        }
    }

    /** 0xDC90. */
    static void destroyLater(GameMemory m, Actor o) {
        ObjectList removed = m.removedObjects;
        int n = (short) removed.count();
        for (int i = 0; i < n; i++) {
            if (removed.slot(i) == o.address) {
                return;
            }
        }
        removed.add(o);
    }

    // ------------------------------------------------------------------ 0xFB58

    /**
     * 0xFB58: effect (particles) of the given type at the object o's position. Returns the last
     * particle, or null (no particle, or a random burst).
     */
    static Particle effect(GameMemory m, Actor o, int type) {
        int a0 = 0x111a6 + 2 * (type & 0xffff);
        a0 += (short) m.read16(a0);
        int count = (short) m.read16(a0);
        a0 += 2;
        if (count < 0) {
            randomBurst(m, o, a0, count);
            return null;
        }
        Particle last = null;
        for (int k = 0; k < count; k++) {
            int listCount = m.particles.count();
            Particle p = m.particle(m.particles.slot(0)); // too many: the first one is used again
            if ((short) listCount < 0x20) {
                m.particles.count(listCount + 1);
                p = freeParticle(m, Actors.PARTICLES);
            }
            m.particles.slot(listCount, p.address);
            last = p;
            p.state(3);
            int callback = (short) m.read16(a0);
            p.callback(callback > 0 ? a0 + callback : 0);
            a0 += 2;
            p.x((o.px() + m.read16(a0)) << 16);
            p.y((o.py() + m.read16(a0 + 2)) << 16);
            a0 += 4;
            int anim = a0 + (short) m.read16(a0);
            a0 += 2;
            p.animationLoops(m.read16(anim));
            p.animationStart(anim + 2);
            p.animationTimer(m.read8(anim + 2));
            p.sprite(m.read8(anim + 3) * 4);
            p.animation(anim + 4);
            int motion = a0 + (short) m.read16(a0);
            a0 += 2;
            int time = m.read16(motion);
            motion += 2;
            p.ax(0);
            p.ay(0);
            if ((short) time >= 0) {
                p.ax((short) m.read16(motion) << 8);
                p.ay((short) m.read16(motion + 2) << 8);
                motion += 4;
            }
            p.motion(motion);
            p.motionTimer(time);
            p.vx((short) m.read16(a0) << 8);
            p.vy((short) m.read16(a0 + 2) << 8);
            limits(p, m.read16(a0 + 4) << 16, m.read16(a0 + 6) << 16);
            a0 += 8;
            p.marks(0);
        }
        return last;
    }

    /** The first free particle from an address on. */
    private static Particle freeParticle(GameMemory m, int address) {
        Particle p = m.particle(address);
        while ((short) p.state() > 0) {
            p = m.particle(p.address + Particle.SIZE);
        }
        return p;
    }

    /** The highest speeds, the same in both directions. */
    private static void limits(Particle p, int vx, int vy) {
        p.maxVx(vx);
        p.minVx(-vx);
        p.maxVy(vy);
        p.minVy(-vy);
    }

    private static int lo(int v, int w) {
        return (v & 0xffff0000) | (w & 0xffff);
    }

    /** 0xFC2E: |count| particles (+ a random number), the same definition with random parts. */
    private static void randomBurst(GameMemory m, Actor o, int a6, int count) {
        int d0 = m.random.first(), d1 = m.random.second();
        int d7 = -count;
        int d4 = m.read16(a6);
        a6 += 2;
        if (d4 != 0) {
            d1 += d0;
            d0 = (d0 >>> 1) | (d0 << 31);
            d1 += d0;
            d0 ^= d1;
            d4 &= d0;
            d7 = (short) (d7 + (d4 & 0xffff));
        }
        int d2 = m.particles.count();
        int over = (short) (d2 + d7 - 0x20);
        if (over > 0) {
            d7 = (short) (d7 - over);
            if (d7 <= 0) {
                return;
            }
        }
        m.particles.count(d2 + d7);
        int free = Actors.PARTICLES;
        int a2 = 0;
        int d5 = 0, d6;
        for (int k = 0; k < (d7 & 0xffff); k++) {
            Particle p = freeParticle(m, free);
            free = p.address;
            m.particles.slot(d2 + k, free);
            p.state(3);
            a2 = 0;
            int v = (short) m.read16(a6);
            a6 += 2;
            if (v > 0) {
                a2 = a6 - 2 + v;
            }
            p.callback(a2);
            int x = m.read16(a6);
            d4 = m.read16(a6 + 2);
            a6 += 4;
            if (d4 != 0) {
                d1 = lo(d1, d1 ^ d0);
                d1 = rorw(d1);
                d0 = lo(d0, d0 ^ d1);
                d0 = swap(d0);
                d4 &= d0;
                x += d4;
            }
            x = (x + o.px()) & 0xffff;
            int y = m.read16(a6);
            d4 = m.read16(a6 + 2);
            a6 += 4;
            if (d4 != 0) {
                d1 = lo(d1, d1 + d0);
                d1 = swap(d1);
                d0 = lo(d0, d0 ^ d1);
                d4 &= d0;
                y += d4;
            }
            y = (y + o.py()) & 0xffff;
            int a1 = a6 + (short) m.read16(a6);
            a6 += 2;
            d6 = (short) m.read16(a1);
            a1 += 2;
            if (d6 >= 0) {
                a2 = a1;
                d4 = m.read8(a1);
                d5 = m.read8(a1 + 1);
                a1 += 2;
            } else {
                d6 = -d6;
                d0 = lo(d0, d0 - d1);
                d0 = swap(d0);
                d1 = rorw(d1);
                d1 = lo(d1, d1 ^ d0);
                int r = d0 & 15;
                do {
                    r -= d6;
                } while ((short) r >= 0);
                r += d6;
                d5 = m.read8(a1 + (short) r);
                a1 = 0;
            }
            p.animation(a1);
            p.animationTimer(d4);
            p.animationLoops(d6);
            p.animationStart(a2);
            p.sprite(d5 * 4);
            p.motion(0xfdb6);
            int cnt = (short) m.read16(a6);
            d4 = m.read16(a6 + 2);
            a6 += 4;
            if (d4 != 0) {
                d0 = rorw(d0);
                d1 = lo(d1, d1 ^ d0);
                d0 = swap(d0);
                d4 &= d0;
                cnt = (short) (cnt + (short) d4);
            }
            int[] vals = new int[4];
            for (int j = 0; j < 4; j++) {
                int base = (short) m.read16(a6) << 8;
                d4 = m.read16(a6 + 2);
                a6 += 4;
                if (d4 != 0) {
                    switch (j) {
                        case 0 -> {
                            d0 = lo(d0, d0 - d1);
                            d1 = lo(d1, d1 ^ d0);
                            d1 = swap(d1);
                        }
                        case 1 -> {
                            d1 = rorw(d1);
                            d1 = lo(d1, d1 + d0);
                            d0 = lo(d0, d0 ^ d1);
                        }
                        case 2 -> {
                            d0 = swap(d0);
                            d1 = lo(d1, d1 ^ d0);
                            d0 = lo(d0, d0 - d1);
                        }
                        default -> {
                            d1 = swap(d1);
                            d0 = rorw(d0);
                            d1 = lo(d1, d1 ^ d0);
                            d0 = lo(d0, d0 + d1);
                        }
                    }
                    d4 &= d0;
                    base += (short) d4 << 8;
                }
                vals[j] = base;
            }
            p.vx(vals[0]);
            p.vy(vals[1]);
            p.ax(vals[2]);
            p.ay(vals[3]);
            limits(p, m.read16(a6) << 16, m.read16(a6 + 2) << 16);
            a6 += 4;
            p.x(x << 16);
            p.y(y << 16);
            p.motionTimer(cnt);
            p.marks(0);
            a6 -= 0x24;
        }
        m.random.first(d1);
        m.random.second(d0);
    }

    // ------------------------------------------------------------------ 0xFDBA

    /** 0xFDBA: every particle of the list $175D8. */
    static void particles(GameMemory m) {
        int n = m.particles.count();
        for (int i = 0; i < n; i++) {
            Particle p = m.particle(m.particles.slot(i));
            int cb = p.callback();
            if (cb != 0) {
                m.levelCode.particle(cb, p);
            }
            // animation: +6 pointer, +$A timer, +$C loops, +$E start, +$12 frame*4
            int anim = p.animation();
            if (anim != 0) {
                int t = (p.animationTimer() - 1) & 0xffff;
                p.animationTimer(t);
                if (t == 0) {
                    int a0 = anim;
                    while (true) {
                        int d5 = m.read8(a0);
                        a0++;
                        if (d5 != 0) {
                            p.animationTimer(d5);
                            p.sprite((m.read8(a0) * 4) & 0xffff);
                            a0++;
                            p.animation(a0);
                            break;
                        }
                        // end of the table (0xFDC6): loop count +$C
                        a0++;
                        int loops = (p.animationLoops() - 1) & 0xffff;
                        p.animationLoops(loops);
                        if ((short) loops > 0) {
                            a0 = p.animationStart();
                        } else if ((short) loops < 0) {
                            a0 = p.animationStart();
                            p.animationLoops(0);
                        } else {
                            p.animationLoops(m.read16(a0));
                            a0 += 2;
                            p.animationStart(a0);
                        }
                    }
                }
            }
            // motion: +$14 pointer, +$18.. velocity, acceleration, limits, +$38/$3C position
            int motion = p.motion();
            if (motion == 0) {
                continue;
            }
            int vx = p.vx(), vy = p.vy();
            int ax = p.ax(), ay = p.ay();
            int maxx = p.maxVx(), minx = p.minVx();
            int maxy = p.maxVy(), miny = p.minVy();
            p.x(p.x() + vx);
            p.y(p.y() + vy);
            vx += ax;
            vy += ay;
            if (vx > maxx) {
                vx = maxx;
            } else if (vx < minx) {
                vx = minx;
            }
            if (vy > maxy) {
                vy = maxy;
            } else if (vy < miny) {
                vy = miny;
            }
            p.vx(vx);
            p.vy(vy);
            int cnt = (short) p.motionTimer();
            if (cnt < 0) {
                cnt++;
                p.motionTimer(cnt);
                if (cnt < 0) {
                    continue;
                }
            } else {
                cnt--;
                p.motionTimer(cnt);
                if (cnt > 0) {
                    continue;
                }
            }
            int a0 = motion;
            while (true) {
                int v = m.read16(a0);
                a0 += 2;
                p.motionTimer(v);
                if (v != 0) {
                    if ((short) v > 0) {
                        p.ax((short) m.read16(a0) << 8);
                        p.ay((short) m.read16(a0 + 2) << 8);
                        a0 += 4;
                    }
                    p.motion(a0);
                    break;
                }
                int jump = (short) m.read16(a0);
                a0 += 2;
                if (jump == 0) {
                    // the particle ends: out of the list, structure freed
                    m.particles.remove(p);
                    p.state(0);
                    // like the original, the loop goes on with the next slots (the moved last
                    // particle is still met at its old slot)
                    break;
                }
                a0 = a0 - 2 + jump;
            }
        }
    }
}
