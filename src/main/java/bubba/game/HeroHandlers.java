package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Handlers of Bubba's state machine (table 0xA014, called by 0x9EFA), exact ports.
 * <p>
 * Data flow of the original: a handler gets the joystick byte in d0 (C = up, V = down,
 * Z = left, N = right, X = $10 in the condition codes too; the ports test the bits of the byte),
 * the sub-state +$4E in d1, a0 = the work area $BDA6 (state word at -2) and a1 = Bubba. It
 * returns the new sub-state in d1, which the epilogue 0x9FD8 stores. Here one handler run is an
 * object holding the joystick byte and the sub-state ({@link #joy}, {@link #sub}); the work area
 * and Bubba are fixed addresses. The joystick byte is changed by some handlers on purpose
 * (landing clears "up", the swim stroke ignores the directions).
 * <p>
 * Work area at $BDA6: +0 timer, +2 counter, +4 animation script pointer, +8 delay,
 * +$A / +$B last idle animations, +$C previous state, +$E its sub-state / flag, +$10 timer,
 * +$12.. Stix offsets.
 */
final class HeroHandlers {

    static final int HERO = 0x10910;
    static final int STATE = 0xbda4;
    static final int WORK = 0xbda6;
    private static final int STIX = 0x10988;
    private static final int H = HERO, W = WORK;

    /** Joystick bits (the byte $8269). */
    private static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8, FIRE = 0x80;

    private final M68k c;
    private final GameMemory m;
    /** The joystick byte (d0 of the original). */
    private int joy;
    /** The sub-state (d1 of the original, a word), what the handler returns. */
    private int sub;

    private HeroHandlers(M68k c, int joy, int sub) {
        this.c = c;
        this.m = c.mem;
        this.joy = joy & 0xff;
        this.sub = (short) sub;
    }

    // ------------------------------------------------------------------ hooks

    /** A handler hook: joystick d0, sub-state d1 in; d1 out (with a0 / a1 as the epilogue wants). */
    private static void handler(Map<Integer, Ports.Port> ports, int addr, Consumer<HeroHandlers> body) {
        ports.put(addr, c -> {
            HeroHandlers x = new HeroHandlers(c, c.d[0], c.d[1]);
            body.accept(x);
            Calls.scramble(c);
            c.d[1] = x.sub & 0xffff;
            c.a[0] = W;
            c.a[1] = H;
        });
    }

    /** An entry of 0x9EFA that ends through the epilogue itself (it pushed 0x9FD8). */
    private static void ending(Map<Integer, Ports.Port> ports, int addr, Consumer<HeroHandlers> body) {
        ports.put(addr, c -> {
            HeroHandlers x = new HeroHandlers(c, c.d[0], c.d[1]);
            body.accept(x);
            HeroStates.epilogue(c.mem, H, STATE, x.sub);
            Calls.scramble(c);
        });
    }

    static void register(Map<Integer, Ports.Port> ports) {
        handler(ports, 0xa3b2, HeroHandlers::state00);
        handler(ports, 0xa54a, HeroHandlers::state02);
        handler(ports, 0xa6c4, HeroHandlers::state04);
        handler(ports, 0xa706, HeroHandlers::state06);
        handler(ports, 0xa9f4, HeroHandlers::state08);
        handler(ports, 0xaa88, HeroHandlers::state0a);
        handler(ports, 0xabe6, HeroHandlers::state0c);
        handler(ports, 0xacae, HeroHandlers::state0e);
        handler(ports, 0xacc6, HeroHandlers::state10);
        handler(ports, 0xad08, HeroHandlers::state12);
        handler(ports, 0xae38, HeroHandlers::state14);
        handler(ports, 0xb028, HeroHandlers::state16);
        handler(ports, 0xb094, HeroHandlers::state18);
        handler(ports, 0xb1d8, HeroHandlers::state1a);
        handler(ports, 0xb248, HeroHandlers::state1c);
        handler(ports, 0xb298, HeroHandlers::state1e);
        handler(ports, 0xb2ca, HeroHandlers::state20);
        handler(ports, 0xb2fe, HeroHandlers::state22);
        handler(ports, 0xb35c, HeroHandlers::state24);
        handler(ports, 0xb736, HeroHandlers::state26);
        handler(ports, 0xb8ae, HeroHandlers::state28);
        handler(ports, 0xb97e, HeroHandlers::state2a);
        handler(ports, 0xba36, HeroHandlers::state2c);
        handler(ports, 0xba46, HeroHandlers::state2e);
        handler(ports, 0xbb3e, HeroHandlers::state30);
        handler(ports, 0xbbc4, HeroHandlers::state32);
        handler(ports, 0xbc3e, HeroHandlers::state34);
        handler(ports, 0xbd34, HeroHandlers::state36);
        handler(ports, 0xb966, HeroHandlers::joyJump);
        handler(ports, 0xb96e, HeroHandlers::levelEndStart);
        ending(ports, 0xadde, HeroHandlers::intoWater);
        ending(ports, 0xa8e6, HeroHandlers::throwStix);
        ending(ports, 0xa970, HeroHandlers::hitWithStix);
        ending(ports, 0xb6fc, HeroHandlers::teleportStart);
        ports.put(0xbdea, c -> { // d7 = Stix's new state
            releaseStix(c, c.d[7]);
            Calls.scramble(c);
        });
        ports.put(0xf7fe, c -> {
            stixHits(c, c.a[1]);
            Calls.scramble(c);
        });
    }

    // ------------------------------------------------------------------ entries from Java

    /**
     * Runs the handler at {@code addr} (an entry of the table 0xA014) for the joystick byte and
     * the sub-state; returns the new sub-state.
     */
    static int handle(M68k c, int addr, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(c, joy, sub);
        switch (addr) {
            case 0xa3b2 -> x.state00();
            case 0xa54a -> x.state02();
            case 0xa6c4 -> x.state04();
            case 0xa706 -> x.state06();
            case 0xa9f4 -> x.state08();
            case 0xaa88 -> x.state0a();
            case 0xabe6 -> x.state0c();
            case 0xacae -> x.state0e();
            case 0xacc6 -> x.state10();
            case 0xad08 -> x.state12();
            case 0xae38 -> x.state14();
            case 0xb028 -> x.state16();
            case 0xb094 -> x.state18();
            case 0xb1d8 -> x.state1a();
            case 0xb248 -> x.state1c();
            case 0xb298 -> x.state1e();
            case 0xb2ca -> x.state20();
            case 0xb2fe -> x.state22();
            case 0xb35c -> x.state24();
            case 0xb736 -> x.state26();
            case 0xb8ae -> x.state28();
            case 0xb97e -> x.state2a();
            case 0xba36 -> x.state2c();
            case 0xba46 -> x.state2e();
            case 0xbb3e -> x.state30();
            case 0xbbc4 -> x.state32();
            case 0xbc3e -> x.state34();
            case 0xbd34 -> x.state36();
            default -> x.callOriginal(addr);
        }
        return x.sub;
    }

    /** 0xADDE (from 0x9EFA: below the map); returns the sub-state for the epilogue. */
    static int intoWater(M68k c, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(c, joy, sub);
        x.intoWater();
        return x.sub;
    }

    /** 0xA8E6 (from 0x9EFA: fire released); returns the sub-state for the epilogue. */
    static int throwStix(M68k c, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(c, joy, sub);
        x.throwStix();
        return x.sub;
    }

    /** 0xA970 (from 0x9EFA: fire held); returns the sub-state for the epilogue. */
    static int hitWithStix(M68k c, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(c, joy, sub);
        x.hitWithStix();
        return x.sub;
    }

    /** 0xB6FC (from 0x9EFA when +$1BA is set); returns the sub-state for the epilogue. */
    static int teleportStart(M68k c, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(c, joy, sub);
        x.teleportStart();
        return x.sub;
    }

    /** 0xA652 for the level start: Bubba standing (state 0); returns the sub-state. */
    static int standing(M68k c) {
        HeroHandlers x = new HeroHandlers(c, 0, 0);
        x.stand();
        return x.sub;
    }

    /** 0xB96E for the level start with the end-of-level flag: jump of joy; returns the sub-state. */
    static int levelEndStart(M68k c) {
        HeroHandlers x = new HeroHandlers(c, 0, 0);
        x.levelEndStart();
        return x.sub;
    }

    // ------------------------------------------------------------------ memory, joystick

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

    private boolean up() {
        return (joy & UP) != 0;
    }

    private boolean down() {
        return (joy & DOWN) != 0;
    }

    private boolean left() {
        return (joy & LEFT) != 0;
    }

    private boolean right() {
        return (joy & RIGHT) != 0;
    }

    private boolean facingLeft() {
        return (r8(H + 0x55) & 0x80) != 0;
    }

    private boolean onGround() {
        return r8(H + 0x72) != 0;
    }

    /** not.b $4C(a1): the animation toggle; true on the frames it ends at 0 (the frame advances). */
    private boolean tick() {
        int v = ~r8(H + 0x4c) & 0xff;
        w8(H + 0x4c, v);
        return (v & 0x80) == 0;
    }

    /** subq.w #1 on a word; returns the new value, signed. */
    private int decrement(int a) {
        int t = (short) (r16(a) - 1);
        w16(a, t);
        return t;
    }

    /** The sub-state + n (a word). */
    private void advance(int n) {
        sub = (short) (sub + n);
    }

    // ------------------------------------------------------------------ calls out of the group

    /** 0x7BC8: sound n, period added, from the object obj (position: volume and side). */
    static void sound(M68k c, int n, int period, int obj) {
        Calls.scramble(c);
        c.d[0] = n & 0xffff;
        c.d[1] = period & 0xffff;
        c.a[5] = obj;
        Calls.call(c, 0x7bc8);
    }

    /** 0xAAD0 (0xAACE: period 0): a sound from Bubba. */
    private void sound(int n, int period) {
        sound(c, n, period, H);
    }

    /** 0xFB58: effect (particles) of the given type at the object. */
    private void effect(int type, int obj) {
        Calls.scramble(c);
        c.d[0] = type;
        c.a[5] = obj;
        Calls.call(c, 0xfb58);
    }

    /** 0x107B2: a new object of definition n at Bubba. */
    private void spawn(int n) {
        Calls.scramble(c);
        c.d[0] = n;
        c.a[5] = H;
        Calls.call(c, 0x107b2);
    }

    /** 0x79EE: palette fade of the colour list by the routine. */
    private void fade(int routine, int list) {
        Calls.scramble(c);
        c.a[0] = routine;
        c.a[1] = list;
        Calls.call(c, 0x79ee);
    }

    /** A pending action ($BDC6) that is none of the known ones: the original code, registers in / out. */
    private void callOriginal(int addr) {
        Calls.scramble(c);
        c.d[0] = joy;
        c.d[1] = sub & 0xffff;
        c.a[0] = W;
        c.a[1] = H;
        Calls.call(c, addr);
        sub = (short) c.d[1];
    }

    // ------------------------------------------------------------------ shared

    /** 0xA318: new state (+$6C = walking, +$5B from the bit table 0xA340). */
    private void setState(int state) {
        state &= 0xffff;
        w16(H + 0x4c, 0);
        w16(H + 0x5a, 0);
        w8(H + 0x6c, state == 2 ? 0xff : 0);
        w16(STATE, state);
        int half = state >>> 1;
        boolean bit = (r8(0xa340 + (short) (half >>> 3)) & (1 << (half & 7))) != 0;
        w8(H + 0x5b, bit ? 0xff : 0);
    }

    /** 0xA510: x speed towards 0 by $7BB4. */
    private void brake() {
        int v = r32(H + 0x28);
        if (v < 0) {
            v += 0x7bb4;
            w32(H + 0x28, v < 0 ? v : 0);
        } else {
            v -= 0x7bb4;
            w32(H + 0x28, v >= 0 ? v : 0);
        }
    }

    /** 0xA540: turning (state 4), the current state kept in the work area. */
    private void turn() {
        w16(W, r16(STATE));
        setState(4);
    }

    /** 0xA674: jump (up pressed). */
    private void jumpUp() {
        sub = 0;
        startJump(0xff001078);
    }

    /** 0xA67C: state 6 with the phases long (+0) and the x speed limits (+4 / +8). */
    private void startJump(int phases) {
        int limit = (r8(H + 0x57) & 0x80) != 0 ? 0x60000 : 0x40000;
        w32(W, phases);
        w32(W + 4, limit);
        w32(W + 8, -limit);
        setState(6);
    }

    /** 0xA6A8: in the air (no ground). */
    private void fall() {
        if (s16(H + 0x2c) < 0) {
            sub = 2;
            startJump(0x1078);
        } else {
            sub = 4;
            startJump(0x1001078);
        }
    }

    // ------------------------------------------------------------------ state 0: standing

    /** 0xA3B2. */
    void state00() {
        if (!onGround()) {
            fall();
            return;
        }
        if (left()) {
            if (!facingLeft()) {
                turnRound();
                return;
            }
            w32(H + 0x28, 0xfffe0000);
            startWalk();
            return;
        }
        if (right()) {
            if (facingLeft()) {
                turnRound();
                return;
            }
            w32(H + 0x28, 0x20000);
            startWalk();
            return;
        }
        if (up()) {
            jumpUp();
            return;
        }
        if (down()) {
            crouch();
            return;
        }
        if (r8(0x108e9) != 0) {
            int right = s16(H + 2) > 0x230 ? 0xff : 0;
            if (((right ^ r8(H + 0x55)) & 0x80) != 0) {
                turnRound();
                return;
            }
            sub = 0;
            setState(0x36);
            return;
        }
        idle();
    }

    /** 0xA3DE. */
    private void startWalk() {
        w16(W, 6);
        sub = 2;
        boolean run = s16(W + 0xc) > 0;
        w8(H + 0x57, run ? 0xff : 0);
        if (run) {
            w16(W, 0);
            sub = 0x12;
        }
        w32(H + 0x28, facingLeft() ? -0x40000 : 0x40000);
        setState(2);
    }

    /** 0xA40A: turning round. */
    private void turnRound() {
        sub = 2;
        if (r32(H + 0x28) != 0) {
            turn();
            return;
        }
        setState(0xe);
    }

    /** 0xA440: no direction: idle animations. */
    private void idle() {
        if (s16(W + 0xc) > 0) {
            w16(W + 0xc, r16(W + 0xc) - 1);
        }
        int pushed = r8(0x10a67);
        if (pushed != 0) {
            int side = (pushed & 0x80) != 0 ? 0xff : 0;
            w8(0x10a67, 0);
            if (side == r8(H + 0x55)) {
                boolean push;
                if (side != 0) {
                    push = !(r32(H + 0x40) > 0xfffe0000);
                } else {
                    push = !(r32(H + 0x40) < 0x20000);
                }
                if (push) {
                    sub = 0x2e;
                    brake();
                    return;
                }
            }
        }
        if (sub == 0x2e) {
            sub = 0;
        }
        int t = decrement(W);
        if (t > 0) {
            brake();
            return;
        }
        if (t == 0) {
            w16(W + 2, r16(W + 2) + 1);
            int anim = r16(0x10894) & 6;
            if (anim == r8(W + 0xa)) {
                anim = (anim + 2) & 6;
            }
            while (true) {
                if (s16(W + 2) < 7) {
                    w8(W + 0xa, anim);
                    w8(W + 0xe, 0);
                    break;
                }
                if (anim == r8(W + 0xb) || (r8(H + 0x56) == 0 && anim == 2)) {
                    anim = (anim + 2) & 6;
                    continue;
                }
                w8(W + 0xb, anim);
                w16(W + 2, 0);
                anim += 8;
                w8(W + 0xe, 0xff);
                break;
            }
            w32(W + 4, 0xa344 + s16(0xa344 + anim));
            w8(W + 8, 0);
        }
        // 0xA4E6: animation script (frame, delay) pairs, 0 = end
        int delay = (byte) (r8(W + 8) - 1);
        w8(W + 8, delay);
        if (delay > 0) {
            brake();
            return;
        }
        int script = r32(W + 4);
        int frame = r8(script);
        sub = frame;
        if (frame == 0) {
            w16(W, ((r8(0x10894) & 0xff) >>> 2) + 0x19);
            brake();
            return;
        }
        w8(W + 8, r8(script + 1));
        sub = frame * 2;
        w32(W + 4, script + 2);
        brake();
    }

    // ------------------------------------------------------------------ state 2: walking

    /** 0xA54A. */
    void state02() {
        if (!onGround()) {
            fall();
            return;
        }
        int accel = 0x40000, decel = 0x40000, max = 0x40000;
        if ((r8(H + 0x57) & 0x80) != 0) { // running
            decel = 0x7bb4;
            accel = 2 * 0x7bb4;
            max = 0x80000;
        }
        if (up()) {
            jumpUp();
            return;
        }
        if (down()) {
            crouch();
            return;
        }
        int speed;
        if (left()) {
            max = -max;
            if (!facingLeft()) {
                turnWhileWalking();
                return;
            }
            speed = r32(H + 0x28);
            if (speed == 0) {
                speed = 0xfffe0000;
            } else {
                speed -= accel;
                if (speed < max) {
                    speed = max;
                }
            }
        } else if (right()) {
            if (facingLeft()) {
                turnWhileWalking();
                return;
            }
            speed = r32(H + 0x28);
            if (speed == 0) {
                speed = 0x20000;
            } else {
                speed += accel;
                if (speed > max) {
                    speed = max;
                }
            }
        } else {
            slowDown(decel);
            return;
        }
        // 0xA5C0
        if ((r8(H + 0x57) & 0x80) == 0 && s16(W) > 0) {
            w16(W, r16(W) - 1);
        }
        walk(speed);
    }

    /** 0xA530: turning round while walking. */
    private void turnWhileWalking() {
        int running = r8(H + 0x57);
        if ((running & 0x80) == 0) {
            w32(H + 0x28, 0);
        }
        sub = (short) (-2 * (byte) running);
        turn();
    }

    /** 0xA5D6: speed set, walk animation. */
    private void walk(int speed) {
        w32(H + 0x28, speed);
        if ((short) (r16(H + 6) - 0x10 - r16(0x10a5e)) >= 0) {
            w16(W, 6);
            w8(H + 0x57, 0);
        }
        if (!tick()) {
            return;
        }
        int first = 2, end = 0x12;
        if ((r8(H + 0x57) & 0x80) != 0) {
            first = 0x12;
            end = 0x1e;
        }
        advance(2);
        if (sub >= end) {
            sub = first;
        }
    }

    /** 0xA60E: no direction: slowing down. */
    private void slowDown(int decel) {
        int speed = r32(H + 0x28);
        boolean stop;
        if (speed >= 0) {
            speed -= decel;
            stop = speed <= 0x8000;
        } else {
            speed += decel;
            stop = speed >= 0xffff8000;
        }
        if (stop) {
            if (s16(W) > 0) {
                stand();
            } else {
                w16(W + 0xc, 4);
                standKeepingRun();
            }
            return;
        }
        // 0xA62A
        if ((r8(H + 0x57) & 0x80) == 0) {
            w16(W, 6);
            walk(speed);
            return;
        }
        int abs = speed < 0 ? -speed : speed;
        if (abs > 0x40000) {
            walk(speed);
            return;
        }
        w8(H + 0x57, 0);
        sub = 0;
        w8(H + 0x4c, 0xff);
        w16(W, 6);
        walk(speed);
    }

    /** 0xA652: standing again. */
    private void stand() {
        w16(W + 0xc, 0);
        standKeepingRun();
    }

    /** 0xA656: standing, the idle timer random. */
    private void standKeepingRun() {
        w32(H + 0x28, 0);
        w8(H + 0x57, 0);
        w32(W, 0);
        w16(W, r8(0x10894) + 0xfa);
        sub = 0;
        setState(0);
    }

    // ------------------------------------------------------------------ state 4: turning

    /** 0xA6C4. */
    void state04() {
        if (!tick()) {
            return;
        }
        w8(H + 0x55, ~r8(H + 0x55));
        afterTurn();
    }

    /** 0xA6CE: back to walking, standing or crouching after a turn / landing. */
    private void afterTurn() {
        int speed = r32(H + 0x28);
        if (speed < 0) {
            speed = -speed;
        }
        sub = 6;
        if (r16(W) == 0xc) {
            crouchKeeping();
            return;
        }
        if (speed <= 0x8000) {
            stand();
            return;
        }
        sub = 2;
        boolean run = speed > 0x40000;
        w8(H + 0x57, run ? 0xff : 0);
        if (run) {
            sub = 0x12;
        }
        w16(W, 6);
        setState(2);
    }

    // ------------------------------------------------------------------ state 6: jumping

    /** 0xA706. */
    void state06() {
        if (left()) {
            w8(H + 0x55, 0xff);
            int speed = r32(H + 0x28);
            if (speed == 0) {
                speed = 0xfffe0000;
            } else {
                int limit = r32(W + 8);
                if (speed < limit) {
                    brake();
                    jumpPhases();
                    return;
                }
                if (speed == limit) {
                    jumpPhases();
                    return;
                }
                speed -= 0x8000;
            }
            w32(H + 0x28, speed);
            jumpPhases();
            return;
        }
        if (!right()) {
            brake();
            jumpPhases();
            return;
        }
        w8(H + 0x55, 0);
        int speed = r32(H + 0x28);
        if (speed == 0) {
            speed = 0x20000;
        } else {
            int limit = r32(W + 4);
            if (speed > limit) {
                brake();
                jumpPhases();
                return;
            }
            if (speed == limit) {
                jumpPhases();
                return;
            }
            speed += 0x8000;
        }
        w32(H + 0x28, speed);
        jumpPhases();
    }

    /** 0xA756: the jump phases (+0 of the work area). */
    private void jumpPhases() {
        int phase = (byte) r8(W);
        if (phase < 0) {
            if (!tick()) {
                return;
            }
            if ((r8(W + 1) & 0x80) != 0) {
                w32(H + 0x2c, 0xfff00000);
            } else if (r8(H + 0x74) != 0) {
                w32(H + 0x2c, 0xfff70000);
            } else {
                w32(H + 0x2c, 0xfff44000);
            }
            w8(H + 0x72, 0);
            sub = 2;
            w8(W, r8(W) + 1);
            return;
        }
        if (phase == 0) {
            if (r32(H + 0x2c) <= 0xfffd0000) {
                return;
            }
            w8(W, r8(W) + 1);
        }
        // 0xA768
        if (phase == 2) {
            afterLanding();
            return;
        }
        if (onGround()) {
            land();
            return;
        }
        if (sub >= 0xc) {
            if (s16(H + 0x2c) >= 0) {
                return;
            }
            w8(W, 0);
            sub = 2;
            return;
        }
        if (!tick()) {
            return;
        }
        advance(2);
    }

    /** 0xA7C8: landing. */
    private void land() {
        w16(H + 0x16, 0xffc0);
        w16(H + 0x1a, 0x40);
        if (r16(0x108b6) == 0 && r8(0x10aba) != 0) {
            outOfEnergy();
            return;
        }
        joy &= ~UP;
        w8(W, r8(W) + 1);
        sound(7, 0);
        if (s16(H + 0x58) >= 0xc) {
            w16(W + 2, 0x418);
        }
        afterLanding();
    }

    /** 0xA7FE. */
    private void afterLanding() {
        if (!onGround()) {
            fall();
            return;
        }
        if (down()) {
            crouch();
            return;
        }
        if (up()) {
            jumpUp();
            return;
        }
        sub = 0;
        int v = (r16(W + 2) << 1) & 0xffff;
        w16(W + 2, v);
        if ((v & 0x8000) != 0) {
            afterTurn();
            return;
        }
        if ((r8(W + 3) & 0x80) == 0) {
            return;
        }
        sub = 0xe;
    }

    // ------------------------------------------------------------------ states 8 / A: Stix

    /** 0xA9F4: throwing Stix. */
    void state08() {
        if (!tick()) {
            return;
        }
        if (sub >= 0x20 && onGround() && r32(H + 0x28) == 0) {
            advance(-0x1e);
        }
        if (r16(W + 0x10) == 4) {
            sound(5, 0x8c);
        }
        advance(2);
        if (decrement(W + 0x10) <= 0) {
            endOfStixAction();
            return;
        }
        if (r16(W + 0x10) == 2) {
            w8(H + 0x56, 0);
            releaseStix(c, 0); // Stix leaves the hand
        }
    }

    /** 0xAA88: hitting with Stix. */
    void state0a() {
        if (tick()) {
            if (sub >= 0x2a && onGround()) {
                advance(-0x2a);
            }
            advance(2);
            if (decrement(W + 0x10) <= 0) {
                endOfStixAction();
                return;
            }
            w16(W + 0x18, r16(W + 0x18) - 1);
            if (r16(W + 0x18) == 1) {
                sound(5, 0);
            }
        }
        if (r16(W + 0x18) > 1) {
            return;
        }
        stixHits(c, H);
    }

    /** 0xAA46: end of the throw / hit, back to the state saved in +$C (sub-state +$E). */
    private void endOfStixAction() {
        boolean upHeld = (joy & UP) != 0;
        int state = r16(W + 0xc);
        sub = s16(W + 0xe);
        if (state == 0x10) {
            if (upHeld) {
                setState(state);
            } else {
                stand();
            }
            return;
        }
        if (state == 0) {
            stand();
            return;
        }
        if (state != 6) {
            setState(state);
            return;
        }
        if (s16(H + 0x2c) < 0) {
            w8(W, 0);
            sub = 2;
            setState(state);
            return;
        }
        if (!onGround()) {
            setState(state);
            return;
        }
        afterTurn();
    }

    // ------------------------------------------------------------------ state C: crouching

    /** 0xAB94. */
    private void crouch() {
        sub = 4;
        crouchKeeping();
    }

    /** 0xAB96: crouching, the x speed slowed by steps of +2 in the work area. */
    private void crouchKeeping() {
        w8(H + 0x72, 0xff);
        w32(H + 0x2c, r32(H + 0x60));
        w16(H + 0x16, 0xffe0);
        w16(H + 0x1a, 0x20);
        w16(W, 2);
        w16(W + 6, 1);
        int speed = r32(H + 0x28);
        boolean zero;
        if (speed < 0) {
            speed += 0x20000;
            zero = speed >= 0;
        } else {
            speed -= 0x20000;
            zero = speed <= 0;
        }
        if (zero) {
            speed = 0;
            w16(W + 6, r16(W + 6) + 1);
        }
        w32(W + 2, speed >> 2);
        setState(0xc);
    }

    /** 0xABE6. */
    void state0c() {
        while (true) {
            w8(H + 0x6c, 0);
            if (!onGround()) {
                fall();
                return;
            }
            if (sub == 0) {
                break;
            }
            boolean gettingDown = sub < 6;
            w8(H + 0x5b, gettingDown ? 0xff : 0);
            if (!gettingDown) {
                break;
            }
            // 0xAC4C: getting down
            if (r32(H + 0x28) != 0) {
                w32(H + 0x28, r32(H + 0x28) - r32(W + 2));
            }
            if (!tick()) {
                return;
            }
            advance(-2);
            if (decrement(W + 6) > 0) {
                return;
            }
            sub = 6;
        }
        if (!down() && !ceiling()) {
            // 0xAC8A: standing up
            w8(H + 0x5b, 0xff);
            w32(H + 0x28, 0);
            sub = 0x10;
            if (decrement(W) >= 0) {
                return;
            }
            w16(H + 0x16, 0xffc0);
            w16(H + 0x1a, 0x40);
            // the original loads the joystick into the condition codes, then these moves clear
            // C: the jump branch (0xACAA) is never taken
            stand();
            return;
        }
        if (left()) {
            if (!facingLeft()) {
                turnCrouching();
                return;
            }
            w32(H + 0x28, 0xfffe0000);
        } else if (right()) {
            if (facingLeft()) {
                turnCrouching();
                return;
            }
            w32(H + 0x28, 0x20000);
        } else {
            w32(H + 0x28, 0);
            sub = 0xe;
            return;
        }
        // 0xAC6E: crawling
        w8(H + 0x6c, 0xff);
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        if ((byte) r8(H + 0x4c) < 3) {
            return;
        }
        w8(H + 0x4c, 0);
        advance(2);
        if (sub < 0xe) {
            return;
        }
        sub = 6;
    }

    /** 0xAC42. */
    private void turnCrouching() {
        w32(H + 0x28, 0);
        sub = 4;
        turn();
    }

    /**
     * 0xAAE4: something above Bubba's head (map blocks with bit 0 on the 1 or 2 columns, or a
     * solid object)? True when blocked.
     */
    private boolean ceiling() {
        int width = r16(0x10a48);
        int row = ((short) (swap(r32(H + 6) + r32(H + 0x2c)) - 0x40)) >> 4;
        int x = r16(H + 2) + r16(H + 0x14);
        int col = (short) x >> 4;
        // mulu, then add.w twice: the low word only (the upper word of the product is kept and
        // the map words are then indexed with the whole long, as the original does)
        int offset = (row & 0xffff) * width;
        offset = sw(offset, offset + 2 * col);
        int columns = (x & 0xf) != 0 ? 2 : 1; // dbne count
        int map = offset + r32(0x10888);
        int attrs = r32(0x10890);
        int index = offset;
        for (int i = columns; i >= 0; i--) {
            index = sw(index, r16(map));
            map += 2;
            if ((r8(attrs + index + 1) & 1) != 0) {
                return true;
            }
            index = sw(index, r16(map - 2 + (short) width));
            if ((r8(attrs + index + 1) & 1) != 0) {
                return true;
            }
        }
        int x0 = (short) (r16(H + 0x14) + r16(H + 2));
        int y0 = (short) (-0x40 + r16(H + 6));
        int x1 = (short) (r16(H + 0x18) + x0);
        int y1 = (short) (0x20 + y0);
        int n = r16(0x1767a);
        for (int i = 0; i < n; i++) {
            int o = r32(0x1767c + 4 * i);
            int left = (short) (r16(o + 2) + r16(o + 0x14));
            if (x1 <= left) {
                continue;
            }
            if (x0 >= (short) (left + r16(o + 0x18))) {
                continue;
            }
            int top = (short) (r16(o + 6) + r16(o + 0x16));
            if (y1 <= top) {
                continue;
            }
            int bottom = (short) (top + r16(o + 0x1a));
            if (y0 >= bottom) {
                continue;
            }
            if (bottom > y1) {
                continue;
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ states E / 10

    /** 0xACAE: turning round, then standing. */
    void state0e() {
        if (!tick()) {
            return;
        }
        w8(H + 0x55, ~r8(H + 0x55));
        stand();
    }

    /** 0xACC6: looking up (up held). */
    void state10() {
        if (!onGround()) {
            fall();
            return;
        }
        if (!up()) {
            stand();
            return;
        }
        boolean turn;
        if (left()) {
            if (sub != 0) {
                lookUpTurned();
                return;
            }
            turn = !facingLeft();
        } else if (right()) {
            if (sub != 0) {
                lookUpTurned();
                return;
            }
            turn = facingLeft();
        } else {
            turn = false;
        }
        if (turn) {
            w8(H + 0x4c, 0);
            sub = 2;
            return;
        }
        if (sub == 0) {
            return;
        }
        lookUpTurned();
    }

    /** 0xACF2. */
    private void lookUpTurned() {
        if (!tick()) {
            return;
        }
        w8(H + 0x55, ~r8(H + 0x55));
        sub = 0;
    }

    // ------------------------------------------------------------------ state 12: hurt

    /** 0xAD08. */
    void state12() {
        if (!tick()) {
            return;
        }
        advance(2);
        if (decrement(W) > 0) {
            return;
        }
        afterHurt();
    }

    /** 0xAD18: end of the hurt animation: water, death, or back on the feet. */
    private void afterHurt() {
        if (r16(W + 0x10) == 0x14 && r8(0x10aba) != 0) {
            drowned();
            return;
        }
        if ((r8(H + 0x72) & r8(0x10aba)) != 0) {
            outOfEnergy();
            return;
        }
        w16(0x10ac8, 0);
        int prev = r16(W + 0x10);
        if (prev == 0x16 || prev == 0x14) {
            if ((short) (r16(H + 6) - 0x30 - r16(0x10a5e)) >= 0) {
                w16(0x10ac8, 0xe80);
                sub = r8(H + 0x56) == 0 ? 0x10 : 2;
                setState(0x14);
                return;
            }
            w32(H + 0x5c, 0xe400);
            w32(H + 0x60, 0x10000);
            if (!onGround()) {
                fallRunning();
                return;
            }
            w16(H + 0x16, 0xffc0);
            w16(H + 0x1a, 0x40);
        }
        prev = r16(W + 0x10);
        boolean crouch = ((prev == 4 || prev == 8 || prev == 0x1a) && r16(H + 0x1a) == 0x20) || prev == 0xc;
        if (crouch && onGround()) {
            crouch();
            return;
        }
        if (onGround()) {
            afterTurn();
            return;
        }
        fallRunning();
    }

    /** 0xADCC. */
    private void fallRunning() {
        sub = 2;
        w8(H + 0x57, 0xff);
        startJump(0x1078);
    }

    // ------------------------------------------------------------------ 0xADDE: into the water

    /** 0xADDE (from 0x9EFA, below the map); the caller runs the epilogue it pushed. */
    private void intoWater() {
        w16(H + 0x16, 0xffe0);
        w16(H + 0x1a, 0x20);
        swim();
    }

    /** 0xADEE: speeds cut, state $14. */
    private void swim() {
        w16(0x10ac8, 0xe80);
        w32(H + 0x28, r32(H + 0x28) >> 1);
        w32(H + 0x2c, r32(H + 0x2c) >> 2);
        w32(H + 0x5c, 0);
        w32(H + 0x60, 0);
        w8(H + 0x57, 0);
        sub = r8(H + 0x56) == 0 ? 0x10 : 0;
        if (!onGround() && r16(STATE) != 0x16) {
            sound(8, 0);
        }
        setState(0x14);
    }

    // ------------------------------------------------------------------ state 14: swimming

    /** 0xAE38. */
    void state14() {
        if (r16(0x108b6) == 0 && r8(0x10aba) != 0) {
            drowned();
            return;
        }
        if (sub >= 0xe) {
            if (sub == 0xe) {
                if (r8(H + 0x4c) == 2) {
                    sub = 2;
                    w8(H + 0x4c, 0);
                }
            } else {
                if (r8(H + 0x4c) == 3) {
                    w8(H + 0x4c, 0);
                    advance(2);
                    if (sub >= 0x18) {
                        sub = 0x12;
                    }
                }
                if (r8(H + 0x56) != 0) {
                    w8(H + 0x4c, 0);
                    sub = 0xe;
                }
            }
            joy &= 0xf0; // the stroke goes on: directions ignored
        }
        int speed;
        if (left()) {
            if (!facingLeft() && sub != 0xc) {
                sub = 0xc;
                w8(H + 0x4c, 0);
            }
            speed = r32(H + 0x28);
            if (speed == 0) {
                speed = 0xffff0000;
            } else {
                speed -= 0x4000;
                if (speed < 0xfffc0000) {
                    speed = 0xfffc0000;
                }
            }
        } else if (right()) {
            if (facingLeft() && sub != 0xc) {
                sub = 0xc;
                w8(H + 0x4c, 0);
            }
            speed = r32(H + 0x28);
            if (speed == 0) {
                speed = 0x10000;
            } else {
                speed += 0x4000;
                if (speed > 0x40000) {
                    speed = 0x40000;
                }
            }
        } else {
            speed = r32(H + 0x28);
            if (speed >= 0) {
                speed -= 0x2000;
                if (speed < 0) {
                    speed = 0;
                }
            } else {
                speed += 0x2000;
                if (speed >= 0) {
                    speed = 0;
                }
            }
        }
        w32(H + 0x28, speed);
        // vertical: current of the level ($10A58 / $10A5C), up / down
        int vy = r32(0x10a58) * 2;
        if ((byte) r8(0x10a5c) > 0) {
            vy = -vy;
        }
        vy += r32(H + 0x2c);
        int depth = (short) (r16(H + 6) - 0x20 - r16(0x10a5e));
        boolean surface = false;
        if (up()) {
            if (depth >= 0) {
                vy = r32(H + 0x2c) - 0x8000;
                if (vy < 0xfffa0000) {
                    vy = 0xfffa0000;
                }
            } else if (vy > 0xfffc0000) {
                vy = floatUp();
            } else {
                surface = true;
            }
        } else if (down()) {
            if (depth < 0 && vy <= 0xfffc0000) {
                surface = true;
            } else {
                vy = r32(H + 0x2c) + 0x4000;
                if (vy > 0x40000) {
                    vy = 0x40000;
                }
            }
        } else if (depth >= 0) {
            vy = r32(H + 0x2c);
            if (vy > 0xffff0000) {
                vy += 0xffffc000;
            }
        } else if (vy <= 0xfffc0000) {
            surface = true;
        } else {
            vy = floatUp();
        }
        if (surface) {
            // 0xAF3E: jumping out of the water
            w32(W, vy);
            sub = 0;
            w8(H + 0x73, 0);
            w16(0x10ac8, 0);
            setState(0x16);
            return;
        }
        w32(H + 0x2c, vy);
        if (onGround() && (short) (depth - 0x10) < 0) {
            w32(H + 0x60, 0x10000);
            w32(H + 0x5c, 0xe400);
            sub = 6;
            w16(0x10ac8, 0);
            crouchKeeping();
            return;
        }
        // 0xAFF6: swim animation
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        if (sub < 0xe && (byte) r8(H + 0x4c) >= 3) {
            w8(H + 0x4c, 0);
            if (sub == 0xc) {
                w8(H + 0x55, ~r8(H + 0x55));
                sub = 2;
            } else {
                advance(2);
                if (sub >= 0xc) {
                    sub = 2;
                }
            }
        }
        w8(H + 0x72, 0);
    }

    /** 0xAFA2: floating up towards the surface. */
    private int floatUp() {
        int v = r32(H + 0x2c);
        if (v < 0x20000) {
            v += 0xaaaa;
        }
        return v;
    }

    // ------------------------------------------------------------------ states 16 / 18

    /** 0xB028: out of the water. */
    void state16() {
        if (!tick() || r8(H + 0x73) != 0) {
            return;
        }
        w32(H + 0x60, 0x10000);
        w32(H + 0x5c, 0xe400);
        w8(H + 0x4c, 0xff);
        if (ceiling()) {
            w32(H + 0x2c, 0x20000);
            w8(H + 0x73, 0xff);
            swim();
            return;
        }
        w16(H + 0x16, 0xffc0);
        w16(H + 0x1a, 0x40);
        int vy = r32(W);
        if (vy <= 0xfff80000) {
            vy = 0;
        } else {
            vy >>= 2;
            vy += vy >> 1;
            vy += r32(W);
        }
        w32(H + 0x2c, vy);
        sub = 2;
        startJump(0x1078);
    }

    /** 0xB094. */
    void state18() {
        if (tick()) {
            stand();
        }
    }

    // ------------------------------------------------------------------ states 1A-22: Stix actions

    private void flag1750b(int bit) {
        w8(0x1750b, r8(0x1750b) | (1 << bit));
    }

    /** 0xB1D8. */
    void state1a() {
        if (!onGround()) {
            fall();
            return;
        }
        if (r8(W + 6) != 0) {
            w8(W + 6, 0);
            if (r16(W + 2) != 0xc) {
                advance(2);
                int carrier = r32(H + 0x48);
                if (carrier != 0 && r32(carrier + 0x2c) != 0) {
                    endOfAction();
                }
                return;
            }
        }
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        if ((byte) r8(H + 0x4c) < 3) {
            return;
        }
        w8(H + 0x4c, 0);
        if (decrement(W) <= 0) {
            endOfAction();
            return;
        }
        advance(2);
        if (r16(W + 4) != r16(W)) {
            return;
        }
        if (r16(W + 2) != 0xc) {
            w8(H + 0x4c, r8(H + 0x4c) - 2);
        }
        flag1750b(1);
    }

    /** 0xB238: end of the action, back to standing (or crouching). */
    private void endOfAction() {
        if (r16(W + 2) != 0xc) {
            stand();
            return;
        }
        sub = 0xe;
        crouchKeeping();
    }

    /** 0xB248. */
    void state1c() {
        if (!onGround()) {
            fall();
            return;
        }
        int x = s16(W);
        if (x <= 3 && x >= 2) {
            flag1750b(1);
        }
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        if ((byte) r8(H + 0x4c) < 3) {
            return;
        }
        w8(H + 0x4c, 0);
        if (decrement(W) <= 0) {
            endOfAction();
            return;
        }
        advance(2);
        if (r16(W) == 1) {
            w16(W + 0x12, r16(W + 0x12) - 0x14);
            // 0xAA34
            w8(H + 0x56, 0);
            releaseStix(c, 6);
            return;
        }
        if (r16(W) == 3) {
            w8(H + 0x4c, r8(H + 0x4c) - 2);
        }
    }

    /** 0xB298. */
    void state1e() {
        if (tick()) {
            if (decrement(W) <= 0) {
                endOfAction();
                return;
            }
            advance(2);
        }
        if (sub < 4 || sub > 0x14) {
            return;
        }
        if (sub == 0x14 && (r8(H + 0x4c) & 0x80) == 0) {
            if ((joy & FIRE) == 0) {
                return;
            }
            sub = 4;
            w16(W, r16(W) + 8);
        }
        flag1750b(6);
    }

    /** 0xB2CA. */
    void state20() {
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        int delay = (byte) r8(0xb2f5 + s16(W));
        if (delay > (byte) r8(H + 0x4c)) {
            return;
        }
        w8(H + 0x4c, 0);
        if (decrement(W) <= 0) {
            endOfAction();
            return;
        }
        if (r16(W) == 3) {
            flag1750b(5);
        }
        advance(2);
    }

    /** 0xB2FE. */
    void state22() {
    }

    // ------------------------------------------------------------------ death entries

    /** 0xB300: drowned / fallen. */
    private void drowned() {
        w8(0x108e3, 0xec);
        sub = 0x30;
        w16(W, 0x29);
        w32(H + 0x2c, 0x10000);
        w16(0x10a58, 0);
        dying();
    }

    /** 0xB31E: out of energy. */
    private void outOfEnergy() {
        w8(0x108e3, 0xf8);
        sub = 0;
        w16(W, 0x19);
        w32(H + 0x2c, 0);
        dying();
    }

    /** 0xB330. */
    private void dying() {
        w32(H + 0x28, 0);
        w16(0x10ac8, 0x1220);
        if ((r8(0x8276) & 0x80) != 0) {
            w8(0x108e2, 0xff);
            w16(0xb4c4 + 0x44, 0);
            w32(0x5a72, 0xb4c4);
        }
        setState(0x24);
    }

    // ------------------------------------------------------------------ state 24: a life lost

    /** 0xB35C (the original keeps d1 / a0 / a1 on the stack around the fades and the restart). */
    void state24() {
        w32(H + 0x28, 0);
        if (!tick()) {
            return;
        }
        if (sub == 0x28) {
            sound(7, 0);
        }
        if (sub == 0x30) {
            drownedEnd();
            return;
        }
        if (sub == 0x10) {
            w32(0x8264, 0);
            fade(0x4092, 0x999e);
        }
        if (sub < 0x2a) {
            advance(2);
            if (sub >= 0x30) {
                stand();
            }
            return;
        }
        if (s16(W) == 0x18 && r8(0x10abb) != 0) {
            w16(0xb658 - 0x14e, 0);
            w32(0x5a6e, 0xb658);
            if ((short) (r16(0x10a50) * 2) >= 0) {
                w32(0x10a54, 0x27100000);
                w16(0x10a58, 8);
            }
        }
        int t = decrement(W);
        if (t > 0) {
            return;
        }
        if (t < 0) {
            // 0xB4AC
            if (r8(0x10abb) != 0) {
                lastLife();
                return;
            }
            advance(2);
            if (sub >= 0x30) {
                stand();
            }
            return;
        }
        restart();
    }

    /** 0xB3DC: restart from the last check point. */
    private void restart() {
        int over = r8(0x10abb);
        w8(0x10abc, over != 0 ? 0xff : 0);
        if (over != 0) {
            w16(0x10ac4, 0);
            return;
        }
        Calls.plain(c, 0x7956);
        Calls.plain(c, 0xcaea);
        w32(0x10ab6, 0x10006);
        w8(0x10aba, 0);
        fade(0x41ca, 0x999e);
        w8(0xbda1, 0);
        w16(0xbda2, 0x19);
    }

    /** 0xB42E. */
    private void lastLife() {
        w16(0x10ac4, 0);
        if (r8(0x10ad5) == 0) {
            return;
        }
        w8(0x10ad5, 0);
        sub = 0;
        w16(H, 0);
        setState(0x28);
    }

    /** 0xB44C: the end of the drowning (sub-state $30). */
    private void drownedEnd() {
        if (r16(W) == 0x19) {
            w32(0x8264, 0);
            fade(0x4092, 0x999e);
        }
        if (r16(W) == 0x1a && r8(0x10abb) != 0) {
            w32(0x10a54, 0x27100000);
            w16(0x10a58, 8);
            w16(0xb658 - 0x14e, 0);
            w32(0x5a6e, 0xb658);
        }
        int t = decrement(W);
        if (t > 0) {
            return;
        }
        if (t < 0) {
            lastLife();
            return;
        }
        int over = r8(0x10abb);
        w8(0x10abc, over != 0 ? 0xff : 0);
        if (over != 0) {
            w16(0x10ac4, 0);
            return;
        }
        sub = 0x2e;
        restart();
    }

    // ------------------------------------------------------------------ Stix: catch / throw / hit

    /** 0xA8E6 (from 0x9EFA, fire released): throw Stix; the caller runs the epilogue. */
    private void throwStix() {
        w16(W + 0xc, r16(STATE));
        if (climb()) {
            return;
        }
        w16(W + 0x10, 3);
        w16(W + 0xe, r16(H + 0x4e));
        int dx = 0, dy = 0, length = 0x7f;
        int prev = r16(W + 0xc);
        if (prev == 0xc) {
            w32(H + 0x28, 0);
            sub = 0x18;
            plantStix(0x1a, 0x1c, -7, 6, 4);
            return;
        }
        if (prev == 0x10) {
            w16(W + 0x10, r16(W + 0x10) + 5);
            sub = 0x1a;
        } else {
            dx = 8;
            dy = -0x4d;
            if (!onGround()) {
                w16(W + 0x10, r16(W + 0x10) + 1);
                sub = 0x2a;
                length = 3;
            } else {
                sub = 8;
                length = 2;
                if (r32(H + 0x28) == 0) {
                    w16(W + 0x10, r16(W + 0x10) + 1);
                    sub = 0;
                    length = 2;
                }
            }
        }
        if (r8(H + 0x55) != 0) {
            dx = -dx - 0x2a;
        }
        w16(W + 0x14, dx);
        w16(W + 0x16, dy);
        w16(W + 0x18, length);
        setState(0xa);
    }

    /** 0xA970 (from 0x9EFA, fire held): hit with Stix; the caller runs the epilogue. */
    private void hitWithStix() {
        w16(W + 0xc, r16(STATE));
        if (climb()) {
            return;
        }
        int dx = 0x26, dy = -0x27;
        w16(W + 0x10, 5);
        w16(W + 0xe, r16(H + 0x4e));
        int prev = r16(W + 0xc);
        if (prev == 0xc) {
            sub = 0x10;
            w16(W + 0x10, r16(W + 0x10) - 1);
            w32(H + 0x28, 0);
            dx = 0x27;
            dy = -0x14;
        } else if (prev == 0x10) {
            w16(W + 0x10, r16(W + 0x10) - 1);
            sub = 0x18;
            dx = 0;
            dy = -0x48;
        } else if (!onGround()) {
            w16(W + 0x10, r16(W + 0x10) - 1);
            sub = 0x20;
            dx = 0x32;
            dy = -0x35;
        } else {
            sub = 0;
            if (r32(H + 0x28) != 0) {
                sub = 0xa;
                w16(W + 0x10, r16(W + 0x10) - 2);
                sound(5, 0x8c);
            }
        }
        w16(W + 0x12, dx);
        w16(W + 0x14, dy);
        setState(8);
    }

    /**
     * 0xA82E: pushing towards a ledge against a wall, standing still on the ground: drops its
     * return address and does a climbing action (table 0xA8DA by the wall bits of +$68).
     * Returns true when it did (the caller's code is skipped).
     */
    private boolean climb() {
        int prev = r16(W + 0xc);
        if (prev == 0x10 || prev == 0xc) {
            return false;
        }
        if (r16(H + 0x68) < 0x800 || !onGround()) {
            return false;
        }
        if (r16(H + 0x6a) != r16(H + 6)) {
            return false;
        }
        int facing = r8(H + 0x55);
        if (facing != r8(H + 0x65)) {
            return false;
        }
        // btst d1, d0 with d1 = facing + 3: right (bit 3) facing right, left (bit 2) facing left
        if ((joy & (1 << ((facing + 3) & 31))) == 0) {
            return false;
        }
        int walls = r16(H + 0x68);
        if ((walls & (1 << ((0xb - facing) & 31))) == 0) { // bit $B facing right, $C facing left
            return false;
        }
        if (r32(H + 0x2c) != r32(H + 0x60)) {
            return false;
        }
        int carrier = r32(H + 0x48);
        if (carrier != 0 && r32(carrier + 0x2c) != 0) {
            return false;
        }
        if ((r16(H + 6) & 0xf) != 0) {
            return false;
        }
        int obj = r32(0x17506);
        if (obj != 0) {
            int dy = (short) (r16(obj + 6) + r16(obj + 0x16) + r16(obj + 0x1a) - r16(H + 6));
            if (dy < 0) {
                dy = (short) -dy;
            }
            if (dy >= 0x10) {
                return false;
            }
        }
        sub = 0;
        w32(H + 0x28, 0);
        int index = ((walls << 4) | (walls >>> 12)) & 0xe;
        int target = 0xa8da + s16(0xa8da + index);
        switch (target) {
            case 0xb09e -> climbStep(0x1c, 6);
            case 0xb0a4 -> climbStep(0x1a, 5);
            case 0xb1b6 -> {
                markPoint(0x14, -0x14);
                w16(W, 0xd);
                setState(0x1e);
            }
            case 0xb1c6 -> {
                markPoint(0x14, -4);
                w16(W, 7);
                setState(0x20);
            }
            case 0xb1d6 -> {
            }
            default -> throw new IllegalStateException(String.format("climb action $%X", target));
        }
        return true;
    }

    /**
     * 0xB0A8: climbing up a step (map test in front, or the object $17506): action state
     * {@code state}, its timer {@code time}.
     */
    private void climbStep(int state, int time) {
        int obj = r32(0x17506);
        if (obj != 0) {
            if (s16(obj + 0x1a) >= 0x30) {
                climbHigh(state, time);
            } else {
                climbLow(state, time);
            }
            return;
        }
        int dx = r16(H + 0x14) + r16(H + 0x18);
        if (facingLeft()) {
            dx = -dx - 1;
        }
        int col = (short) (dx + r16(H + 2)) >> 4;
        int row = (short) (r16(H + 6) - 1) >> 4;
        int width = r16(0x10a48);
        int offset = (row & 0xffff) * width;
        offset = sw(offset, offset + 2 * col); // add.w on the mulu long, used whole
        int map = r32(0x10888), attrs = r32(0x10890);
        // the sub-state (d1) is the column offset when the action is not taken
        sub = (short) (2 * col);
        if (r16(attrs + r16(map + offset)) >= 0x800) {
            if (r16(STATE) != 0xc) {
                return;
            }
            sub = 0x18;
            plantStix(state, 0x11, -7, time, 4);
            return;
        }
        if (r16(STATE) == 0xc) {
            return;
        }
        offset = sw(offset, offset - width);
        int above = r16(map + offset);
        offset = sw(offset, offset - width);
        if (r16(attrs + above) >= 0x800) {
            climbLow(state, time);
            return;
        }
        if (r16(attrs + r16(map + offset)) < 0x800) {
            return;
        }
        climbHigh(state, time);
    }

    /** 0xB13E. */
    private void climbHigh(int state, int time) {
        sub = 0xc;
        plantStix(state, 0x11, -0x27, time, 3);
    }

    /** 0xB146. */
    private void climbLow(int state, int time) {
        sub = 0;
        plantStix(state, 0x11, -0x17, time, 3);
    }

    /** 0xB14C: Stix planted at (dx, dy) from Bubba, action state, its timer and frame. */
    private void plantStix(int state, int dx, int dy, int time, int frame) {
        w16(W + 2, r16(STATE));
        w16(W + 0x12, dx);
        w16(W + 0x14, dy);
        if (facingLeft()) {
            dx = -dx;
        }
        w16(W + 4, frame);
        w8(W + 6, 0xff);
        w16(0x1098a, dx + r16(H + 2));
        w16(0x1098e, dy + r16(H + 6));
        w16(W, time);
        int obj = r32(0x17506);
        if (obj != 0 && (state & 0xffff) != 0x1a) {
            w32(0x109cc, obj);
            w8(obj + 0x9c, 0xff);
        }
        setState(state);
    }

    /** 0xB19C: point (dx, dy) from Bubba (mirrored when facing left) into $17510. */
    private void markPoint(int dx, int dy) {
        if (facingLeft()) {
            dx = -dx;
        }
        w16(0x17510, dx + r16(H + 2));
        w16(0x17512, dy + r16(H + 6));
    }

    // ------------------------------------------------------------------ 0xBDEA

    /** 0xBDEA: Stix leaves Bubba's hand ({@code state} = Stix's new state, a word). */
    static void releaseStix(M68k c, int state) {
        GameMemory m = c.mem;
        int s = STIX;
        state &= 0xffff;
        m.write16(s + 0x14, 0xfff8);
        m.write16(s + 0x16, 0);
        m.write16(s + 0x18, 0x10);
        m.write16(s + 0x1a, 8);
        m.write32(0xbdd2, 0);
        int dx = m.read16(0xbdb8); // movem.w $BDB8(pc) (shown $BDB6 by the disassembly)
        int dy = m.read16(0xbdba);
        int frame = 4;
        int vx = 0xc0000, vy = 0;
        boolean left = (m.read8(H + 0x55) & 0x80) != 0;
        m.write8(s + 0x30, left ? 0xff : 0);
        if (left) {
            dx = -dx;
            frame = 0xc;
            vx = -vx;
        }
        int speed = s + 0x28;
        int spin = 8;
        if (m.read16(0xbdb2) == 0x10) {
            frame = 0;
            vx = 0;
            vy = 0xfff40000;
            spin = 4;
            speed = s + 0x2c;
        }
        m.write32(s + 2, (dx << 16) + m.read32(H + 2));
        m.write32(s + 6, (dy << 16) + m.read32(H + 6));
        m.write16(s + 0x9c, state);
        if (state == 6) {
            sound(c, 0xb, 0, s);
            spin = -5;
            vx = 0;
            vy = 0;
            m.write8(s + 0x30, ~m.read8(s + 0x30));
            frame = (0x10 - m.read8(s + 0x30)) & 0xff;
        } else {
            m.write32(s + 0x44, speed);
        }
        m.write16(s + 0x34, spin);
        m.write16(s + 0xa, frame);
        m.write32(s + 0x28, vx);
        m.write32(s + 0x2c, vy);
        m.write8(0xbdd7, state == 0 ? 0xff : 0);
    }

    // ------------------------------------------------------------------ 0xF7FE: Stix hits

    /**
     * 0xF7FE: the objects with hit points (+$9D) in Stix's swing box hit (2 points): effect $17
     * between Stix and the object, then either the "hurt" scripts of the type (definition +$18)
     * or a sound, the score and the object's end.
     * <p>
     * The original then writes the effect's position at -$C(a1) with a1 as 0xFB58 leaves it (the
     * end of the last particle written); the port of 0xFB58 does not return a1, so the position
     * goes to -$C of the caller's a1 ({@code a1}: Bubba from state $A, i.e. $10904).
     */
    static void stixHits(M68k c, int a1) {
        GameMemory m = c.mem;
        int h = HERO;
        int x0 = (short) (m.read16(h + 2) + m.read16(0xbdba) + m.read16(h + 0x28));
        int y0 = (short) (m.read16(h + 6) + m.read16(0xbdbc));
        int x1 = (short) (x0 + 0x2a);
        int y1 = (short) (y0 + 0x40);
        int n = m.read16(0x17514);
        for (int i = 0; i < n; i++) {
            int o = m.read32(0x17516 + 4 * i);
            if (m.read8(o + 0x9d) == 0 || m.read16(o + 0x3a) != 0) {
                continue;
            }
            int left = (short) (m.read16(o + 2) + m.read16(o + 0x14));
            if (x1 <= left || x0 >= (short) (left + m.read16(o + 0x18))) {
                continue;
            }
            int top = (short) (m.read16(o + 6) + m.read16(o + 0x16));
            if (y1 <= top || y0 >= (short) (top + m.read16(o + 0x1a))) {
                continue;
            }
            new HeroHandlers(c, 0, 0).hitObject(o, x0, y0, x1, y1, a1);
        }
    }

    private void hitObject(int o, int x0, int y0, int x1, int y1, int a1) {
        // the effect half way between the swing box's centre and the object's centre
        int cx = (short) (x0 + ((short) (x1 - x0) >> 1));
        int cy = (short) (y0 + ((short) (y1 - y0) >> 1));
        int ox = (short) (r16(o + 2) + r16(o + 0x14) + ((short) r16(o + 0x18) >> 1));
        int oy = (short) (r16(o + 6) + r16(o + 0x16) + ((short) r16(o + 0x1a) >> 1));
        int px = (short) (cx + ((short) (ox - cx) >> 1));
        int py = (short) (cy + ((short) (oy - cy) >> 1));
        effect(0x17, o);
        w32(a1 - 0xc, swap(px)); // movem.w (sign-extended), swap
        w32(a1 - 8, swap(py));
        int objX = r16(o + 2);
        int type = 0x111a6 + (short) (r16(o + 0x5c) * 2);
        type += s16(type);
        if (r8(type + 0x17) == 0) {
            // 0xF95E
            sound(c, 0xc, 0, o);
            int hp = (byte) (r8(o + 0x9d) - 2);
            w8(o + 0x9d, hp);
            if (hp <= 0) {
                w8(o + 0x9d, 0);
                HeroContacts.addScore(m, o + 0x60);
                Calls.scramble(c);
                c.a[5] = o;
                Calls.call(c, 0xdc90);
            }
            w16(o + 0x3a, 8);
            return;
        }
        int scripts = type + 0x18;
        int hp = (byte) (r8(o + 0x9d) - 2);
        w8(o + 0x9d, hp);
        if (hp <= 0) {
            w8(o + 0x9d, 0);
            HeroContacts.addScore(m, o + 0x60);
            scripts += 6;
        }
        w16(o + 0x84, r16(o + 0x82));
        w8(o + 0x83, r8(o + 0x83) & ~4);
        w32(o + 0xa2, r32(o + 0x10));
        w32(o + 0xa6, r32(o + 0x4c));
        w32(o + 0xaa, r32(o + 0x50));
        w32(o + 0xae, r32(o + 0xc));
        w32(o + 0xb2, r32(o + 0x32));
        w32(o + 0xb6, r32(o + 0x36));
        w32(o + 0x4c, 0);
        w32(o + 0x32, 0);
        w16(o + 0x3a, 0x7fff);
        int behaviour = scripts + s16(scripts);
        scripts += 2;
        if ((short) objX < s16(H + 2)) {
            behaviour += 2;
            scripts += 2;
        }
        behaviour += s16(behaviour);
        w32(o + 0x10, behaviour);
        scripts += s16(scripts);
        w32(o + 0xc, scripts);
        w16(o + 0x4e, 0);
        w16(o + 0x4c, 0);
        w16(o + 0x34, 0);
        w16(o + 0x32, 0);
    }

    // ------------------------------------------------------------------ states 30-36

    /** 0xBB3E: Stix landing on the head. */
    void state30() {
        if (sub != 0 && sub < 6) {
            if (onGround()) {
                sound(0xf, 0);
                w32(H + 0x28, 0);
                sub = 6;
                w8(H + 0x4c, 0xff);
                effect(0x28, H);
                return;
            }
            if (!tick()) {
                return;
            }
            sub ^= 6;
            return;
        }
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        if ((byte) r8(H + 0x4c) < 2) {
            return;
        }
        if (sub == 6) {
            sound(2, 0);
        }
        w8(H + 0x4c, 0);
        advance(2);
        if (sub < 0x12) {
            return;
        }
        if (r16(0x108b6) == 0 && r8(0x10aba) != 0) {
            outOfEnergy();
            return;
        }
        w16(H + 0x3a, 8);
        w16(0x10ac8, 0);
        stand();
    }

    /** 0xBBC4: thrown in the air by an object ($1112E: held). */
    void state32() {
        if (r8(0x1112e) != 0) {
            advance(2);
            if (sub < 6) {
                return;
            }
            sub = 0;
            return;
        }
        if (sub < 6) {
            sub = 6;
            w32(H + 0x28, s16(W + 0x12) >= 0 ? -0x80000 : 0x80000);
            w32(H + 0x2c, 0xfff90000);
            w32(H + 0x5c, 0xe400);
            sound(3, 0);
            return;
        }
        if (!tick()) {
            return;
        }
        if (sub == 8 && !onGround()) {
            return;
        }
        advance(2);
        if (sub < 0xe) {
            return;
        }
        w32(H + 0x28, 0);
        w16(H + 0x3a, 0);
        if (r16(W + 0x10) == 0xc) {
            w16(W + 0x10, 0);
        }
        afterHurt();
    }

    /** 0xBC3E: carried away (end of the level). */
    void state34() {
        if (sub <= 6 && !(sub == 6 && r8(0x11138) == 0) && r16(H + 0x4c) == 0) {
            // a random sound among 3 (0xF7E2: the next of -1, 0, 1)
            random(m);
            int dir = HeroContacts.direction(s16(0xbd26), (short) m.read16(RND + 2));
            w16(0xbd26, dir);
            sound(dir + 3, 0);
        }
        w32(H + 2, r32(H + 2) + r32(H + 0x28));
        w32(H + 6, r32(H + 6) + r32(H + 0x2c));
        if (r8(0x11138) == 0) {
            if (!tick()) {
                return;
            }
        } else {
            w16(H + 0x4c, r16(H + 0x4c) + 1);
            if (r16(H + 0x4c) != r16(0xbccc + sub)) {
                return;
            }
            w16(H + 0x4c, 0);
        }
        // 0xBCA8
        if (sub < 0x18) {
            advance(2);
            return;
        }
        if (r8(0x1112f) != 0) {
            w8(0x1112f, 1);
            return;
        }
        if (sub < 0x22) {
            advance(2);
            return;
        }
        if (sub == 0x22) {
            sound(4, 0);
            advance(2);
            return;
        }
        w32(H + 0x5c, 0xe400);
        w32(H + 0x60, 0x10000);
        w16(H + 0x3a, 0);
        w8(H + 0x1aa, 0);
        w16(0x10ac8, 0);
        stand();
    }

    /** 0xBD34: a scripted walk (frames timed by the table 0xBD90). */
    void state36() {
        w32(H + 0x28, 0);
        w16(H + 0x4c, r16(H + 0x4c) + 1);
        if ((r16(H + 0x4c) & 0xff) != r8(0xbd90 + ((sub & 0xffff) >>> 1))) {
            return;
        }
        w16(H + 0x4c, 0);
        int action, time;
        if (sub == 0x10) {
            action = 0xbd28;
            time = 0xe;
        } else if (sub > 0x1a) {
            w8(0x10abc, 0xff);
            return;
        } else if (sub == 0x1a) {
            action = 0xbd2c;
            time = 0xc;
        } else {
            advance(2);
            return;
        }
        script(facingLeft() ? 4 : 8, time, action);
    }

    /** The scripted joystick: byte $BDA1 for {@code time} frames ($BDA2), the pending action, standing. */
    private void script(int joystick, int time, int action) {
        w32(0xbdc6, action);
        w8(0xbda1, joystick);
        w16(0xbda2, time);
        stand();
    }

    // ------------------------------------------------------------------ states 26-2E

    /** 0xB6FC (from 0x9EFA when +$1BA is set): teleport start; the caller runs the epilogue. */
    private void teleportStart() {
        sound(4, 0);
        w8(H + 0x1ba, 0);
        w32(W, 0x60006);
        w16(W + 4, 0);
        w32(H + 0x5c, 0);
        w32(H + 0x60, 0);
        w8(H + 0x57, 0);
        w32(H + 0x28, 0);
        w32(H + 0x2c, 0);
        w16(H + 0x3a, 0x3e8);
        sub = 0;
        setState(0x26);
    }

    /** 0xB736: teleport (fade out, new place, fade in). */
    void state26() {
        w32(H + 2, r32(H + 2) + r32(H + 0x28));
        w32(H + 6, r32(H + 6) + r32(H + 0x2c));
        if (!tick()) {
            return;
        }
        if (sub != 6) {
            teleportNext();
            return;
        }
        w8(0xcac8, r8(0xcac8) & ~4);
        if ((byte) (r8(0x10acb) - 2) >= 0) {
            teleportFade();
            return;
        }
        if (r8(0x10acc) != 0) {
            if (r8(W + 6) == 0) {
                return;
            }
            w8(W + 6, 0);
            spawn(0x19);
            return;
        }
        if (r8(W + 5) == 0) {
            if (decrement(W) > 0) {
                return;
            }
            w8(H + 0x1bc, 0xff);
            w8(W + 5, 0xff);
            w8(W + 6, 0xff);
            return;
        }
        if (r8(0x10acd) == 0 && decrement(W + 2) > 0) {
            return;
        }
        teleportSound();
    }

    /** 0xB790. */
    private void teleportSound() {
        sound(3, 0);
        teleportNext();
    }

    /** 0xB796. */
    private void teleportNext() {
        if (sub >= 0xc) {
            // 0xB868: back on the feet
            w32(H + 0x28, 0);
            w32(H + 0x2c, 0);
            w32(H + 0x5c, 0xe400);
            w32(H + 0x60, 0x10000);
            w8(H + 0x72, 0xff);
            w16(H + 0x16, 0xffc0);
            w16(H + 0x1a, 0x40);
            w16(H + 0x3a, 0);
            w8(0xbda1, 0);
            if (r16(0xbda2) == 0) {
                w16(0xbda2, 1);
            }
            stand();
            return;
        }
        advance(2);
    }

    /** 0xB7BE: fade out, then Bubba at the destination (+$1BE / +$1C0), objects reloaded, fade in. */
    private void teleportFade() {
        if ((r8(W + 5) & 0x80) == 0) {
            w8(H + 0x1bc, 0xff);
            w8(W + 5, 0xff);
            w8(W + 6, 0xff);
            fade((byte) r8(H + 0x1bb) < 3 ? 0x407a : 0x4092, 0x9966);
            return;
        }
        if (s16(0x42a8) > 0) {
            return;
        }
        if (r8(W + 6) == 0) {
            teleportSound();
            return;
        }
        if (r8(H + 0x1bb) == 3) {
            w8(H + 0x1ac, 0xff);
            return;
        }
        w8(W + 6, 0);
        int x = swap(s16(H + 0x1be));
        int y = swap(s16(H + 0x1c0));
        w32(H + 2, x);
        w32(H + 6, y);
        w32(0xcada, x);
        w32(0xcade, y);
        w32(0x108ca, x - 0x900000);
        w32(0x108ce, y - 0x900000);
        w8(H + 0x1aa, 0);
        w8(H + 0x1bc, 0);
        w32(0x108d2, 0);
        w8(0x11139, 0xff);
        Calls.plain(c, 0x102c4);
        fade(0x416c, 0x9966);
    }

    /** 0xB8AE: leaving the level (walk and climb out). */
    void state28() {
        if (tick()) {
            if (sub >= 6) {
                leaving();
                return;
            }
            if (sub == 2) {
                if (!facingLeft()) {
                    advance(4);
                    return;
                }
            } else if (sub == 4) {
                w8(H + 0x55, 0);
            }
            advance(2);
        }
        climbOut();
    }

    /** 0xB8D6: climbing out by the steps of the table 0xB952 (camera shifted). */
    private void climbOut() {
        if ((r8(H + 0x4c) & 0x80) == 0 || sub < 0x14) {
            return;
        }
        w16(0x61b62, 0); // chip hunk +$1B62
        if (s16(H) >= 0x12) {
            return;
        }
        int step = s16(H);
        w16(H, r16(H) + 2);
        int dx = (byte) r8(0xb952 + step);
        int dy = (byte) r8(0xb953 + step);
        w16(H + 2, r16(H + 2) + dx);
        w16(0x1090e, r16(0x1090e) - dy);
    }

    /** 0xB90C. */
    private void leaving() {
        int flag = (byte) r8(0x10ad5);
        if (flag == 0) {
            climbOut();
            return;
        }
        if (flag > 0) {
            if (sub == 6) {
                sub = 0x12;
                return;
            }
            if (sub < 0x14) {
                advance(2);
                climbOut();
            }
            return;
        }
        if (sub == 8) {
            w16(W, 0x10);
            spawn(0x21);
        }
        if (sub < 0x10) {
            advance(2);
            climbOut();
            return;
        }
        if (decrement(W) != 0) {
            climbOut();
            return;
        }
        w8(0x10ad6, 0xff);
    }

    /** 0xB966: jump of joy, then state 2A. */
    void joyJump() {
        w32(H + 0x28, 0);
        sub = 0x12;
        jumpForJoy();
    }

    /** 0xB96E (level start with the end-of-level flag). */
    void levelEndStart() {
        sound(1, 0);
        sub = 0;
        jumpForJoy();
    }

    /** 0xB976. */
    private void jumpForJoy() {
        w16(W, 0);
        setState(0x2a);
    }

    /** 0xB97E: jumping for joy (frames timed by the table 0xBA00). */
    void state2a() {
        w8(H + 0x4c, r8(H + 0x4c) + 1);
        int delay = r8(0xba00 + ((sub & 0xffff) >>> 1));
        if (delay == 0) {
            if (r8(0x10ad2) != 2) {
                return;
            }
            w8(0x10ad2, 0);
            w8(0xbda1, 8);
            w16(0xbda2, 8);
            stand();
            return;
        }
        if (delay != r8(H + 0x4c)) {
            return;
        }
        w8(H + 0x4c, 0);
        if (sub < 4 && !onGround()) {
            sub ^= 2;
            return;
        }
        advance(2);
        if (sub == 4) {
            sound(0xf, 0);
            effect(0x28, H);
        }
        if (sub == 6) {
            sound(2, 0);
        }
        if (sub == 0x18) {
            sound(0, 0);
        }
        if (sub == 0x12) {
            script(8, 0xe, 0xb966);
        }
    }

    /** 0xBA36: the pending action stored at $BDC6. */
    void state2c() {
        int action = r32(0xbdc6);
        w32(0xbdc6, 0);
        switch (action) {
            case 0xb966 -> joyJump();
            case 0xbd28 -> { // moveq #$12, d1 / bra 0xBD2E
                sub = 0x12;
                setState(0x36);
            }
            case 0xbd2c -> {
                sub = 0x1c;
                setState(0x36);
            }
            default -> callOriginal(action);
        }
    }

    /** 0xBA46: balancing on an edge. */
    void state2e() {
        w32(H + 0x28, 0);
        if ((r8(0xcad9) & 0x80) == 0) {
            stand();
            return;
        }
        if (!onGround()) {
            fall();
            return;
        }
        if (down()) {
            if (r8(W + 2) == 0) {
                w16(W, r16(W) + 1);
                sub = 0x22;
            }
            leanBack();
            return;
        }
        if (left() || right()) {
            if (r8(W + 2) == 0) {
                if (left() != facingLeft()) {
                    sub = 6;
                    turn();
                    return;
                }
                w32(H + 0x28, left() ? 0xfffe0000 : 0x20000);
                if (tick()) {
                    advance(2);
                    if (sub >= 0xe) {
                        sub = 2;
                    }
                }
            }
            // 0xBAAE
            w16(W, r16(W) + 2);
            if (s16(W) >= 0x3c) {
                wobble();
                return;
            }
            if (r8(W + 2) == 0) {
                return;
            }
            if (s16(W) <= -0x36) {
                wobbling();
                return;
            }
            sub = 2;
            w16(W + 2, 0);
            box(-0x40);
            return;
        }
        leanBack();
    }

    /** 0xBAFE. */
    private void leanBack() {
        w16(W, r16(W) - 2);
        if (s16(W) <= -0x3c) {
            wobble();
            return;
        }
        if (r8(W + 2) != 0) {
            if (s16(W) >= 0x36) {
                wobbling();
                return;
            }
            w16(W + 2, 0);
        }
        if (down()) {
            box(-0x20);
            return;
        }
        sub = 0;
        box(-0x40);
    }

    /** 0xBB1E / 0xBB20: box top -top .. height top. */
    private void box(int top) {
        w16(H + 0x16, top);
        w16(H + 0x1a, -top);
        w8(H + 0x4c, 0);
    }

    /** 0xBB30. */
    private void wobble() {
        if (r8(W + 2) != 0) {
            wobbling();
            return;
        }
        w8(W + 2, 0xff);
        sub = 0xe;
        box(-0x40);
    }

    /** 0xBACA: wobbling animation, a fall after a number of rounds (+3). */
    private void wobbling() {
        if (!tick()) {
            return;
        }
        int end = 0x18, rounds = 4;
        if (sub >= end) {
            end = 0x22;
            rounds = 2;
        }
        advance(2);
        if (sub < end) {
            return;
        }
        advance(-0xa);
        w8(W + 3, r8(W + 3) + 1);
        if ((byte) rounds > (byte) r8(W + 3)) {
            return;
        }
        sound(1, 0);
        sub = 0;
        setState(0x30);
    }
}
