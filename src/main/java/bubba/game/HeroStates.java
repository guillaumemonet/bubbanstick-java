package bubba.game;

import bubba.cpu.GameMemory;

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

    private HeroStates() {
    }

    /** 0x9EFA. */
    static void frame(GameMemory m) {
        if ((short) m.heroState.scriptTime() > 0) {
            // 0x9EEA: scripted joystick
            int t = (m.heroState.scriptTime() - 1) & 0xffff;
            m.heroState.scriptTime(t);
            m.heroState.scriptEnded(t == 0 ? 0xff : 0);
            m.screen.joystick(m.heroState.scriptJoystick());
        } // else the input routine $833E (0x6CD8: none)
        // 0x9F10
        int state = m.heroState.state();
        m.bubba.facingLeft(m.bubba.lastFacing());
        int sub = (short) m.bubba.subState();
        int joy = m.screen.joystick();
        if (m.status.teleport() != 0) {
            epilogue(m, HeroHandlers.teleportStart(m, joy, sub));
            return;
        }
        if (state != 0x14 && state != 0x12 && state != 0x24
                && (short) (m.bubba.py() - 0x30 - m.level.surfacePy()) >= 0) {
            epilogue(m, HeroHandlers.intoWater(m, joy, sub)); // fell out of the map
            return;
        }
        // 0x9F50: Stix
        int action = 0; // 1 = throw (0xA8E6), 2 = hit (0xA970)
        if ((m.bubba.holdsStix() & 0x80) == 0) {
            if (joy >= 0x40 && 4 < (short) m.stix.phaseState()) {
                int was = m.stix.phaseState();
                m.stix.phaseState(4);
                m.bubba.fireTimer(0);
                m.stix.solidity(m.stix.solidity() & ~2);
                boolean clear = true;
                if (was == 6) {
                    int held = m.stix.target();
                    if (held == 0) {
                        clear = false;
                    } else {
                        m.actor(held).stuckByStix(0);
                    }
                }
                if (clear) {
                    m.stix.target(0);
                }
            }
        } else if ((m.bubba.noThrow() & 0x80) == 0) {
            if (m.screen.locked() != 0) {
                if ((joy & 0x80) != 0) {
                    action = 1;
                } else if ((joy & 0x40) != 0) {
                    action = 2;
                }
            } else if ((joy & 0x80) != 0) {
                int n = (m.bubba.fireTimer() + 1) & 0xff;
                m.bubba.fireTimer(n);
                if ((byte) n >= 6) {
                    m.bubba.fireTimer(0);
                    action = 2;
                }
            } else if ((byte) m.bubba.fireTimer() > 0) {
                m.bubba.fireTimer(0);
                action = 1;
            }
        }
        if (action == 1) {
            sub = HeroHandlers.throwStix(m, joy, sub);
        } else if (action == 2) {
            sub = HeroHandlers.hitWithStix(m, joy, sub);
        } else {
            // 0x9FCE: the handler of the state (relative offsets from 0xA014)
            sub = HeroHandlers.handle(m, 0xa014 + (short) m.read16(0xa014 + (short) state), joy, sub);
        }
        epilogue(m, sub);
    }

    /** 0x9FD8: the sub-state stored, the animation frame of the state / sub-state. */
    static void epilogue(GameMemory m, int sub) {
        m.bubba.subState(sub);
        m.bubba.joystick(m.screen.joystick());
        if ((short) m.bubba.timer() > 0) {
            m.bubba.timer(m.bubba.timer() - 1);
        }
        int state = m.heroState.state();
        if (m.heroState.scriptEnded() != 0) {
            m.heroState.scriptEnded(0);
            if (m.heroWork.pendingAction() != 0) {
                m.heroState.state(0x2c);
            }
        }
        int frames = m.read16(0xa04c + (short) state);
        m.bubba.frame(m.read16(0xa04c + 0x38 + (short) (frames + sub)));
    }
}
