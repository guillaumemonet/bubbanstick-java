package bubba.game;

import bubba.world.Actor;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * 0xF04E: update of the big objects (platforms, lifts, doors...), list $17596. Exact port.
 * <p>
 * Flags byte +$6E: bit 7 = trigger zones off, 6 = destroy after the script, 5 = waiting for the
 * other state, 4 = one-shot, 3 = frozen (no script, velocity 0). +$70 = action on trigger
 * (multiple of 4). +$72..+$85 = the other state (animation, script, 2 swapped words) exchanged
 * with +$0C/+$10 by {@link #swap}.
 */
final class BigObjects {

    private static final int LIST = 0x17596, JUMPED = 0xdc8e;

    private BigObjects() {
    }

    static void register(Map<Integer, Ports.Port> ports) {
        ports.put(0xf04e, BigObjects::update);
    }

    static void update(M68k c) {
        GameMemory m = c.mem;
        int n = m.read16(LIST);
        for (int i = 0; i < n; i++) { // bra to the dbra: n objects
            one(c, m, m.actor(m.read32(LIST + 2 + 4 * i)));
        }
    }

    private static void one(M68k c, GameMemory m, Actor o) {
        if ((o.triggerFlags() & 0x08) != 0) {
            o.vx(0);
            o.vy(0);
        } else {
            while (true) {
                o.phase(o.phase() + 2);
                m.write8(JUMPED, 0);
                if (o.behaviour() <= 0) {
                    break;
                }
                BehaviourPort.engineBig(c, o);
                if (m.read8(JUMPED) == 0) {
                    break;
                }
                int f = o.triggerFlags();
                if ((f & 0x40) != 0) {
                    kill(c, m, o);
                    return;
                }
                if ((f & 0x20) == 0) {
                    continue;
                }
                f = o.triggerFlags();
                if ((f & 0x10) != 0) {
                    o.triggerFlags(f & ~0x10);
                } else {
                    o.triggerFlags(f & ~0x20);
                }
                int act = o.triggerAction();
                if (act == 0x2c) {
                    o.triggerFlags(o.triggerFlags() & ~0x80);
                }
                if (act == 0x14) {
                    o.triggerFlags(o.triggerFlags() | 0x40);
                }
                swap(m, o);
                return;
            }
            o.dx(o.px() - m.bubba.px());
            o.dy(o.py() - m.bubba.py());
            AnimPort.run(c, o);
        }
        // 0xF0EA: trigger zones
        int f = o.triggerFlags();
        if ((f & 0x80) != 0) {
            return;
        }
        int act = o.triggerAction();
        if ((f & 0x20) != 0 && act == 0x20) {
            return;
        }
        if (!ObjectLife.zones(m, o.record(), o)) {
            switch (act) {
                case 0x24 -> clear(m, o, 0x08);
                case 0x34 -> set(m, o, 0x08);
                case 0x1c -> kill(c, m, o);
                case 0x30 -> {
                    set(m, o, 0xc0);
                    swap(m, o);
                }
                default -> {
                }
            }
            return;
        }
        switch (act) { // jump table 0xF182
            case 0x00 -> o.triggerFlags(o.triggerFlags() ^ 0x08);
            case 0x04, 0x10, 0x28 -> set(m, o, 0x20);
            case 0x08, 0x14 -> set(m, o, 0xa0);
            case 0x0c -> kill(c, m, o);
            case 0x18 -> {
                set(m, o, 0xc0);
                swap(m, o);
            }
            case 0x20 -> set(m, o, 0x30);
            case 0x24 -> set(m, o, 0x08);
            case 0x2c -> {
                set(m, o, 0xa0);
                swap(m, o);
            }
            case 0x34 -> clear(m, o, 0x08);
            case 0x1c, 0x30 -> {
            }
            default -> throw new IllegalStateException(String.format("big object action $%X", act));
        }
    }

    private static void set(GameMemory m, Actor o, int bits) {
        o.triggerFlags(o.triggerFlags() | bits);
    }

    private static void clear(GameMemory m, Actor o, int bits) {
        o.triggerFlags(o.triggerFlags() & ~bits);
    }

    /** 0xF176. */
    private static void kill(M68k c, GameMemory m, Actor o) {
        o.kind(4);
        ObjectLoop.destroyLater(m, o);
    }

    /** 0xF150: exchange the two states, the new one starts. */
    private static void swap(GameMemory m, Actor o) {
        int d0 = o.otherAnimation(), d1 = o.otherBehaviour(), d2 = o.other7a();
        int d3 = o.other7e(), d4 = o.flagsLong();
        d4 = (d4 << 16) | (d4 >>> 16);
        o.otherAnimation(d2);
        o.otherBehaviour(d3);
        o.other7a(d0);
        o.other7e(d1);
        o.flagsLong(d4);
        o.animation(d2);
        o.behaviour(d3);
        o.animationTimer(0);
        o.step(0);
    }
}
