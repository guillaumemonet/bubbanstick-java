package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * 0x9EFA: Bubba's state machine, once per logic frame, and its epilogue 0x9FD8. Exact port.
 * <p>
 * State word $BDA4 (offset into the handler table 0xA014), sub-state +$4E. The joystick byte
 * $8269 is first passed to the input routine (L_0833E), or replaced by a scripted one while
 * $BDA2 &gt; 0 ($BDA1, $BDA0 set at the end). Before the handler: Stix control (+$114 = 4 when
 * fire is held long enough, +$5A counter, 0xA8E6 / 0xA970 throw), and the out-of-the-map check
 * (0xADDE) or the special mode +$1BA (0xB6FC). The handler gets the joystick byte and the
 * sub-state and returns the new sub-state ({@link HeroHandlers#handle}); the original also loads
 * the condition codes from the joystick byte, the handlers test the byte's bits.
 * <p>
 * Epilogue: +$4E = sub-state, +$52 = joystick, +$3A (invulnerability) counted down, pending
 * state $2C when $BDA0 and $BDC6, then the animation frame +$50 from the tables 0xA04C.
 */
final class HeroStates {

    private static final int H = HeroHandlers.HERO;
    private static final int STATE = HeroHandlers.STATE;

    private HeroStates() {
    }

    static void register(Map<Integer, Ports.Port> ports) {
        ports.put(0x9efa, c -> {
            frame(c);
            Calls.scramble(c);
        });
        // a1 = Bubba, a0 = the work area (state word at -2), d1 = sub-state
        ports.put(0x9fd8, c -> {
            epilogue(c.mem, c.a[1], c.a[0] - 2, c.d[1]);
            Calls.scramble(c);
        });
    }

    /** 0x9EFA. */
    static void frame(M68k c) {
        GameMemory m = c.mem;
        if ((short) m.read16(0xbda2) > 0) {
            // 0x9EEA: scripted joystick
            int t = (m.read16(0xbda2) - 1) & 0xffff;
            m.write16(0xbda2, t);
            m.write8(0xbda0, t == 0 ? 0xff : 0);
            m.write8(0x8269, m.read8(0xbda1));
        } else {
            // the input routine (0x6CD8: none): d0 = joystick byte, a1 = $8346, a0 = $BDA4
            int input = m.read32(0x833e);
            Calls.scramble(c);
            c.d[0] = m.read8(0x8269);
            c.a[0] = STATE;
            c.a[1] = 0x833e + 8;
            c.a[2] = input;
            Calls.call(c, input);
        }
        // 0x9F10
        int state = m.read16(STATE);
        m.write8(H + 0x55, m.read8(H + 0x54));
        int sub = (short) m.read16(H + 0x4e);
        int joy = m.read8(0x8269);
        if (m.read8(H + 0x1ba) != 0) {
            epilogue(m, H, STATE, HeroHandlers.teleportStart(c, joy, sub));
            return;
        }
        if (state != 0x14 && state != 0x12 && state != 0x24
                && (short) (m.read16(H + 6) - 0x30 - m.read16(0x10a5e)) >= 0) {
            epilogue(m, H, STATE, HeroHandlers.intoWater(c, joy, sub)); // fell out of the map
            return;
        }
        // 0x9F50: Stix
        int action = 0; // 1 = throw (0xA8E6), 2 = hit (0xA970)
        if ((m.read8(H + 0x56) & 0x80) == 0) {
            if (joy >= 0x40 && 4 < (short) m.read16(H + 0x114)) {
                int was = m.read16(H + 0x114);
                m.write16(H + 0x114, 4);
                m.write8(H + 0x5a, 0);
                m.write8(H + 0xfb, m.read8(H + 0xfb) & ~2);
                boolean clear = true;
                if (was == 6) {
                    int held = m.read32(H + 0xbc);
                    if (held == 0) {
                        clear = false;
                    } else {
                        m.write8(held + 0x9c, 0);
                    }
                }
                if (clear) {
                    m.write32(H + 0xbc, 0);
                }
            }
        } else if ((m.read8(H + 0x5b) & 0x80) == 0) {
            if (m.read8(0x827d) != 0) {
                if ((joy & 0x80) != 0) {
                    action = 1;
                } else if ((joy & 0x40) != 0) {
                    action = 2;
                }
            } else if ((joy & 0x80) != 0) {
                int n = (m.read8(H + 0x5a) + 1) & 0xff;
                m.write8(H + 0x5a, n);
                if ((byte) n >= 6) {
                    m.write8(H + 0x5a, 0);
                    action = 2;
                }
            } else if ((byte) m.read8(H + 0x5a) > 0) {
                m.write8(H + 0x5a, 0);
                action = 1;
            }
        }
        if (action == 1) {
            sub = HeroHandlers.throwStix(c, joy, sub);
        } else if (action == 2) {
            sub = HeroHandlers.hitWithStix(c, joy, sub);
        } else {
            // 0x9FCE: the handler of the state (relative offsets from 0xA014)
            sub = HeroHandlers.handle(c, 0xa014 + (short) m.read16(0xa014 + (short) state), joy, sub);
        }
        epilogue(m, H, STATE, sub);
    }

    /** 0x9FD8: the sub-state stored, the animation frame of the state / sub-state. */
    static void epilogue(GameMemory m, int hero, int stateWord, int sub) {
        m.write16(hero + 0x4e, sub);
        m.write8(hero + 0x52, m.read8(0x8269));
        if ((short) m.read16(hero + 0x3a) > 0) {
            m.write16(hero + 0x3a, m.read16(hero + 0x3a) - 1);
        }
        int state = m.read16(stateWord);
        if (m.read8(stateWord - 4) != 0) { // $BDA0: end of the scripted joystick
            m.write8(stateWord - 4, 0);
            if (m.read32(stateWord + 0x22) != 0) { // $BDC6: a pending action
                m.write16(stateWord, 0x2c);
            }
        }
        int frames = m.read16(0xa04c + (short) state);
        m.write16(hero + 0x50, m.read16(0xa04c + 0x38 + (short) (frames + sub)));
    }
}
