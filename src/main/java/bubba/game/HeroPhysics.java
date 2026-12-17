package bubba.game;

import bubba.world.Actor;
import bubba.world.Bubba;
import bubba.world.Stix;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;

/**
 * 0xD042: Bubba's movement against the map and the solid objects, once per frame. Exact port of
 * the routine and of everything it calls (0xD604, 0xD688, 0xD6EA, 0xD7D2, 0xD9C6, 0xDC1C,
 * 0xCCCA, 0xCDF6); 0xD850 (hurt) is called through the port table.
 * <p>
 * The original passes positions in registers as words, or as "swapped" longs (integer part in
 * the low word, fraction in the high word: {@code swap(position)}); the ports keep that form
 * where the fraction matters. Oddities of the original are kept (they are the game's
 * behaviour): e.g. 0xD452 compares the attributes instead of the speed, 0xD5EA tests a bit of
 * $F888 chosen by +$70, the map lookups index with the whole mulu long (its upper word too).
 * <p>
 * Work variables: $CAC2 (slope step done), $CAC6 (+$72 of the previous frame), $CAC8 (block
 * attributes under the box, 0xCDF6), $CACA (top of the carrier), $CACC / $CAD0 (carrier speed),
 * $CAD4 (test the carriers), $CAD6 (y tested), $CAD8 (attributes under the feet, 0xCCCA).
 * Note: the disassembly shows the PC-relative btst/movem addresses 2 bytes too low.
 */
final class HeroPhysics {

    private final GameMemory m;
    private final Bubba bubba;
    private final Stix stix;

    private HeroPhysics(GameMemory m) {
        this.m = m;
        this.bubba = m.bubba;
        this.stix = m.stix;
    }

    /** 0xD042. */
    static void move(GameMemory m) {
        new HeroPhysics(m).move();
    }

    // ------------------------------------------------------------------ helpers

    private int r8(int a) {
        return m.read8(a);
    }

    private int r16(int a) {
        return m.read16(a);
    }

    private int s16(int a) {
        return (short) m.read16(a);
    }

    private int r32(int a) {
        return m.read32(a);
    }

    private void w8(int a, int v) {
        m.write8(a, v);
    }

    private void w16(int a, int v) {
        m.write16(a, v);
    }

    private void w32(int a, int v) {
        m.write32(a, v);
    }

    private void bset70(int bit) {
        bubba.sides(bubba.sides() | (1 << bit));
    }

    private static int mulu(int a, int b) {
        return (a & 0xffff) * (b & 0xffff);
    }

    /** asr.w #4 (a word). */
    private static int asr4(int x) {
        return ((short) x >> 4) & 0xffff;
    }

    /** Position (word) moved against a wall on its right: box offset {@code off}, width {@code w}. */
    private static int snapRight(int pos, int off, int w) {
        return ((pos + off + w - 0x10) | 0xf) - off - w + 1;
    }

    /** Position (word) moved against a wall on its left: box offset {@code off}. */
    private static int snapLeft(int pos, int off) {
        return ((pos + off + 0x10) & 0xfff0) - off;
    }

    /** 0xD850: Bubba hurt (kind: 0 wall, 8 spikes under, $C / $E crushed). */
    private void hurt(int kind) {
        HeroContacts.hurt(m, kind);
    }

    // ------------------------------------------------------------------ 0xD042

    private void move() {
        m.motion.wasOnGround(bubba.onGround());
        w32(0x17506, 0);
        bubba.landed(0);
        bubba.onStix(0);
        int x = bubba.x();
        if (x < 0x100000) {
            x = 0x100000;
            bubba.vx(0);
        } else if (x > m.camera.bubbaMaxX()) {
            x = m.camera.bubbaMaxX();
            bubba.vx(0);
        }
        bubba.x(x);
        bubba.lastPx(bubba.px());
        bubba.lastPy(bubba.py());
        bubba.lastPvy(bubba.pvy());
        bubba.pushX(0);
        bubba.carryX(0);
        bubba.contacts(0);
        bubba.sides(0);
        int state = m.heroState.state();
        if (state == 0x26 || state == 0x34) {
            return;
        }
        m.motion.slopeDoneByte(0);
        if (bubba.slowed() != 0) {
            bubba.vx(bubba.vx() >> 1); // 0xD604
        }
        // horizontal
        boolean side = solids(swap(bubba.x() + bubba.vx()), bubba.py(), 0);
        if (side || bubba.vx() != 0) {
            int xs = swap(bubba.x() + bubba.vx());
            m.motion.testCarriersByte(0);
            int attrs = blocks(xs, bubba.lastPy());
            if ((attrs & 4) != 0 && bubba.timer() == 0 && m.status.dead() == 0) {
                spikesSide(xs);
            } else {
                if ((attrs & 1) != 0) {
                    int t = bubba.vx() + bubba.x() - m.motion.olderX();
                    if (t != 0) {
                        if (t < 0) {
                            xs = sw(xs, snapLeft(xs, (short) bubba.boxX()));
                            bset70(2);
                        } else {
                            xs = sw(xs, snapRight(xs, (short) bubba.boxX(), (short) bubba.boxWidth()));
                            bset70(3);
                        }
                        bubba.vx(0);
                        bubba.pushX(0);
                        xs &= 0xffff;
                    }
                }
                bubba.x(swap(xs));
            }
        }
        // 0xD182: vertical; on a carrier going up, its speed
        if (bubba.onGround() != 0) {
            Actor carrier = bubba.carrier();
            if (carrier.exists() && carrier.state() != 0 && (3 & carrier.flags()) != 0) {
                carrier.ridden(0);
                Actor root = carrier;
                while (root.carried() != 0) {
                    root = root.carrier();
                }
                int vy = root.pvy();
                if ((short) vy >= 0) {
                    bubba.vy(((vy + 2) & 0xffff) << 16);
                }
            }
        }
        int older = m.contacts.lastVy(), oldest = m.contacts.olderVy(); // movem.w $11120, d2-d3
        m.contacts.lastVy(bubba.pvy());
        m.contacts.olderVy(older);
        m.contacts.oldestVy(oldest);
        bubba.contacts(bubba.contacts() | m.motion.attributes());
        bubba.onGround(0);
        bubba.carrierRef(0);
        int vy = bubba.vy() + bubba.gravity();
        if (vy >= 0) {
            if (vy > 0xf0000) {
                vy = 0xf0000;
            }
        } else if (vy < 0xfff00001) {
            vy = 0xfff00001;
        }
        bubba.slowed(0);
        bubba.vy(vy);
        int y = vy + bubba.y();
        if ((short) (swap(y) + bubba.boxY()) < 0) {
            y = 0;
            bubba.vy(0);
        }
        int ys = swap(y);
        m.motion.feet(0);
        if ((short) bubba.pvy() >= 0) {
            int[] ground = ground(bubba.px(), ys);
            int attrs = ground[0], top = ground[1];
            m.motion.feet(attrs);
            if ((attrs & 0x200) != 0) {
                bubba.slowed(0xff);
            }
            if (top != 0) {
                ys = sw(ys, top);
                if (m.motion.slopeDone() == 0 && (attrs & 0x100) != 0) {
                    m.motion.slopeDoneByte(0xff);
                    int push = m.slideSpeed.get();
                    if ((attrs & 0x80) != 0) {
                        push = -push;
                    }
                    bubba.pushX(push);
                    slopePush(push);
                }
            }
        }
        landing(ys);
    }

    /** 0xD280..0xD600: the landing, {@code ys} = the new y, swapped. */
    private void landing(int ys) {
        m.motion.testCarriersByte(0xff);
        m.motion.testY(ys);
        int attrs = blocks(bubba.px(), ys);
        if ((short) bubba.onSide() != 0) {
            ys = bubba.sideEdge(); // 0xCDF6 against an object's side: its y
        }
        if (m.motion.slopeDone() != 0 || bubba.landed() == 0) {
            if ((attrs & 0x200) != 0) { // 0xD3DE
                bubba.slowed(0xff);
            }
            notOnCarrier(attrs, ys);
            return;
        }
        ys = sw(ys, m.motion.carrierTop() - 1);
        int carrierVx = m.motion.carrierVx();
        if (carrierVx != 0) {
            bubba.carryX(carrierVx);
            int saved = m.motion.attributes();
            carried();
            m.motion.attributes(saved);
        }
        m.motion.testCarriersByte(0);
        int sCad0 = m.motion.carrierVy(), sCac8 = m.motion.attributes(), s64 = bubba.landedWord();
        int under = blocks(bubba.px(), ys) & 0x13;
        bubba.landedWord(s64);
        m.motion.attributes(sCac8);
        m.motion.carrierVy(sCad0);
        if (under != 0) {
            int prev = ys;
            int v = bubba.vy() + bubba.gravity() + m.motion.carrierVy();
            if (v >= 0) {
                ys = swap(v + bubba.y());
                ys = sw(ys, snapRight(ys, (short) bubba.boxY(), (short) bubba.boxHeight()));
            } else if ((under & 2) != 0) {
                ys = prev;
            } else {
                ys = swap(v + bubba.y());
                ys = sw(ys, snapLeft(ys, (short) bubba.boxY()));
            }
        }
        // 0xD354
        attrs = m.motion.attributes();
        bubba.carrier().ridden(0xff);
        if ((attrs & 0x2d7) == 0) {
            onGround(ys);
            return;
        }
        if ((attrs & 0x40) != 0) { // a spring
            bubba.onGround(0);
            if (m.motion.wasOnGround() != 0) {
                onGround(ys);
                return;
            }
            int vy = -(bubba.vy() - bubba.carrier().vy());
            if ((m.screen.joystick() & 1) != 0) {
                vy -= 0x30000;
            } else {
                if (vy >= 0xfffc0000) {
                    onGround(ys);
                    return;
                }
                vy += 0x40000;
            }
            bubba.vy(vy);
            bubba.mark71(0xff);
            setY(ys);
            return;
        }
        if ((attrs & 3) != 0) {
            onGround(ys);
            return;
        }
        if ((attrs & 0x200) != 0) {
            bubba.slowed(0xff);
            onGround(ys);
            return;
        }
        notOnCarrier(attrs, ys);
    }

    /** 0xD3E8: the map under Bubba (attributes of 0xCDF6). */
    private void notOnCarrier(int attrs, int ys) {
        if ((attrs & 4) != 0 && bubba.timer() == 0 && m.status.dead() == 0) {
            hurt(8);
            if ((short) bubba.pvy() < 0) {
                rising(attrs, ys);
                return;
            }
            bubba.vy(0xfff40000);
            bounce(ys);
            return;
        }
        if ((short) bubba.pvy() < 0) {
            rising(attrs, ys);
            return;
        }
        if ((attrs & 2) != 0 && (short) bubba.pvy() >= 0 && ((ys - 1) & 0xf) <= (short) bubba.pvy()) {
            landOnBlock(attrs, ys);
            return;
        }
        if ((attrs & 0x40) == 0) {
            rising(attrs, ys);
            return;
        }
        bubba.onGround(0);
        int vy = -bubba.vy();
        if ((m.screen.joystick() & 1) != 0) {
            vy -= 0x30000;
        } else {
            // cmpi.l #$FFFC0000, d0 in the original (d1 meant): d0 holds the attributes
            // (0..$FFFF), so this is always taken
            if (attrs >= 0xfffc0000) {
                landOnBlock(attrs, ys);
                return;
            }
            vy += 0x40000;
        }
        bubba.vy(vy);
        bubba.mark71(0xff);
        bounce(ys);
    }

    /** 0xD470: on top of the block, then 0xD5D0. */
    private void bounce(int ys) {
        int top = (short) bubba.boxY(), height = (short) bubba.boxHeight();
        setY(sw(ys, ((ys + top + height - 0x10) | 0xf) - top - height));
    }

    /** 0xD48C. */
    private void rising(int attrs, int ys) {
        if ((attrs & 1) == 0) {
            edge(attrs, ys);
            return;
        }
        if ((m.motion.attributesHigh() & 4) == 0) {
            boolean was = (attrs & 0x400) != 0;
            attrs &= ~0x400;
            if (was) {
                onGround(ys);
                return;
            }
        }
        if ((short) bubba.pvy() >= 0) {
            landOnBlock(attrs, ys);
            return;
        }
        ys = sw(ys, snapLeft(ys, (short) bubba.boxY())); // head against the ceiling
        bubba.vy(0);
        setYWhole(ys);
    }

    /** 0xD4BC: on the block (unless attribute 8), on the ground. */
    private void landOnBlock(int attrs, int ys) {
        if ((attrs & 8) == 0) {
            ys = sw(ys, snapRight(ys, (short) bubba.boxY(), (short) bubba.boxHeight()));
        }
        onGround(ys);
    }

    /** 0xD4DC. */
    private void onGround(int ys) {
        bubba.vy(bubba.climbSpeed());
        bubba.onGround(0xff);
        setYWhole(ys);
    }

    /** 0xD4E6: y without fraction. */
    private void setYWhole(int ys) {
        bubba.y(swap(ys) & 0xffff0000);
        hurtByFlags();
    }

    /** 0xD4F2: an edge under the feet ($CAD8 bit 7): balancing (state $2E), or nothing. */
    private void edge(int attrs, int ys) {
        if ((m.motion.feetLow() & 0x80) == 0) {
            setY(ys);
            return;
        }
        int vy = (short) bubba.pvy();
        if (vy < 0) {
            setY(ys);
            return;
        }
        if (m.player.immortal() == 0 && m.status.dead() != 0) {
            setY(ys);
            return;
        }
        if (((ys - 1) & 0xf) > vy) {
            setY(ys);
            return;
        }
        if ((m.motion.feetHigh() & 1) != 0) {
            setY(ys);
            return;
        }
        int state = m.heroState.state();
        if (state == 0x30) {
            setY(ys);
            return;
        }
        if (state == 0x2e || (state == 4 && bubba.subState() == 6)) {
            landOnBlock(attrs, ys);
            return;
        }
        if (m.motion.wasOnGround() == 0 && (short) bubba.pvy() <= 1) {
            setY(ys);
            return;
        }
        // 0xD55C: state $2E (like 0xA318, and the epilogue's frame)
        bubba.gestureCount(0);
        bubba.fireHeld(0);
        bubba.noThrow(0xff);
        bubba.walking(0);
        m.heroWork.longAt(0, 0);
        m.heroWork.wordAt(4, m.heroState.state());
        boolean sound = true;
        int sub = 0;
        if (bubba.holdsStix() != 0 && (short) (bubba.pvy() - 1) <= 0) {
            sound = false;
            if (state == 0xc) {
                sub = 0x22;
            }
        }
        if (sound) {
            sub = 0x18;
            m.heroWork.wordAt(0, 0xfc18);
            m.heroWork.byteAt(2, 0xff);
            HeroHandlers.sound(m, 0, 0, m.bubba);
        }
        bubba.subState(sub);
        m.heroState.state(0x2e);
        int frames = r16(0xa04c + 0x2e) + bubba.subState();
        bubba.frame(r16(0xa04c + 0x38 + (short) frames));
        bubba.vx(0);
        landOnBlock(attrs, ys);
    }

    /** 0xD5D0: y with its fraction. */
    private void setY(int ys) {
        bubba.y(swap(ys));
        hurtByFlags();
    }

    /** 0xD5D6: crushed (+$70 sides: bits of $F888) unless invulnerable. */
    private void hurtByFlags() {
        if (bubba.onGround() != 0) {
            bset70(1);
        }
        int flags = bubba.sides();
        if ((0xf888 & (1 << (flags & 31))) == 0) { // move.w #$F888, d1 / btst d0, d1
            return;
        }
        if (bubba.timer() != 0) {
            return;
        }
        hurt((byte) (flags - 0xc) >= 0 ? 0xe : 0xc);
    }

    // ------------------------------------------------------------------ 0xD688

    /** 0xD688: spikes on the side: pushed back, hurt. {@code xs} = new x, swapped. */
    private void spikesSide(int xs) {
        int speed = bubba.vx();
        speed = sw(speed, speed + bubba.pushPx());
        if (speed != 0) {
            if (speed > 0) {
                xs = sw(xs, snapRight(xs, (short) bubba.boxX(), (short) bubba.boxWidth()));
                bubba.vx(0xfffc0000);
            } else {
                xs = sw(xs, snapLeft(xs, (short) bubba.boxX()));
                bubba.vx(0x40000);
            }
            bubba.pushX(0);
            xs &= 0xffff;
            hurt(0);
        }
        bubba.x(swap(xs));
    }

    // ------------------------------------------------------------------ 0xD6EA

    /** 0xD6EA: a slope pushes Bubba sideways by {@code push}. */
    private void slopePush(int push) {
        int xs = swap(bubba.x() + push);
        int savedSpeed = bubba.vx();
        int pushed = xs;
        bubba.vx(bubba.vx() + push);
        boolean blocked = solids(xs, bubba.lastPy(), 0);
        xs = pushed;
        if (blocked) {
            xs = swap(bubba.x() + bubba.vx()) & 0xffff;
            bubba.pushX(0);
        } else {
            bubba.vx(savedSpeed);
            m.motion.testCarriersByte(0);
            int attrs = blocks(xs, bubba.lastPy());
            if ((attrs & 1) != 0) {
                int speed = bubba.vx() + bubba.pushX();
                if (speed != 0) {
                    boolean wallAbove = false;
                    if ((short) bubba.boxY() < (short) 0xffe0) {
                        // the block above the head, in front ((a0,d1.l) twice: the row's upper
                        // word counted again, as the original does)
                        int row = mulu(asr4(bubba.lastPy() + bubba.boxY()), m.level.rowBytes());
                        int map = m.map.cells() + row;
                        int index = sw(row, 2 * asr4(xs));
                        index = sw(index, r16(map + index));
                        if ((r16(m.map.blocks() + index) & 1) != 0) {
                            m.heroState.scriptJoystick(2); // scripted joystick: down, 1 frame
                            m.heroState.scriptTime(1);
                            wallAbove = true;
                        }
                    }
                    if (!wallAbove) {
                        if (speed >= 0) {
                            xs = sw(xs, snapRight(xs, (short) bubba.boxX(), (short) bubba.boxWidth()));
                        } else {
                            xs = sw(xs, snapLeft(xs, (short) bubba.boxX()));
                        }
                        bubba.pushX(0);
                        xs &= 0xffff;
                    }
                }
            }
        }
        bubba.x(swap(xs));
    }

    // ------------------------------------------------------------------ 0xD7D2

    /** 0xD7D2: moved by the carrier's x speed (+$40). */
    private void carried() {
        int xs = swap(bubba.x() + bubba.carryX());
        m.motion.testCarriersByte(0);
        int sCad0 = m.motion.carrierVy();
        int attrs = blocks(xs, bubba.lastPy());
        m.motion.carrierVy(sCad0);
        if ((attrs & 1) != 0) {
            int speed = bubba.vx() + bubba.carryX();
            if (speed != 0) {
                if (speed > 0) {
                    xs = sw(xs, snapRight(xs, (short) bubba.boxX(), (short) bubba.boxWidth()));
                } else {
                    xs = sw(xs, snapLeft(xs, (short) bubba.boxX()));
                }
                bubba.carryX(0);
                xs &= 0xffff;
            }
        }
        bubba.x(swap(xs));
    }

    // ------------------------------------------------------------------ 0xD9C6

    /**
     * Solid objects ($1767A) against Bubba's box at (x, y) (words): pushed from the side
     * ({@code mode} 0, the map in front tested first) or landing on / hitting them from below
     * (mode not 0, and after a landing). Returns true when +$44 (side) is not 0.
     */
    private boolean solids(int x, int y, int mode) {
        bubba.varLong(0);
        int x0 = (short) (x + bubba.boxX());
        int x1 = (short) (x0 + bubba.boxWidth());
        int y0 = (short) (y + bubba.boxY());
        int y1 = (short) (y0 + bubba.boxHeight());
        int n = r16(0x1767a);
        int relSpeed = 0; // a3: Bubba's x speed when the map in front is free, else 0
        if (n != 0 && (mode & 0xffff) == 0) {
            int width = (short) m.level.rowBytes();
            int row = mulu(asr4(y0), width);
            int speed = bubba.vx() + bubba.carryX() + bubba.pushX();
            if (speed != 0) {
                int col = asr4(speed > 0 ? x1 : x0);
                row = sw(row, row + 2 * col);
                int map = m.map.cells() + row;
                int attrsTable = m.map.blocks();
                int index = row;
                int rows = asr4(y1 - 1 - y0); // dbra count
                int attrs = 0;
                do {
                    index = sw(index, r16(map));
                    attrs |= r16(attrsTable + index);
                    map += (short) width;
                    rows = (rows - 1) & 0xffff;
                } while (rows != 0xffff);
                if ((attrs & 1) == 0) {
                    relSpeed = speed;
                } else if (speed < 0) { // the box against the wall
                    int d = -x0 & 0xf;
                    x0 = (short) (x0 + d);
                    x1 = (short) (x1 + d);
                } else {
                    int d = x1 & 0xf;
                    x0 = (short) (x0 - d);
                    x1 = (short) (x1 - d);
                }
            }
            mode = 0;
        } else if (n == 0) {
            return false;
        }
        for (int i = 0; i < n; i++) {
            Actor o = m.actor(r32(0x1767c + 4 * i));
            int left = (short) (o.px() + o.boxX());
            if (x1 < left) {
                continue;
            }
            int right = (short) (left + o.boxWidth());
            if (x0 > right) {
                continue;
            }
            int top = (short) (o.py() + o.boxY());
            if (y1 <= top) {
                continue;
            }
            int bottom = (short) (top + o.boxHeight());
            if (y0 >= bottom) {
                continue;
            }
            // 0xDA9C: touching
            if ((mode & 0xffff) == 0) {
                if (pushedBySide(o, x0, x1, left, relSpeed)) {
                    break; // 0xDBF2: left and right both blocked
                }
                continue;
            }
            if (x1 == left || x0 == right) {
                continue;
            }
            int edge; // d5
            if (top > (short) ((short) bubba.py() + (short) bubba.boxY())) {
                // on top of the object, unless it rises faster than Bubba falls
                Actor root = o;
                while (root.carried() != 0) {
                    root = root.carrier();
                }
                if ((short) (y1 - top - 1 + root.pvy()) > (short) bubba.pvy()) {
                    continue;
                }
                bubba.carrierRef(o.address);
                m.motion.carrierTop(o.py() + o.boxY() + 1);
                bubba.landed(0xff);
                m.motion.carrierVy(o.vy());
                m.motion.carrierVx(o.vx());
                edge = top + bubba.boxY();
                o.ridden(0xff);
                bset70(1);
                bubba.onSide(1);
            } else {
                // 0xDB1A: under it
                if ((short) (y0 - bottom + 1 + o.pvy()) < (short) bubba.pvy()) {
                    continue;
                }
                bset70(0);
                if ((m.motion.attributesLow() & 1) != 0) {
                    continue;
                }
                bubba.vy(0);
                if ((bubba.sides() & 2) != 0) {
                    continue;
                }
                bubba.onSide(0xffff);
                edge = bottom;
            }
            // 0xDB50
            edge = edge + bubba.boxHeight();
            bubba.sideEdge(edge);
            if ((short) bubba.onSide() >= 0) {
                continue;
            }
            int fall = (edge << 16) - bubba.y();
            if (fall >= 0) {
                fall = mapUnder(fall);
                mode = 1;
            }
            bubba.vy(fall);
            if (fall == 0) {
                bubba.varLong(0);
            }
        }
        return (short) bubba.onSide() != 0;
    }

    /** 0xDB7E: pushed from the side by a moving object; true when blocked on both sides. */
    private boolean pushedBySide(Actor o, int x0, int x1, int left, int relSpeed) {
        int d = relSpeed - o.vx();
        boolean fromLeft;
        if (d < 0) {
            fromLeft = false;
        } else if (d == 0) {
            fromLeft = !((short) bubba.px() > (short) o.px());
        } else {
            fromLeft = true;
        }
        int to;
        if (fromLeft) {
            if ((short) (swap(d) + 1 - x1) + left < 0) { // add.w / blt: the true sum
                return false;
            }
            bset70(3);
            to = o.px() + o.boxX() - bubba.boxWidth() - bubba.boxX();
            bubba.onSide(0xffff);
        } else {
            if ((short) (swap(d) - 1 - x0 + left) + (short) o.boxWidth() > 0) {
                return false;
            }
            bset70(2);
            to = o.px() + o.boxX() + o.boxWidth() - bubba.boxX();
            bubba.onSide(1);
        }
        // 0xDBE8
        if ((0xc & bubba.sides()) == 0xc) {
            return true;
        }
        bubba.vx((to << 16) - bubba.x());
        bubba.contacts(bubba.contacts() | (o.flags() & 0xf801));
        w32(0x17506, o.address);
        bubba.running(0);
        return false;
    }

    // ------------------------------------------------------------------ 0xDC1C

    /** Landing on an object: the fall shortened when the map stops Bubba first. */
    private int mapUnder(int fall) {
        int ys = swap(bubba.y() + fall);
        int y = ys & 0xffff;
        int row = mulu(asr4(ys), m.level.rowBytes());
        int x = (bubba.px() + bubba.boxX()) & 0xffff;
        int index = sw(row, row + 2 * (short) asr4(x));
        int columns = (x & 0xf) != 0 ? 2 : 1; // dbne count
        int map = index + m.map.cells();
        int attrsTable = m.map.blocks();
        boolean hit = false;
        for (int i = columns; i >= 0; i--) {
            index = sw(index, r16(map));
            map += 2;
            if ((0x13 & r16(attrsTable + index)) != 0) {
                hit = true;
                break;
            }
        }
        if (hit) {
            map -= (short) m.level.rowBytes() + 2;
            index = sw(index, r16(map));
            if ((0x13 & r16(attrsTable + index)) != 0) {
                fall = sw(fall >>> 16, (fall >>> 16) - 0x10) << 16 | (fall & 0xffff);
            }
            fall -= (y & 0xf) << 16;
            if (fall < 0) {
                fall = 0;
            }
        }
        return fall;
    }

    // ------------------------------------------------------------------ 0xCCCA

    /**
     * Ground under the feet: the block under the box's bottom centre at (x, y) (words).
     * Returns {attributes, new y (a word) or 0}; may set +$72 (on the ground) and +$2C.
     */
    private int[] ground(int x, int y) {
        m.motion.probeY(y);
        int cx = (x + bubba.boxX() + ((short) bubba.boxWidth() >> 1)) & 0xffff;
        int by = (y + bubba.boxY() + bubba.boxHeight()) & 0xffff;
        int width = m.level.rowBytes();
        int row = mulu(asr4(by), width);
        int offset = sw(row, row + 2 * (short) asr4(cx)); // add.w twice on the mulu long
        int map = m.map.cells() + offset;
        int top = 0;
        int block = r16(map);
        int attrsTable = m.map.blocks();
        int attrs = r16(attrsTable + block);
        int path;
        int bottom = by; // d6
        int saved = 0;
        if ((attrs & 0x10) == 0) {
            path = (attrs & 8) == 0 ? 2 : 1; // 0xCD66: 2 = 0xCD9C, 1 = 0xCD6C
        } else {
            boolean high = (attrs & 2) != 0 && (short) bubba.pvy() >= 0 && (short) (m.motion.probeY() - top) - 8 > 0;
            saved = attrs;
            bottom = high ? bottom | 0xf : ((bottom - 0x10) | 0xf) & 0xffff;
            top = bottom;
            map -= (short) m.level.rowBytes();
            block = r16(map);
            attrs = r16(attrsTable + block);
            if ((attrs & 8) != 0) {
                path = 1;
            } else {
                if (high) {
                    top = 0;
                } else {
                    bubba.onGround(0xff);
                }
                path = 3; // 0xCD90
            }
        }
        if (path == 1) { // 0xCD6C: slope, its height per column at +$42 of the block's attributes
            top = bottom & 0xfff0;
            top = (top + (byte) r8(attrsTable + ((block + (cx & 0xf)) & 0xffff) + 0x42)) & 0xffff;
            if ((short) top > (short) bottom) {
                return new int[]{attrs, 0};
            }
            // 0xCDB2
            if ((attrs & 2) != 0 && (short) bubba.pvy() >= 0 && (short) (m.motion.probeY() - top) - 8 > 0) {
                return new int[]{attrs, 0};
            }
            bubba.onGround(0xff);
            bubba.vy(bubba.climbSpeed() * 2);
        } else if (path == 3) {
            bubba.onGround(0xff);
            bubba.vy(bubba.climbSpeed());
            attrs = saved;
        }
        // 0xCD9C
        if (top != 0) {
            top = (top - bubba.boxY() - bubba.boxHeight() + 1) & 0xffff;
        }
        return new int[]{attrs, top};
    }

    // ------------------------------------------------------------------ 0xCDF6

    /**
     * Blocks under Bubba's box at (x, y) (words), or'ed into $CAC8 (returned); then, when $CAD4
     * is set (y in $CAD6), the solid objects (0xD9C6, mode 1: +$44 / +$46 set when on one's
     * side), Stix planted, and the objects that carry (+$83 bit 1).
     */
    private int blocks(int x, int y) {
        m.motion.attributes(0);
        m.motion.carrierTop(0x7fff);
        int x0 = (x + bubba.boxX()) & 0xffff;
        int y0 = (y + bubba.boxY()) & 0xffff;
        int x1 = (x0 + bubba.boxWidth()) & 0xffff;
        int y1 = (y0 + bubba.boxHeight()) & 0xffff;
        int attrsTable = m.map.blocks();
        int row = mulu(asr4(y0), m.level.rowBytes());
        int offset = sw(row, row + ((short) (x0 & 0xfff0) >> 3));
        int map = m.map.cells() + offset;
        if ((x1 & 0xf) != 0) {
            x1 = (x1 + 0x10) & 0xfff0;
        }
        int cols = asr4(x1 - (x0 & 0xfff0)); // dbra counts (words)
        if ((y1 & 0xf) != 0) {
            y1 = (y1 + 0x10) & 0xfff0;
        }
        int rows = (asr4(y1 - (y0 & 0xfff0)) - 1) & 0xffff;
        int attrs = 0;
        int rowStart = map;
        if ((short) rows >= 0) {
            for (int r = 0; r < rows; r++) { // the full rows
                for (int k = 0; k < cols; k++) {
                    attrs |= r16(attrsTable + r16(map));
                    map += 2;
                }
                rowStart += (short) m.level.rowBytes();
                map = rowStart;
            }
            attrs &= 0xff55;
            attrs |= lastRow(attrsTable, map, cols, 0xa, false);
        } else {
            attrs |= lastRow(attrsTable, map, cols, rows, true);
        }
        attrs &= 0xffff;
        m.motion.attributes(attrs);
        m.motion.carrierVx(0);
        m.motion.carrierVy(0);
        if (m.motion.testCarriersByte() == 0) {
            return m.motion.attributes();
        }
        solids(bubba.px(), m.motion.testY(), 1);
        attrs = m.motion.attributes();
        int side = (short) bubba.onSide();
        if (side != 0) {
            if (side > 0) {
                attrs |= bubba.carrier().flags() & 0x240;
            }
            m.motion.attributes(attrs);
            return attrs;
        }
        if ((short) bubba.pvy() < 0) {
            return m.motion.attributes();
        }
        m.motion.testCarriersByte(0);
        int ty = m.motion.testY();
        if ((stix.solidity() & 2) != 0) {
            int stixLeft = (short) (((short) stix.direction() >= 8 ? -10 : -22) + stix.px());
            int dx = (short) bubba.px() - stixLeft;
            if (dx >= 0 && (short) dx <= 0x20) {
                int dy = (short) ty - (short) stix.py();
                if (dy >= 0 && (short) dy - (short) bubba.pvy() <= 0) {
                    bubba.landed(0xff);
                    bubba.onStix(0xff);
                    bubba.carrierRef(stix.address);
                    m.motion.carrierTop(stix.py() + 1);
                    m.motion.carrierVx(stix.vx());
                    m.motion.carrierVy(stix.vy());
                    return m.motion.attributes();
                }
            }
        }
        // 0xCF7A: the objects that carry (+$83 bit 1), active then big ones
        int bx0 = (short) (bubba.px() + bubba.boxX());
        int bx1 = (short) (bx0 + bubba.boxWidth());
        int bottom = (short) (ty + bubba.boxY() + bubba.boxHeight());
        Actor carrier = null;
        int best = (short) m.motion.carrierTop(); // a6: the highest top so far (as Bubba's y)
        for (int list : new int[]{0x17514, 0x17596}) {
            int n = r16(list);
            for (int i = 0; i < n; i++) {
                Actor o = m.actor(r32(list + 2 + 4 * i));
                if ((o.solidity() & 2) == 0) {
                    continue;
                }
                int top = (short) (o.py() + o.boxY());
                if (top > (short) best) {
                    continue;
                }
                int left = (short) (o.px() + o.boxX());
                if (bx1 <= left) {
                    continue;
                }
                if (bx0 >= (short) (left + o.boxWidth())) {
                    continue;
                }
                int d = (short) (bottom - top);
                if (d < 0) {
                    continue;
                }
                if ((short) (d + o.pvy()) > (short) bubba.pvy()) {
                    continue;
                }
                best = (short) (top - bubba.boxY() - bubba.boxHeight() + 1);
                carrier = o;
            }
        }
        bubba.carrierRef(carrier == null ? 0 : carrier.address);
        if (carrier != null) {
            m.motion.attributes(m.motion.attributes() | (carrier.flags() & 0x240));
            m.motion.carrierTop(best);
            bubba.landed(0xff);
            m.motion.carrierVy(carrier.vy());
            m.motion.carrierVx(carrier.vx());
        }
        return m.motion.attributes();
    }

    /**
     * 0xCE9A loop: the last row of blocks, the attribute bits of {@code mask} kept only when all
     * set (slopes); {@code cols} dbra count, the loop entered at its body or at the dbra.
     */
    private int lastRow(int attrsTable, int map, int cols, int mask, boolean enterBody) {
        int n = (cols & 0xffff) + (enterBody ? 1 : 0);
        int attrs = 0;
        mask &= 0xffff;
        for (int k = 0; k < n; k++) {
            int a = r16(attrsTable + r16(map));
            map += 2;
            if ((a & mask) == mask) {
                a -= mask;
            }
            attrs |= a;
        }
        return attrs & 0xffff;
    }
}
