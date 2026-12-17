package bubba.game;

import bubba.world.Actor;
import bubba.world.Bubba;
import bubba.world.Stix;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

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


    /** Joystick bits (the byte $8269). */
    private static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8, FIRE = 0x80;

    private final GameMemory m;
    private final Bubba bubba;
    private final Stix stix;
    /** The joystick byte (d0 of the original). */
    private int joy;
    /** The sub-state (d1 of the original, a word), what the handler returns. */
    private int sub;

    private HeroHandlers(GameMemory m, int joy, int sub) {
        this.m = m;
        this.bubba = m.bubba;
        this.stix = m.stix;
        this.joy = joy & 0xff;
        this.sub = (short) sub;
    }

    // ------------------------------------------------------------------ hooks

    // ------------------------------------------------------------------ entries from Java

    /**
     * Runs the handler at {@code addr} (an entry of the table 0xA014) for the joystick byte and
     * the sub-state; returns the new sub-state.
     */
    static int handle(GameMemory m, int addr, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(m, joy, sub);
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
            case 0xb966 -> x.joyJump();
            case 0xb96e -> x.levelEndStart();
            default -> throw new IllegalStateException(String.format("hero state handler $%X", addr));
        }
        return x.sub;
    }

    /** 0xADDE (from 0x9EFA: below the map); returns the sub-state for the epilogue. */
    static int intoWater(GameMemory m, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(m, joy, sub);
        x.intoWater();
        return x.sub;
    }

    /** 0xA8E6 (from 0x9EFA: fire released); returns the sub-state for the epilogue. */
    static int throwStix(GameMemory m, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(m, joy, sub);
        x.throwStix();
        return x.sub;
    }

    /** 0xA970 (from 0x9EFA: fire held); returns the sub-state for the epilogue. */
    static int hitWithStix(GameMemory m, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(m, joy, sub);
        x.hitWithStix();
        return x.sub;
    }

    /** 0xB6FC (from 0x9EFA when +$1BA is set); returns the sub-state for the epilogue. */
    static int teleportStart(GameMemory m, int joy, int sub) {
        HeroHandlers x = new HeroHandlers(m, joy, sub);
        x.teleportStart();
        return x.sub;
    }

    /** 0xA652 for the level start: Bubba standing (state 0); returns the sub-state. */
    static int standing(GameMemory m) {
        HeroHandlers x = new HeroHandlers(m, 0, 0);
        x.stand();
        return x.sub;
    }

    /** 0xB96E for the level start with the end-of-level flag: jump of joy; returns the sub-state. */
    static int levelEndStart(GameMemory m) {
        HeroHandlers x = new HeroHandlers(m, 0, 0);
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
        return (bubba.facingLeft() & 0x80) != 0;
    }

    private boolean onGround() {
        return bubba.onGround() != 0;
    }

    /** not.b $4C(a1): the animation toggle; true on the frames it ends at 0 (the frame advances). */
    private boolean tick() {
        int v = ~bubba.gesture() & 0xff;
        bubba.gesture(v);
        return (v & 0x80) == 0;
    }

    /** subq.w #1 on a word; returns the new value, signed. */
    private static int decrement(IntSupplier get, IntConsumer set) {
        int t = (short) (get.getAsInt() - 1);
        set.accept(t);
        return t;
    }

    /** The sub-state + n (a word). */
    private void advance(int n) {
        sub = (short) (sub + n);
    }

    // ------------------------------------------------------------------ calls out of the group

    /** 0x7BC8: sound n, period added, from the object obj (position: volume and side). */
    static void sound(GameMemory m, int n, int period, Actor obj) {
        Sound.play(m, n, period, obj);
    }

    /** 0xAAD0 (0xAACE: period 0): a sound from Bubba. */
    private void sound(int n, int period) {
        sound(m, n, period, m.bubba);
    }

    /** 0xFB58: effect (particles) of the given type at the object. */
    private void effect(int type, Actor obj) {
        ObjectLoop.effect(m, obj, type);
    }

    /** 0x107B2: a new object of definition n at Bubba. */
    private void spawn(int n) {
        ObjectLife.spawnChild(m, m.bubba, n & 0xffff);
    }

    /** 0x79EE: palette fade of the colour list by the routine. */
    private void fade(int routine, int list) {
        Fades.request(m, routine, list, 0, 0); // 0x79EE (d0 / a2: leftovers the fade ignores)
    }

    /** 0x7956: the two screens ($8282 / $8286) cleared ($9600 bytes each). */
    private static void clearScreens(GameMemory m) {
        int a = m.screen.screen1(), b = m.screen.screen2(); // movem.l $8282(pc) (shown $8280 by the disassembly)
        for (int i = 0; i < 0x2580; i++) {
            m.write32(a + 4 * i, 0);
            m.write32(b + 4 * i, 0);
        }
    }

    // ------------------------------------------------------------------ shared

    /** 0xA318: new state (+$6C = walking, +$5B from the bit table 0xA340). */
    private void setState(int state) {
        state &= 0xffff;
        bubba.gestureCount(0);
        bubba.fireHeld(0);
        bubba.walking(state == 2 ? 0xff : 0);
        m.heroState.state(state);
        int half = state >>> 1;
        boolean bit = (r8(0xa340 + (short) (half >>> 3)) & (1 << (half & 7))) != 0;
        bubba.noThrow(bit ? 0xff : 0);
    }

    /** 0xA510: x speed towards 0 by $7BB4. */
    private void brake() {
        int v = bubba.vx();
        if (v < 0) {
            v += 0x7bb4;
            bubba.vx(v < 0 ? v : 0);
        } else {
            v -= 0x7bb4;
            bubba.vx(v >= 0 ? v : 0);
        }
    }

    /** 0xA540: turning (state 4), the current state kept in the work area. */
    private void turn() {
        m.heroWork.turnedFrom(m.heroState.state());
        setState(4);
    }

    /** 0xA674: jump (up pressed). */
    private void jumpUp() {
        sub = 0;
        startJump(0xff001078);
    }

    /** 0xA67C: state 6 with the phases long (+0) and the x speed limits (+4 / +8). */
    private void startJump(int phases) {
        int limit = (bubba.running() & 0x80) != 0 ? 0x60000 : 0x40000;
        m.heroWork.jumpPhases(phases);
        m.heroWork.maxRight(limit);
        m.heroWork.maxLeft(-limit);
        setState(6);
    }

    /** 0xA6A8: in the air (no ground). */
    private void fall() {
        if ((short) bubba.pvy() < 0) {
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
            bubba.vx(0xfffe0000);
            startWalk();
            return;
        }
        if (right()) {
            if (facingLeft()) {
                turnRound();
                return;
            }
            bubba.vx(0x20000);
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
        if (m.levelEnd.gameOver() != 0) {
            int right = (short) bubba.px() > 0x230 ? 0xff : 0;
            if (((right ^ bubba.facingLeft()) & 0x80) != 0) {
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
        m.heroWork.timer(6);
        sub = 2;
        boolean run = (short) m.heroWork.runFrames() > 0;
        bubba.running(run ? 0xff : 0);
        if (run) {
            m.heroWork.timer(0);
            sub = 0x12;
        }
        bubba.vx(facingLeft() ? -0x40000 : 0x40000);
        setState(2);
    }

    /** 0xA40A: turning round. */
    private void turnRound() {
        sub = 2;
        if (bubba.vx() != 0) {
            turn();
            return;
        }
        setState(0xe);
    }

    /** 0xA440: no direction: idle animations. */
    private void idle() {
        if ((short) m.heroWork.runFrames() > 0) {
            m.heroWork.runFrames(m.heroWork.runFrames() - 1);
        }
        int pushed = m.level.push();
        if (pushed != 0) {
            int side = (pushed & 0x80) != 0 ? 0xff : 0;
            m.level.push(0);
            if (side == bubba.facingLeft()) {
                boolean push;
                if (side != 0) {
                    push = !(bubba.carryX() > 0xfffe0000);
                } else {
                    push = !(bubba.carryX() < 0x20000);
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
        int t = decrement(m.heroWork::timer, m.heroWork::timer);
        if (t > 0) {
            brake();
            return;
        }
        if (t == 0) {
            m.heroWork.idleCount(m.heroWork.idleCount() + 1);
            int anim = m.random.word(0) & 6;
            if (anim == m.heroWork.lastIdle()) {
                anim = (anim + 2) & 6;
            }
            while (true) {
                if ((short) m.heroWork.idleCount() < 7) {
                    m.heroWork.lastIdle(anim);
                    m.heroWork.longIdle(0);
                    break;
                }
                if (anim == m.heroWork.lastLongIdle() || (bubba.holdsStix() == 0 && anim == 2)) {
                    anim = (anim + 2) & 6;
                    continue;
                }
                m.heroWork.lastLongIdle(anim);
                m.heroWork.idleCount(0);
                anim += 8;
                m.heroWork.longIdle(0xff);
                break;
            }
            m.heroWork.idleScript(0xa344 + s16(0xa344 + anim));
            m.heroWork.idleDelay(0);
        }
        // 0xA4E6: animation script (frame, delay) pairs, 0 = end
        int delay = (byte) (m.heroWork.idleDelay() - 1);
        m.heroWork.idleDelay(delay);
        if (delay > 0) {
            brake();
            return;
        }
        int script = m.heroWork.idleScript();
        int frame = r8(script);
        sub = frame;
        if (frame == 0) {
            m.heroWork.timer((m.random.byteAt(0) >>> 2) + 0x19);
            brake();
            return;
        }
        m.heroWork.idleDelay(r8(script + 1));
        sub = frame * 2;
        m.heroWork.idleScript(script + 2);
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
        if ((bubba.running() & 0x80) != 0) { // running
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
            speed = bubba.vx();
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
            speed = bubba.vx();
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
        if ((bubba.running() & 0x80) == 0 && (short) m.heroWork.timer() > 0) {
            m.heroWork.timer(m.heroWork.timer() - 1);
        }
        walk(speed);
    }

    /** 0xA530: turning round while walking. */
    private void turnWhileWalking() {
        int running = bubba.running();
        if ((running & 0x80) == 0) {
            bubba.vx(0);
        }
        sub = (short) (-2 * (byte) running);
        turn();
    }

    /** 0xA5D6: speed set, walk animation. */
    private void walk(int speed) {
        bubba.vx(speed);
        if ((short) (bubba.py() - 0x10 - m.level.surfacePy()) >= 0) {
            m.heroWork.timer(6);
            bubba.running(0);
        }
        if (!tick()) {
            return;
        }
        int first = 2, end = 0x12;
        if ((bubba.running() & 0x80) != 0) {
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
        int speed = bubba.vx();
        boolean stop;
        if (speed >= 0) {
            speed -= decel;
            stop = speed <= 0x8000;
        } else {
            speed += decel;
            stop = speed >= 0xffff8000;
        }
        if (stop) {
            if ((short) m.heroWork.timer() > 0) {
                stand();
            } else {
                m.heroWork.runFrames(4);
                standKeepingRun();
            }
            return;
        }
        // 0xA62A
        if ((bubba.running() & 0x80) == 0) {
            m.heroWork.timer(6);
            walk(speed);
            return;
        }
        int abs = speed < 0 ? -speed : speed;
        if (abs > 0x40000) {
            walk(speed);
            return;
        }
        bubba.running(0);
        sub = 0;
        bubba.gesture(0xff);
        m.heroWork.timer(6);
        walk(speed);
    }

    /** 0xA652: standing again. */
    private void stand() {
        m.heroWork.runFrames(0);
        standKeepingRun();
    }

    /** 0xA656: standing, the idle timer random. */
    private void standKeepingRun() {
        bubba.vx(0);
        bubba.running(0);
        m.heroWork.idleCount(0);
        m.heroWork.timer(m.random.byteAt(0) + 0xfa);
        sub = 0;
        setState(0);
    }

    // ------------------------------------------------------------------ state 4: turning

    /** 0xA6C4. */
    void state04() {
        if (!tick()) {
            return;
        }
        bubba.facingLeft(~bubba.facingLeft());
        afterTurn();
    }

    /** 0xA6CE: back to walking, standing or crouching after a turn / landing. */
    private void afterTurn() {
        int speed = bubba.vx();
        if (speed < 0) {
            speed = -speed;
        }
        sub = 6;
        if (m.heroWork.turnedFrom() == 0xc) {
            crouchKeeping();
            return;
        }
        if (speed <= 0x8000) {
            stand();
            return;
        }
        sub = 2;
        boolean run = speed > 0x40000;
        bubba.running(run ? 0xff : 0);
        if (run) {
            sub = 0x12;
        }
        m.heroWork.timer(6);
        setState(2);
    }

    // ------------------------------------------------------------------ state 6: jumping

    /** 0xA706. */
    void state06() {
        if (left()) {
            bubba.facingLeft(0xff);
            int speed = bubba.vx();
            if (speed == 0) {
                speed = 0xfffe0000;
            } else {
                int limit = m.heroWork.maxLeft();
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
            bubba.vx(speed);
            jumpPhases();
            return;
        }
        if (!right()) {
            brake();
            jumpPhases();
            return;
        }
        bubba.facingLeft(0);
        int speed = bubba.vx();
        if (speed == 0) {
            speed = 0x20000;
        } else {
            int limit = m.heroWork.maxRight();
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
        bubba.vx(speed);
        jumpPhases();
    }

    /** 0xA756: the jump phases (+0 of the work area). */
    private void jumpPhases() {
        int phase = (byte) m.heroWork.jumpPhase();
        if (phase < 0) {
            if (!tick()) {
                return;
            }
            if ((m.heroWork.highJump() & 0x80) != 0) {
                bubba.vy(0xfff00000);
            } else if (bubba.slowed() != 0) {
                bubba.vy(0xfff70000);
            } else {
                bubba.vy(0xfff44000);
            }
            bubba.onGround(0);
            sub = 2;
            m.heroWork.jumpPhase(m.heroWork.jumpPhase() + 1);
            return;
        }
        if (phase == 0) {
            if (bubba.vy() <= 0xfffd0000) {
                return;
            }
            m.heroWork.jumpPhase(m.heroWork.jumpPhase() + 1);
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
            if ((short) bubba.pvy() >= 0) {
                return;
            }
            m.heroWork.jumpPhase(0);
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
        bubba.boxY(0xffc0);
        bubba.boxHeight(0x40);
        if (m.player.immortal() == 0 && m.status.dead() != 0) {
            outOfEnergy();
            return;
        }
        joy &= ~UP;
        m.heroWork.jumpPhase(m.heroWork.jumpPhase() + 1);
        sound(7, 0);
        if ((short) bubba.lastPvy() >= 0xc) {
            m.heroWork.landing(0x418);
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
        int v = (m.heroWork.landing() << 1) & 0xffff;
        m.heroWork.landing(v);
        if ((v & 0x8000) != 0) {
            afterTurn();
            return;
        }
        if ((m.heroWork.landingLow() & 0x80) == 0) {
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
        if (sub >= 0x20 && onGround() && bubba.vx() == 0) {
            advance(-0x1e);
        }
        if (m.heroWork.stixTime() == 4) {
            sound(5, 0x8c);
        }
        advance(2);
        if (decrement(m.heroWork::stixTime, m.heroWork::stixTime) <= 0) {
            endOfStixAction();
            return;
        }
        if (m.heroWork.stixTime() == 2) {
            bubba.holdsStix(0);
            releaseStix(m, 0); // Stix leaves the hand
        }
    }

    /** 0xAA88: hitting with Stix. */
    void state0a() {
        if (tick()) {
            if (sub >= 0x2a && onGround()) {
                advance(-0x2a);
            }
            advance(2);
            if (decrement(m.heroWork::stixTime, m.heroWork::stixTime) <= 0) {
                endOfStixAction();
                return;
            }
            m.heroWork.swingDelay(m.heroWork.swingDelay() - 1);
            if (m.heroWork.swingDelay() == 1) {
                sound(5, 0);
            }
        }
        if (m.heroWork.swingDelay() > 1) {
            return;
        }
        stixHits(m);
    }

    /** 0xAA46: end of the throw / hit, back to the state saved in +$C (sub-state +$E). */
    private void endOfStixAction() {
        boolean upHeld = (joy & UP) != 0;
        int state = m.heroWork.stixFrom();
        sub = (short) m.heroWork.stixFromSub();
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
        if ((short) bubba.pvy() < 0) {
            m.heroWork.jumpPhase(0);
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
        bubba.onGround(0xff);
        bubba.vy(bubba.climbSpeed());
        bubba.boxY(0xffe0);
        bubba.boxHeight(0x20);
        m.heroWork.timer(2);
        m.heroWork.crouchSteps(1);
        int speed = bubba.vx();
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
            m.heroWork.crouchSteps(m.heroWork.crouchSteps() + 1);
        }
        m.heroWork.crouchBrake(speed >> 2);
        setState(0xc);
    }

    /** 0xABE6. */
    void state0c() {
        while (true) {
            bubba.walking(0);
            if (!onGround()) {
                fall();
                return;
            }
            if (sub == 0) {
                break;
            }
            boolean gettingDown = sub < 6;
            bubba.noThrow(gettingDown ? 0xff : 0);
            if (!gettingDown) {
                break;
            }
            // 0xAC4C: getting down
            if (bubba.vx() != 0) {
                bubba.vx(bubba.vx() - m.heroWork.crouchBrake());
            }
            if (!tick()) {
                return;
            }
            advance(-2);
            if (decrement(m.heroWork::crouchSteps, m.heroWork::crouchSteps) > 0) {
                return;
            }
            sub = 6;
        }
        if (!down() && !ceiling()) {
            // 0xAC8A: standing up
            bubba.noThrow(0xff);
            bubba.vx(0);
            sub = 0x10;
            if (decrement(m.heroWork::timer, m.heroWork::timer) >= 0) {
                return;
            }
            bubba.boxY(0xffc0);
            bubba.boxHeight(0x40);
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
            bubba.vx(0xfffe0000);
        } else if (right()) {
            if (facingLeft()) {
                turnCrouching();
                return;
            }
            bubba.vx(0x20000);
        } else {
            bubba.vx(0);
            sub = 0xe;
            return;
        }
        // 0xAC6E: crawling
        bubba.walking(0xff);
        bubba.gesture(bubba.gesture() + 1);
        if ((byte) bubba.gesture() < 3) {
            return;
        }
        bubba.gesture(0);
        advance(2);
        if (sub < 0xe) {
            return;
        }
        sub = 6;
    }

    /** 0xAC42. */
    private void turnCrouching() {
        bubba.vx(0);
        sub = 4;
        turn();
    }

    /**
     * 0xAAE4: something above Bubba's head (map blocks with bit 0 on the 1 or 2 columns, or a
     * solid object)? True when blocked.
     */
    private boolean ceiling() {
        int width = m.level.rowBytes();
        int row = ((short) (swap(bubba.y() + bubba.vy()) - 0x40)) >> 4;
        int x = bubba.px() + bubba.boxX();
        int col = (short) x >> 4;
        // mulu, then add.w twice: the low word only (the upper word of the product is kept and
        // the map words are then indexed with the whole long, as the original does)
        int offset = (row & 0xffff) * width;
        offset = sw(offset, offset + 2 * col);
        int columns = (x & 0xf) != 0 ? 2 : 1; // dbne count
        int map = offset + m.map.cells();
        int index = offset;
        for (int i = columns; i >= 0; i--) {
            index = sw(index, m.levelMap.cellAt(map));
            map += 2;
            if ((m.blocks.attributesLow(index) & 1) != 0) {
                return true;
            }
            index = sw(index, m.levelMap.cellAt(map - 2 + (short) width));
            if ((m.blocks.attributesLow(index) & 1) != 0) {
                return true;
            }
        }
        int x0 = (short) (bubba.boxX() + bubba.px());
        int y0 = (short) (-0x40 + bubba.py());
        int x1 = (short) (bubba.boxWidth() + x0);
        int y1 = (short) (0x20 + y0);
        int n = m.solidObjects.count();
        for (int i = 0; i < n; i++) {
            Actor o = m.solidObjects.get(i);
            int left = (short) (o.px() + o.boxX());
            if (x1 <= left) {
                continue;
            }
            if (x0 >= (short) (left + o.boxWidth())) {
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
        bubba.facingLeft(~bubba.facingLeft());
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
            bubba.gesture(0);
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
        bubba.facingLeft(~bubba.facingLeft());
        sub = 0;
    }

    // ------------------------------------------------------------------ state 12: hurt

    /** 0xAD08. */
    void state12() {
        if (!tick()) {
            return;
        }
        advance(2);
        if (decrement(m.heroWork::timer, m.heroWork::timer) > 0) {
            return;
        }
        afterHurt();
    }

    /** 0xAD18: end of the hurt animation: water, death, or back on the feet. */
    private void afterHurt() {
        if (m.heroWork.hurtFrom() == 0x14 && m.status.dead() != 0) {
            drowned();
            return;
        }
        if ((bubba.onGround() & m.status.dead()) != 0) {
            outOfEnergy();
            return;
        }
        m.status.face(0);
        int prev = m.heroWork.hurtFrom();
        if (prev == 0x16 || prev == 0x14) {
            if ((short) (bubba.py() - 0x30 - m.level.surfacePy()) >= 0) {
                m.status.face(0xe80);
                sub = bubba.holdsStix() == 0 ? 0x10 : 2;
                setState(0x14);
                return;
            }
            bubba.gravity(0xe400);
            bubba.climbSpeed(0x10000);
            if (!onGround()) {
                fallRunning();
                return;
            }
            bubba.boxY(0xffc0);
            bubba.boxHeight(0x40);
        }
        prev = m.heroWork.hurtFrom();
        boolean crouch = ((prev == 4 || prev == 8 || prev == 0x1a) && bubba.boxHeight() == 0x20) || prev == 0xc;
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
        bubba.running(0xff);
        startJump(0x1078);
    }

    // ------------------------------------------------------------------ 0xADDE: into the water

    /** 0xADDE (from 0x9EFA, below the map); the caller runs the epilogue it pushed. */
    private void intoWater() {
        bubba.boxY(0xffe0);
        bubba.boxHeight(0x20);
        swim();
    }

    /** 0xADEE: speeds cut, state $14. */
    private void swim() {
        m.status.face(0xe80);
        bubba.vx(bubba.vx() >> 1);
        bubba.vy(bubba.vy() >> 2);
        bubba.gravity(0);
        bubba.climbSpeed(0);
        bubba.running(0);
        sub = bubba.holdsStix() == 0 ? 0x10 : 0;
        if (!onGround() && m.heroState.state() != 0x16) {
            sound(8, 0);
        }
        setState(0x14);
    }

    // ------------------------------------------------------------------ state 14: swimming

    /** 0xAE38. */
    void state14() {
        if (m.player.immortal() == 0 && m.status.dead() != 0) {
            drowned();
            return;
        }
        if (sub >= 0xe) {
            if (sub == 0xe) {
                if (bubba.gesture() == 2) {
                    sub = 2;
                    bubba.gesture(0);
                }
            } else {
                if (bubba.gesture() == 3) {
                    bubba.gesture(0);
                    advance(2);
                    if (sub >= 0x18) {
                        sub = 0x12;
                    }
                }
                if (bubba.holdsStix() != 0) {
                    bubba.gesture(0);
                    sub = 0xe;
                }
            }
            joy &= 0xf0; // the stroke goes on: directions ignored
        }
        int speed;
        if (left()) {
            if (!facingLeft() && sub != 0xc) {
                sub = 0xc;
                bubba.gesture(0);
            }
            speed = bubba.vx();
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
                bubba.gesture(0);
            }
            speed = bubba.vx();
            if (speed == 0) {
                speed = 0x10000;
            } else {
                speed += 0x4000;
                if (speed > 0x40000) {
                    speed = 0x40000;
                }
            }
        } else {
            speed = bubba.vx();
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
        bubba.vx(speed);
        // vertical: current of the level ($10A58 / $10A5C), up / down
        int vy = m.level.waterSpeed() * 2;
        if ((byte) m.level.waterMove() > 0) {
            vy = -vy;
        }
        vy += bubba.vy();
        int depth = (short) (bubba.py() - 0x20 - m.level.surfacePy());
        boolean surface = false;
        if (up()) {
            if (depth >= 0) {
                vy = bubba.vy() - 0x8000;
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
                vy = bubba.vy() + 0x4000;
                if (vy > 0x40000) {
                    vy = 0x40000;
                }
            }
        } else if (depth >= 0) {
            vy = bubba.vy();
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
            m.heroWork.exitSpeed(vy);
            sub = 0;
            bubba.mark73(0);
            m.status.face(0);
            setState(0x16);
            return;
        }
        bubba.vy(vy);
        if (onGround() && (short) (depth - 0x10) < 0) {
            bubba.climbSpeed(0x10000);
            bubba.gravity(0xe400);
            sub = 6;
            m.status.face(0);
            crouchKeeping();
            return;
        }
        // 0xAFF6: swim animation
        bubba.gesture(bubba.gesture() + 1);
        if (sub < 0xe && (byte) bubba.gesture() >= 3) {
            bubba.gesture(0);
            if (sub == 0xc) {
                bubba.facingLeft(~bubba.facingLeft());
                sub = 2;
            } else {
                advance(2);
                if (sub >= 0xc) {
                    sub = 2;
                }
            }
        }
        bubba.onGround(0);
    }

    /** 0xAFA2: floating up towards the surface. */
    private int floatUp() {
        int v = bubba.vy();
        if (v < 0x20000) {
            v += 0xaaaa;
        }
        return v;
    }

    // ------------------------------------------------------------------ states 16 / 18

    /** 0xB028: out of the water. */
    void state16() {
        if (!tick() || bubba.mark73() != 0) {
            return;
        }
        bubba.climbSpeed(0x10000);
        bubba.gravity(0xe400);
        bubba.gesture(0xff);
        if (ceiling()) {
            bubba.vy(0x20000);
            bubba.mark73(0xff);
            swim();
            return;
        }
        bubba.boxY(0xffc0);
        bubba.boxHeight(0x40);
        int vy = m.heroWork.exitSpeed();
        if (vy <= 0xfff80000) {
            vy = 0;
        } else {
            vy >>= 2;
            vy += vy >> 1;
            vy += m.heroWork.exitSpeed();
        }
        bubba.vy(vy);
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

    private void sensor(int bit) {
        m.sensors.kindsLow(m.sensors.kindsLow() | (1 << bit));
    }

    /** 0xB1D8. */
    void state1a() {
        if (!onGround()) {
            fall();
            return;
        }
        if (m.heroWork.actionStart() != 0) {
            m.heroWork.actionStart(0);
            if (m.heroWork.actionFrom() != 0xc) {
                advance(2);
                Actor carrier = bubba.carrier();
                if (carrier.exists() && carrier.vy() != 0) {
                    endOfAction();
                }
                return;
            }
        }
        bubba.gesture(bubba.gesture() + 1);
        if ((byte) bubba.gesture() < 3) {
            return;
        }
        bubba.gesture(0);
        if (decrement(m.heroWork::timer, m.heroWork::timer) <= 0) {
            endOfAction();
            return;
        }
        advance(2);
        if (m.heroWork.actionFrame() != m.heroWork.timer()) {
            return;
        }
        if (m.heroWork.actionFrom() != 0xc) {
            bubba.gesture(bubba.gesture() - 2);
        }
        sensor(1);
    }

    /** 0xB238: end of the action, back to standing (or crouching). */
    private void endOfAction() {
        if (m.heroWork.actionFrom() != 0xc) {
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
        int x = (short) m.heroWork.timer();
        if (x <= 3 && x >= 2) {
            sensor(1);
        }
        bubba.gesture(bubba.gesture() + 1);
        if ((byte) bubba.gesture() < 3) {
            return;
        }
        bubba.gesture(0);
        if (decrement(m.heroWork::timer, m.heroWork::timer) <= 0) {
            endOfAction();
            return;
        }
        advance(2);
        if (m.heroWork.timer() == 1) {
            m.heroWork.stixDx(m.heroWork.stixDx() - 0x14);
            // 0xAA34
            bubba.holdsStix(0);
            releaseStix(m, 6);
            return;
        }
        if (m.heroWork.timer() == 3) {
            bubba.gesture(bubba.gesture() - 2);
        }
    }

    /** 0xB298. */
    void state1e() {
        if (tick()) {
            if (decrement(m.heroWork::timer, m.heroWork::timer) <= 0) {
                endOfAction();
                return;
            }
            advance(2);
        }
        if (sub < 4 || sub > 0x14) {
            return;
        }
        if (sub == 0x14 && (bubba.gesture() & 0x80) == 0) {
            if ((joy & FIRE) == 0) {
                return;
            }
            sub = 4;
            m.heroWork.timer(m.heroWork.timer() + 8);
        }
        sensor(6);
    }

    /** 0xB2CA. */
    void state20() {
        bubba.gesture(bubba.gesture() + 1);
        int delay = (byte) r8(0xb2f5 + (short) m.heroWork.timer());
        if (delay > (byte) bubba.gesture()) {
            return;
        }
        bubba.gesture(0);
        if (decrement(m.heroWork::timer, m.heroWork::timer) <= 0) {
            endOfAction();
            return;
        }
        if (m.heroWork.timer() == 3) {
            sensor(5);
        }
        advance(2);
    }

    /** 0xB2FE. */
    void state22() {
    }

    // ------------------------------------------------------------------ death entries

    /** 0xB300: drowned / fallen. */
    private void drowned() {
        m.levelEnd.musicStep(0xec);
        sub = 0x30;
        m.heroWork.timer(0x29);
        bubba.vy(0x10000);
        m.level.waterSpeedPx(0);
        dying();
    }

    /** 0xB31E: out of energy. */
    private void outOfEnergy() {
        m.levelEnd.musicStep(0xf8);
        sub = 0;
        m.heroWork.timer(0x19);
        bubba.vy(0);
        dying();
    }

    /** 0xB330. */
    private void dying() {
        bubba.vx(0);
        m.status.face(0x1220);
        if ((m.screen.music() & 0x80) != 0) {
            m.levelEnd.musicFade(0xff);
            w16(0xb4c4 + 0x44, 0);
            w32(0x5a72, 0xb4c4);
        }
        setState(0x24);
    }

    // ------------------------------------------------------------------ state 24: a life lost

    /** 0xB35C (the original keeps d1 / a0 / a1 on the stack around the fades and the restart). */
    void state24() {
        bubba.vx(0);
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
            m.screen.scroll(0);
            fade(0x4092, 0x999e);
        }
        if (sub < 0x2a) {
            advance(2);
            if (sub >= 0x30) {
                stand();
            }
            return;
        }
        if ((short) m.heroWork.timer() == 0x18 && m.status.lastLife() != 0) {
            w16(0xb658 - 0x14e, 0);
            w32(0x5a6e, 0xb658);
            if ((short) (m.level.waterPy() * 2) >= 0) {
                m.level.waterGoal(0x27100000);
                m.level.waterSpeedPx(8);
            }
        }
        int t = decrement(m.heroWork::timer, m.heroWork::timer);
        if (t > 0) {
            return;
        }
        if (t < 0) {
            // 0xB4AC
            if (m.status.lastLife() != 0) {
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
        int over = m.status.lastLife();
        m.status.over(over != 0 ? 0xff : 0);
        if (over != 0) {
            m.status.countdown(0);
            return;
        }
        clearScreens(m);         // 0x7956
        Respawn.checkPoint(m);   // 0xCAEA
        m.status.energyChangeLong(0x10006);
        m.status.dead(0);
        fade(0x41ca, 0x999e);
        m.heroState.scriptJoystick(0);
        m.heroState.scriptTime(0x19);
    }

    /** 0xB42E. */
    private void lastLife() {
        m.status.countdown(0);
        if (m.script.leave() == 0) {
            return;
        }
        m.script.leave(0);
        sub = 0;
        bubba.state(0);
        setState(0x28);
    }

    /** 0xB44C: the end of the drowning (sub-state $30). */
    private void drownedEnd() {
        if (m.heroWork.timer() == 0x19) {
            m.screen.scroll(0);
            fade(0x4092, 0x999e);
        }
        if (m.heroWork.timer() == 0x1a && m.status.lastLife() != 0) {
            m.level.waterGoal(0x27100000);
            m.level.waterSpeedPx(8);
            w16(0xb658 - 0x14e, 0);
            w32(0x5a6e, 0xb658);
        }
        int t = decrement(m.heroWork::timer, m.heroWork::timer);
        if (t > 0) {
            return;
        }
        if (t < 0) {
            lastLife();
            return;
        }
        int over = m.status.lastLife();
        m.status.over(over != 0 ? 0xff : 0);
        if (over != 0) {
            m.status.countdown(0);
            return;
        }
        sub = 0x2e;
        restart();
    }

    // ------------------------------------------------------------------ Stix: catch / throw / hit

    /** 0xA8E6 (from 0x9EFA, fire released): throw Stix; the caller runs the epilogue. */
    private void throwStix() {
        m.heroWork.stixFrom(m.heroState.state());
        if (climb()) {
            return;
        }
        m.heroWork.stixTime(3);
        m.heroWork.stixFromSub(bubba.subState());
        int dx = 0, dy = 0, length = 0x7f;
        int prev = m.heroWork.stixFrom();
        if (prev == 0xc) {
            bubba.vx(0);
            sub = 0x18;
            plantStix(0x1a, 0x1c, -7, 6, 4);
            return;
        }
        if (prev == 0x10) {
            m.heroWork.stixTime(m.heroWork.stixTime() + 5);
            sub = 0x1a;
        } else {
            dx = 8;
            dy = -0x4d;
            if (!onGround()) {
                m.heroWork.stixTime(m.heroWork.stixTime() + 1);
                sub = 0x2a;
                length = 3;
            } else {
                sub = 8;
                length = 2;
                if (bubba.vx() == 0) {
                    m.heroWork.stixTime(m.heroWork.stixTime() + 1);
                    sub = 0;
                    length = 2;
                }
            }
        }
        if (bubba.facingLeft() != 0) {
            dx = -dx - 0x2a;
        }
        m.heroWork.swingDx(dx);
        m.heroWork.swingDy(dy);
        m.heroWork.swingDelay(length);
        setState(0xa);
    }

    /** 0xA970 (from 0x9EFA, fire held): hit with Stix; the caller runs the epilogue. */
    private void hitWithStix() {
        m.heroWork.stixFrom(m.heroState.state());
        if (climb()) {
            return;
        }
        int dx = 0x26, dy = -0x27;
        m.heroWork.stixTime(5);
        m.heroWork.stixFromSub(bubba.subState());
        int prev = m.heroWork.stixFrom();
        if (prev == 0xc) {
            sub = 0x10;
            m.heroWork.stixTime(m.heroWork.stixTime() - 1);
            bubba.vx(0);
            dx = 0x27;
            dy = -0x14;
        } else if (prev == 0x10) {
            m.heroWork.stixTime(m.heroWork.stixTime() - 1);
            sub = 0x18;
            dx = 0;
            dy = -0x48;
        } else if (!onGround()) {
            m.heroWork.stixTime(m.heroWork.stixTime() - 1);
            sub = 0x20;
            dx = 0x32;
            dy = -0x35;
        } else {
            sub = 0;
            if (bubba.vx() != 0) {
                sub = 0xa;
                m.heroWork.stixTime(m.heroWork.stixTime() - 2);
                sound(5, 0x8c);
            }
        }
        m.heroWork.stixDx(dx);
        m.heroWork.stixDy(dy);
        setState(8);
    }

    /**
     * 0xA82E: pushing towards a ledge against a wall, standing still on the ground: drops its
     * return address and does a climbing action (table 0xA8DA by the wall bits of +$68).
     * Returns true when it did (the caller's code is skipped).
     */
    private boolean climb() {
        int prev = m.heroWork.stixFrom();
        if (prev == 0x10 || prev == 0xc) {
            return false;
        }
        if (bubba.lastContacts() < 0x800 || !onGround()) {
            return false;
        }
        if (bubba.wallPy() != bubba.py()) {
            return false;
        }
        int facing = bubba.facingLeft();
        if (facing != bubba.wallFacing()) {
            return false;
        }
        // btst d1, d0 with d1 = facing + 3: right (bit 3) facing right, left (bit 2) facing left
        if ((joy & (1 << ((facing + 3) & 31))) == 0) {
            return false;
        }
        int walls = bubba.lastContacts();
        if ((walls & (1 << ((0xb - facing) & 31))) == 0) { // bit $B facing right, $C facing left
            return false;
        }
        if (bubba.vy() != bubba.climbSpeed()) {
            return false;
        }
        Actor carrier = bubba.carrier();
        if (carrier.exists() && carrier.vy() != 0) {
            return false;
        }
        if ((bubba.py() & 0xf) != 0) {
            return false;
        }
        Actor obj = m.actor(m.sensors.pushed());
        if (obj.exists()) {
            int dy = (short) (obj.py() + obj.boxY() + obj.boxHeight() - bubba.py());
            if (dy < 0) {
                dy = (short) -dy;
            }
            if (dy >= 0x10) {
                return false;
            }
        }
        sub = 0;
        bubba.vx(0);
        int index = ((walls << 4) | (walls >>> 12)) & 0xe;
        int target = 0xa8da + s16(0xa8da + index);
        switch (target) {
            case 0xb09e -> climbStep(0x1c, 6);
            case 0xb0a4 -> climbStep(0x1a, 5);
            case 0xb1b6 -> {
                markPoint(0x14, -0x14);
                m.heroWork.timer(0xd);
                setState(0x1e);
            }
            case 0xb1c6 -> {
                markPoint(0x14, -4);
                m.heroWork.timer(7);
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
        Actor obj = m.actor(m.sensors.pushed());
        if (obj.exists()) {
            if ((short) obj.boxHeight() >= 0x30) {
                climbHigh(state, time);
            } else {
                climbLow(state, time);
            }
            return;
        }
        int dx = bubba.boxX() + bubba.boxWidth();
        if (facingLeft()) {
            dx = -dx - 1;
        }
        int col = (short) (dx + bubba.px()) >> 4;
        int row = (short) (bubba.py() - 1) >> 4;
        int width = m.level.rowBytes();
        int offset = (row & 0xffff) * width;
        offset = sw(offset, offset + 2 * col); // add.w on the mulu long, used whole
        int map = m.map.cells();
        // the sub-state (d1) is the column offset when the action is not taken
        sub = (short) (2 * col);
        if (m.blocks.attributes(m.levelMap.cellAt(map + offset)) >= 0x800) {
            if (m.heroState.state() != 0xc) {
                return;
            }
            sub = 0x18;
            plantStix(state, 0x11, -7, time, 4);
            return;
        }
        if (m.heroState.state() == 0xc) {
            return;
        }
        offset = sw(offset, offset - width);
        int above = m.levelMap.cellAt(map + offset);
        offset = sw(offset, offset - width);
        if (m.blocks.attributes(above) >= 0x800) {
            climbLow(state, time);
            return;
        }
        if (m.blocks.attributes(m.levelMap.cellAt(map + offset)) < 0x800) {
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
        m.heroWork.actionFrom(m.heroState.state());
        m.heroWork.stixDx(dx);
        m.heroWork.stixDy(dy);
        if (facingLeft()) {
            dx = -dx;
        }
        m.heroWork.actionFrame(frame);
        m.heroWork.actionStart(0xff);
        stix.px(dx + bubba.px());
        stix.py(dy + bubba.py());
        m.heroWork.timer(time);
        Actor obj = m.actor(m.sensors.pushed());
        if (obj.exists() && (state & 0xffff) != 0x1a) {
            stix.target(obj.address);
            obj.stuckByStix(0xff);
        }
        setState(state);
    }

    /** 0xB19C: point (dx, dy) from Bubba (mirrored when facing left) into $17510. */
    private void markPoint(int dx, int dy) {
        if (facingLeft()) {
            dx = -dx;
        }
        m.sensors.pointX(dx + bubba.px());
        m.sensors.pointY(dy + bubba.py());
    }

    // ------------------------------------------------------------------ 0xBDEA

    /** 0xBDEA: Stix leaves Bubba's hand ({@code state} = Stix's new state, a word). */
    static void releaseStix(GameMemory m, int state) {
        state &= 0xffff;
        m.stix.boxX(0xfff8);
        m.stix.boxY(0);
        m.stix.boxWidth(0x10);
        m.stix.boxHeight(8);
        m.stixBox.lastMoves(0);
        int dx = m.heroWork.stixDx();
        int dy = m.heroWork.stixDy();
        int frame = 4;
        int vx = 0xc0000, vy = 0;
        boolean left = (m.bubba.facingLeft() & 0x80) != 0;
        m.stix.facing(left ? 0xff : 0);
        if (left) {
            dx = -dx;
            frame = 0xc;
            vx = -vx;
        }
        int speed = Stix.ADDRESS + 0x28;
        int spin = 8;
        if (m.heroWork.stixFrom() == 0x10) {
            frame = 0;
            vx = 0;
            vy = 0xfff40000;
            spin = 4;
            speed = Stix.ADDRESS + 0x2c;
        }
        m.stix.x((dx << 16) + m.bubba.x());
        m.stix.y((dy << 16) + m.bubba.y());
        m.stix.phaseState(state);
        if (state == 6) {
            sound(m, 0xb, 0, m.stix);
            spin = -5;
            vx = 0;
            vy = 0;
            m.stix.facing(~m.stix.facing());
            frame = (0x10 - m.stix.facing()) & 0xff;
        } else {
            m.stix.target(speed);
        }
        m.stix.flightTimer(spin);
        m.stix.direction(frame);
        m.stix.vx(vx);
        m.stix.vy(vy);
        m.stixBox.longBox(state == 0 ? 0xff : 0);
    }

    // ------------------------------------------------------------------ 0xF7FE: Stix hits

    /**
     * 0xF7FE: the objects with hit points (+$9D) in Stix's swing box hit (2 points): effect $17
     * between Stix and the object, then either the "hurt" scripts of the type (definition +$18)
     * or a sound, the score and the object's end.
     */
    static void stixHits(GameMemory m) {
        bubba.world.Bubba h = m.bubba;
        int x0 = (short) (h.px() + m.heroWork.swingDx() + h.pvx());
        int y0 = (short) (h.py() + m.heroWork.swingDy());
        int x1 = (short) (x0 + 0x2a);
        int y1 = (short) (y0 + 0x40);
        int n = m.objects.count();
        for (int i = 0; i < n; i++) {
            Actor o = m.objects.get(i);
            if (o.strength() == 0 || o.timer() != 0) {
                continue;
            }
            int left = (short) (o.px() + o.boxX());
            if (x1 <= left || x0 >= (short) (left + o.boxWidth())) {
                continue;
            }
            int top = (short) (o.py() + o.boxY());
            if (y1 <= top || y0 >= (short) (top + o.boxHeight())) {
                continue;
            }
            new HeroHandlers(m, 0, 0).hitObject(o, x0, y0, x1, y1);
        }
    }

    private void hitObject(Actor o, int x0, int y0, int x1, int y1) {
        // the effect half way between the swing box's centre and the object's centre
        int cx = (short) (x0 + ((short) (x1 - x0) >> 1));
        int cy = (short) (y0 + ((short) (y1 - y0) >> 1));
        int ox = (short) (o.px() + o.boxX() + ((short) o.boxWidth() >> 1));
        int oy = (short) (o.py() + o.boxY() + ((short) o.boxHeight() >> 1));
        int px = (short) (cx + ((short) (ox - cx) >> 1));
        int py = (short) (cy + ((short) (oy - cy) >> 1));
        bubba.world.Particle particle = ObjectLoop.effect(m, o, 0x17); // always one particle
        particle.x(swap(px)); // its position, instead of the object's
        particle.y(swap(py)); // (movem.w sign-extended, swap)
        int objX = o.px();
        int type = 0x111a6 + (short) (o.type() * 2);
        type += s16(type);
        if (r8(type + 0x17) == 0) {
            // 0xF95E
            sound(m, 0xc, 0, o);
            int hp = (byte) (o.strength() - 2);
            o.strength(hp);
            if (hp <= 0) {
                o.strength(0);
                HeroContacts.addScore(m, o);
                ObjectLoop.destroyLater(m, o);
            }
            o.timer(8);
            return;
        }
        int scripts = type + 0x18;
        int hp = (byte) (o.strength() - 2);
        o.strength(hp);
        if (hp <= 0) {
            o.strength(0);
            HeroContacts.addScore(m, o);
            scripts += 6;
        }
        o.savedFlags(o.flags());
        o.solidity(o.solidity() & ~4);
        o.savedBehaviour(o.behaviour());
        o.savedCounters(o.counters());
        o.savedBehaviourReturn(o.behaviourReturn());
        o.savedAnimation(o.animation());
        o.savedAnimationCounters(o.animationCounters());
        o.savedAnimationReturn(o.animationReturn());
        o.counters(0);
        o.animationCounters(0);
        o.timer(0x7fff);
        int behaviour = scripts + s16(scripts);
        scripts += 2;
        if ((short) objX < (short) bubba.px()) {
            behaviour += 2;
            scripts += 2;
        }
        behaviour += s16(behaviour);
        o.behaviour(behaviour);
        scripts += s16(scripts);
        o.animation(scripts);
        o.step(0);
        o.loop(0);
        o.animationTimer(0);
        o.animationLoop(0);
    }

    // ------------------------------------------------------------------ states 30-36

    /** 0xBB3E: Stix landing on the head. */
    void state30() {
        if (sub != 0 && sub < 6) {
            if (onGround()) {
                sound(0xf, 0);
                bubba.vx(0);
                sub = 6;
                bubba.gesture(0xff);
                effect(0x28, m.bubba);
                return;
            }
            if (!tick()) {
                return;
            }
            sub ^= 6;
            return;
        }
        bubba.gesture(bubba.gesture() + 1);
        if ((byte) bubba.gesture() < 2) {
            return;
        }
        if (sub == 6) {
            sound(2, 0);
        }
        bubba.gesture(0);
        advance(2);
        if (sub < 0x12) {
            return;
        }
        if (m.player.immortal() == 0 && m.status.dead() != 0) {
            outOfEnergy();
            return;
        }
        bubba.timer(8);
        m.status.face(0);
        stand();
    }

    /** 0xBBC4: thrown in the air by an object ($1112E: held). */
    void state32() {
        if (m.contacts.guardActive() != 0) {
            advance(2);
            if (sub < 6) {
                return;
            }
            sub = 0;
            return;
        }
        if (sub < 6) {
            sub = 6;
            bubba.vx((short) m.heroWork.hurtSide() >= 0 ? -0x80000 : 0x80000);
            bubba.vy(0xfff90000);
            bubba.gravity(0xe400);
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
        bubba.vx(0);
        bubba.timer(0);
        if (m.heroWork.hurtFrom() == 0xc) {
            m.heroWork.hurtFrom(0);
        }
        afterHurt();
    }

    /** 0xBC3E: carried away (end of the level). */
    void state34() {
        if (sub <= 6 && !(sub == 6 && m.contacts.swallowed() == 0) && bubba.gestureCount() == 0) {
            // a random sound among 3 (0xF7E2: the next of -1, 0, 1)
            m.random.next();
            int dir = HeroContacts.direction((short) m.joyDirection.get(), (short) m.random.word(1));
            m.joyDirection.set(dir);
            sound(dir + 3, 0);
        }
        bubba.x(bubba.x() + bubba.vx());
        bubba.y(bubba.y() + bubba.vy());
        if (m.contacts.swallowed() == 0) {
            if (!tick()) {
                return;
            }
        } else {
            bubba.gestureCount(bubba.gestureCount() + 1);
            if (bubba.gestureCount() != r16(0xbccc + sub)) {
                return;
            }
            bubba.gestureCount(0);
        }
        // 0xBCA8
        if (sub < 0x18) {
            advance(2);
            return;
        }
        if (m.contacts.caught() != 0) {
            m.contacts.caught(1);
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
        bubba.gravity(0xe400);
        bubba.climbSpeed(0x10000);
        bubba.timer(0);
        m.status.dead(0);
        m.status.face(0);
        stand();
    }

    /** 0xBD34: a scripted walk (frames timed by the table 0xBD90). */
    void state36() {
        bubba.vx(0);
        bubba.gestureCount(bubba.gestureCount() + 1);
        if ((bubba.gestureCount() & 0xff) != r8(0xbd90 + ((sub & 0xffff) >>> 1))) {
            return;
        }
        bubba.gestureCount(0);
        int action, time;
        if (sub == 0x10) {
            action = 0xbd28;
            time = 0xe;
        } else if (sub > 0x1a) {
            m.status.over(0xff);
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
        m.heroWork.pendingAction(action);
        m.heroState.scriptJoystick(joystick);
        m.heroState.scriptTime(time);
        stand();
    }

    // ------------------------------------------------------------------ states 26-2E

    /** 0xB6FC (from 0x9EFA when +$1BA is set): teleport start; the caller runs the epilogue. */
    private void teleportStart() {
        sound(4, 0);
        m.status.teleport(0);
        m.heroWork.timer(6);
        m.heroWork.teleportWait(6);
        m.heroWork.teleportFlags(0);
        bubba.gravity(0);
        bubba.climbSpeed(0);
        bubba.running(0);
        bubba.vx(0);
        bubba.vy(0);
        bubba.timer(0x3e8);
        sub = 0;
        setState(0x26);
    }

    /** 0xB736: teleport (fade out, new place, fade in). */
    void state26() {
        bubba.x(bubba.x() + bubba.vx());
        bubba.y(bubba.y() + bubba.vy());
        if (!tick()) {
            return;
        }
        if (sub != 6) {
            teleportNext();
            return;
        }
        m.motion.attributesHigh(m.motion.attributesHigh() & ~4);
        if ((byte) (m.status.teleportKind() - 2) >= 0) {
            teleportFade();
            return;
        }
        if (m.status.teleportHidden() != 0) {
            if (m.heroWork.pending() == 0) {
                return;
            }
            m.heroWork.pending(0);
            spawn(0x19);
            return;
        }
        if (m.heroWork.faded() == 0) {
            if (decrement(m.heroWork::timer, m.heroWork::timer) > 0) {
                return;
            }
            m.status.teleportHidden(0xff);
            m.heroWork.faded(0xff);
            m.heroWork.pending(0xff);
            return;
        }
        if (m.status.teleportHeld() == 0 && decrement(m.heroWork::teleportWait, m.heroWork::teleportWait) > 0) {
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
            bubba.vx(0);
            bubba.vy(0);
            bubba.gravity(0xe400);
            bubba.climbSpeed(0x10000);
            bubba.onGround(0xff);
            bubba.boxY(0xffc0);
            bubba.boxHeight(0x40);
            bubba.timer(0);
            m.heroState.scriptJoystick(0);
            if (m.heroState.scriptTime() == 0) {
                m.heroState.scriptTime(1);
            }
            stand();
            return;
        }
        advance(2);
    }

    /** 0xB7BE: fade out, then Bubba at the destination (+$1BE / +$1C0), objects reloaded, fade in. */
    private void teleportFade() {
        if ((m.heroWork.faded() & 0x80) == 0) {
            m.status.teleportHidden(0xff);
            m.heroWork.faded(0xff);
            m.heroWork.pending(0xff);
            fade((byte) m.status.teleportKind() < 3 ? 0x407a : 0x4092, 0x9966);
            return;
        }
        if ((short) m.fade.steps() > 0) {
            return;
        }
        if (m.heroWork.pending() == 0) {
            teleportSound();
            return;
        }
        if (m.status.teleportKind() == 3) {
            m.status.over(0xff);
            return;
        }
        m.heroWork.pending(0);
        int x = swap((short) m.status.teleportX());
        int y = swap((short) m.status.teleportY());
        bubba.x(x);
        bubba.y(y);
        m.motion.lastX(x);
        m.motion.lastY(y);
        m.camera.x(x - 0x900000);
        m.camera.y(y - 0x900000);
        m.status.dead(0);
        m.status.teleportHidden(0);
        m.camera.vx(0);
        m.contacts.reload(0xff);
        Respawn.loadObjects(m);  // 0x102C4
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
                bubba.facingLeft(0);
            }
            advance(2);
        }
        climbOut();
    }

    /** 0xB8D6: climbing out by the steps of the table 0xB952 (camera shifted). */
    private void climbOut() {
        if ((bubba.gesture() & 0x80) == 0 || sub < 0x14) {
            return;
        }
        w16(0x61b62, 0); // chip hunk +$1B62
        if ((short) bubba.state() >= 0x12) {
            return;
        }
        int step = (short) bubba.state();
        bubba.state(bubba.state() + 2);
        int dx = (byte) r8(0xb952 + step);
        int dy = (byte) r8(0xb953 + step);
        bubba.px(bubba.px() + dx);
        m.cameraLimits.bubbaY(m.cameraLimits.bubbaY() - dy);
    }

    /** 0xB90C. */
    private void leaving() {
        int flag = (byte) m.script.leave();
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
            m.heroWork.timer(0x10);
            spawn(0x21);
        }
        if (sub < 0x10) {
            advance(2);
            climbOut();
            return;
        }
        if (decrement(m.heroWork::timer, m.heroWork::timer) != 0) {
            climbOut();
            return;
        }
        m.script.left(0xff);
    }

    /** 0xB966: jump of joy, then state 2A. */
    void joyJump() {
        bubba.vx(0);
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
        m.heroWork.timer(0);
        setState(0x2a);
    }

    /** 0xB97E: jumping for joy (frames timed by the table 0xBA00). */
    void state2a() {
        bubba.gesture(bubba.gesture() + 1);
        int delay = r8(0xba00 + ((sub & 0xffff) >>> 1));
        if (delay == 0) {
            if (m.script.joyEnd() != 2) {
                return;
            }
            m.script.joyEnd(0);
            m.heroState.scriptJoystick(8);
            m.heroState.scriptTime(8);
            stand();
            return;
        }
        if (delay != bubba.gesture()) {
            return;
        }
        bubba.gesture(0);
        if (sub < 4 && !onGround()) {
            sub ^= 2;
            return;
        }
        advance(2);
        if (sub == 4) {
            sound(0xf, 0);
            effect(0x28, m.bubba);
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
        int action = m.heroWork.pendingAction();
        m.heroWork.pendingAction(0);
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
            default -> throw new IllegalStateException(String.format("pending action $%X", action));
        }
    }

    /** 0xBA46: balancing on an edge. */
    void state2e() {
        bubba.vx(0);
        if ((m.motion.feetLow() & 0x80) == 0) {
            stand();
            return;
        }
        if (!onGround()) {
            fall();
            return;
        }
        if (down()) {
            if (m.heroWork.wobbling() == 0) {
                m.heroWork.balance(m.heroWork.balance() + 1);
                sub = 0x22;
            }
            leanBack();
            return;
        }
        if (left() || right()) {
            if (m.heroWork.wobbling() == 0) {
                if (left() != facingLeft()) {
                    sub = 6;
                    turn();
                    return;
                }
                bubba.vx(left() ? 0xfffe0000 : 0x20000);
                if (tick()) {
                    advance(2);
                    if (sub >= 0xe) {
                        sub = 2;
                    }
                }
            }
            // 0xBAAE
            m.heroWork.balance(m.heroWork.balance() + 2);
            if ((short) m.heroWork.balance() >= 0x3c) {
                wobble();
                return;
            }
            if (m.heroWork.wobbling() == 0) {
                return;
            }
            if ((short) m.heroWork.balance() <= -0x36) {
                wobbling();
                return;
            }
            sub = 2;
            m.heroWork.wobble(0);
            box(-0x40);
            return;
        }
        leanBack();
    }

    /** 0xBAFE. */
    private void leanBack() {
        m.heroWork.balance(m.heroWork.balance() - 2);
        if ((short) m.heroWork.balance() <= -0x3c) {
            wobble();
            return;
        }
        if (m.heroWork.wobbling() != 0) {
            if ((short) m.heroWork.balance() >= 0x36) {
                wobbling();
                return;
            }
            m.heroWork.wobble(0);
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
        bubba.boxY(top);
        bubba.boxHeight(-top);
        bubba.gesture(0);
    }

    /** 0xBB30. */
    private void wobble() {
        if (m.heroWork.wobbling() != 0) {
            wobbling();
            return;
        }
        m.heroWork.wobbling(0xff);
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
        m.heroWork.wobbles(m.heroWork.wobbles() + 1);
        if ((byte) rounds > (byte) m.heroWork.wobbles()) {
            return;
        }
        sound(1, 0);
        sub = 0;
        setState(0x30);
    }
}
