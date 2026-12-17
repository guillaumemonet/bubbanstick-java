package bubba.game;

import bubba.world.Actor;
import bubba.world.Stix;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * 0xF9A2: collisions between solid objects. Exact port.
 * <p>
 * The solid objects are the list $1767A, plus Stix ($10988) while he is planted (+$83 bit 7,
 * his box then set to x-2 (x-30 when facing left) width $20). Every active object with +$83
 * bit 7 is tested against them: falling onto one, it lands (+$48 = carrier, +$6B, +$69 for
 * Stix, its +$40 = the carrier's x velocity); hitting one from below stops its rise (+$6A);
 * from the side it is pushed out (+$9E = side, both objects).
 */
final class SolidObjects {

    private static final int LIST = 0x1767a;

    private SolidObjects() {
    }

    static void register(Map<Integer, Ports.Port> ports) {
        ports.put(0xf9a2, SolidObjects::run);
    }

    private static int w(GameMemory m, int a) {
        return (short) m.read16(a);
    }

    static void run(M68k c) {
        GameMemory m = c.mem;
        int count = m.read16(LIST);
        if ((m.stix.solidity() & 0x80) != 0) {
            m.stix.boxX((short) m.stix.direction() >= 8 ? 0xfffe : 0xffe2);
            m.stix.boxWidth(0x20);
            m.write32(LIST + 2 + 4 * count, Stix.ADDRESS);
            count = (count + 1) & 0xffff;
        }
        if (count == 0) {
            return;
        }
        int n = m.read16(0x17514);
        for (int i = 0; i < n; i++) {
            Actor o = m.actor(m.read32(0x17516 + 4 * i));
            if ((o.solidity() & 0x80) == 0) {
                continue;
            }
            object(m, o, count);
        }
    }

    private static void object(GameMemory m, Actor o, int count) {
        int x0 = (short) ((short) o.px() + (short) o.boxX());
        int x1 = (short) (x0 + (short) o.boxWidth());
        int y0 = (short) ((short) o.py() + (short) o.boxY());
        int y1 = (short) (y0 + (short) o.boxHeight());
        for (int j = 0; j < count; j++) {
            Actor s = m.actor(m.read32(LIST + 2 + 4 * j));
            if (s == o) {
                continue;
            }
            int left = (short) ((short) s.px() + (short) s.boxX());
            if (x1 <= left) {
                continue;
            }
            int right = (short) (left + (short) s.boxWidth());
            if (x0 >= right) {
                continue;
            }
            int top = (short) ((short) s.py() + (short) s.boxY());
            if (y1 <= top) {
                continue;
            }
            int bottom = (short) (top + (short) s.boxHeight());
            if (y0 >= bottom) {
                continue;
            }
            int oTop = (short) ((short) o.py() + (short) o.boxY());
            if (top > oTop) { // lands on s
                int d4 = (short) (y1 - top - 1);
                Actor carrier = s;
                while (carrier.carried() != 0) {
                    carrier = carrier.carrier();
                }
                d4 = (short) (d4 + (short) carrier.pvy());
                if (d4 <= (short) o.pvy()) {
                    o.carrierRef(s.address);
                    boolean stix = s == m.stix;
                    o.mark69(stix ? 0xff : 0);
                    if (!stix) {
                        o.carried(0xff);
                    }
                    s.bumped(0xff);
                    int y = top - (short) o.boxY() - (short) o.boxHeight();
                    o.carryX(s.vx());
                    o.landed(0xff);
                    o.vy(0x10000);
                    o.y((y & 0xffff) << 16);
                    return;
                }
            } else { // under s
                int d4 = (short) (y0 - bottom + 1);
                d4 = (short) (d4 + (short) s.pvy());
                if (d4 >= (short) o.pvy()) {
                    if (o.landed() != 0) {
                        return;
                    }
                    int y = bottom - (short) o.boxY();
                    o.vy(0);
                    o.bumped(0xff);
                    o.y((y & 0xffff) << 16);
                    return;
                }
            }
            // 0xFAD8: from the side
            int dv = o.vx() - s.vx();
            int x;
            if (dv >= 0) {
                if ((byte) s.wallHit() > 0) {
                    return;
                }
                if ((short) ((dv >> 16) + 1 - x1 + left) < 0) {
                    continue;
                }
                x = left - (short) o.boxWidth() - (short) o.boxX();
                o.wallHit(1);
                s.wallHit(0xff);
            } else {
                if ((byte) s.wallHit() < 0) {
                    return;
                }
                if ((short) ((dv >> 16) - 1 - x0 + left + (short) s.boxWidth()) > 0) {
                    continue;
                }
                x = left + (short) s.boxWidth() - (short) o.boxX();
                o.wallHit(0xff);
                s.wallHit(1);
            }
            o.x((x & 0xffff) << 16);
            o.vx(0);
            return;
        }
    }
}
