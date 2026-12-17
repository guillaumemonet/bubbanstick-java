package bubba.game;

import bubba.world.Actor;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

/**
 * Exact port of the object animation interpreter 0xDF38 (jump table 0xDF4C), a5 = object.
 * The script pointer is +$0C (0 = none); the routine runs opcodes until one yields, then stores
 * the pointer back (0xDF46). Calls to other routines of the game (sound 0x7BC8/0x7BCA, spawn
 * 0x107B2, effect 0xFB58, destruction 0xDC90, native code of the scripts) go through
 * {@link Calls#call}, i.e. their Java port when there is one.
 */
final class AnimPort {

    private AnimPort() {
    }

    /** 0xDF38 (hook: a5 = object). */
    static void run(M68k c) {
        run(c, c.mem.actor(c.a[5]));
    }

    /** 0xDF38: one frame of the animation script (+$0C) of the object o. */
    static void run(M68k c, Actor o) {
        GameMemory m = c.mem;
        int a4 = o.animation();
        if (a4 == 0) {
            return;
        }
        for (int guard = 0; guard < 10000; guard++) {
            int op = m.read16(a4);
            a4 += 2;
            switch (op) {
                case 0x04 -> { // show sprite n frames
                    int n = m.read16(a4);
                    o.sprite(m.read16(a4 + 2));
                    a4 += 4;
                    int t = (o.animationTimer() + 1) & 0xffff;
                    o.animationTimer(t);
                    if (n != t) {
                        a4 -= 6;
                    } else {
                        o.animationTimer(0);
                    }
                    endFrame(m, o, a4);
                    return;
                }
                case 0x08 -> { // jump
                    a4 += (short) m.read16(a4);
                    o.animationTimer(0);
                }
                case 0x0c -> { // native 68k routine: jsr -2(a4,d0) with a4 after the operand
                    int d0 = (short) m.read16(a4);
                    a4 += 2;
                    a4 = Calls.script(c, a4 - 2 + d0, o, a4);
                }
                case 0x10 -> { // call
                    o.animationReturn(a4 + 2);
                    a4 += (short) m.read16(a4);
                }
                case 0x14 -> a4 = o.animationReturn(); // return
                case 0x18 -> { // sound d0, d1
                    Sound.play(m, m.read16(a4), m.read16(a4 + 2), o);
                    a4 += 4;
                }
                case 0x1c -> { // set behaviour script
                    o.behaviour(a4 + (short) m.read16(a4));
                    a4 += 2;
                    o.step(0);
                    o.loop(0);
                }
                case 0x20 -> { // poke a word into the script
                    int d0 = (short) m.read16(a4);
                    int v = m.read16(a4 + 2);
                    a4 += 4;
                    m.poke16(a4 - 4 + d0, v);
                }
                case 0x24, 0x28, 0x2c, 0x30 -> { // compare object word, branch
                    int d0 = (short) m.read16(a4);
                    int d1 = (short) m.read16(a4 + 2);
                    a4 += 4;
                    int v = (short) o.wordAt(d0);
                    boolean jump = switch (op) {
                        case 0x24 -> d1 == v;
                        case 0x28 -> d1 != v;
                        case 0x2c -> d1 <= v;
                        default -> d1 >= v;
                    };
                    if (jump) {
                        a4 += (short) m.read16(a4);
                        o.animationTimer(0);
                    } else {
                        a4 += 2;
                    }
                }
                case 0x34, 0x84, 0x88 -> { // create an object (0xE080 / 0xE236 / 0xE252)
                    int d0 = m.read16(a4);
                    a4 += 2;
                    spawn(c, m, o, op, d0, a4);
                }
                case 0x38 -> { // effect 0xFB58
                    ObjectLoop.effect(m, o, m.read16(a4));
                    a4 += 2;
                }
                case 0x3c -> { // object word = v
                    int d1 = (short) m.read16(a4);
                    o.wordAt(d1, m.read16(a4 + 2));
                    a4 += 4;
                }
                case 0x40 -> { // destroy (0xDC90), end of frame
                    ObjectLoop.destroyLater(m, o);
                    endFrame(m, o, a4);
                    return;
                }
                case 0x44 -> { // +$44 = word of data
                    int d0 = (short) m.read16(a4);
                    a4 += 2;
                    o.var(m.peek16(a4 - 2 + d0));
                }
                case 0x48 -> { // loop n times
                    int n = m.read16(a4);
                    a4 += 2;
                    int t = (o.animationLoop() + 1) & 0xffff;
                    o.animationLoop(t);
                    if (n == t) {
                        a4 += 2;
                        o.animationLoop(0);
                    } else {
                        a4 += (short) m.read16(a4);
                    }
                }
                case 0x4c, 0x50, 0x54, 0x58 -> { // compare object byte, branch
                    int d0 = m.read8(a4);
                    int d1 = (byte) m.read8(a4 + 1);
                    a4 += 2;
                    int v = (byte) o.byteAt(d0);
                    boolean jump = switch (op) {
                        case 0x4c -> d1 == v;
                        case 0x50 -> d1 != v;
                        case 0x54 -> d1 <= v;
                        default -> d1 >= v;
                    };
                    if (jump) {
                        a4 += (short) m.read16(a4);
                        o.animationTimer(0);
                    } else {
                        a4 += 2;
                    }
                }
                case 0x5c -> { // poke a byte into the script
                    int d1 = (short) m.read16(a4);
                    int d0 = m.read16(a4 + 2);
                    a4 += 4;
                    m.poke8(a4 - 4 + d1, d0);
                }
                case 0x60 -> { // +$44 = byte of data
                    int d0 = (short) m.read16(a4);
                    a4 += 2;
                    o.varByte(m.peek8(a4 - 2 + d0));
                }
                case 0x64 -> { // object byte = v
                    o.byteAt(m.read8(a4), m.read8(a4 + 1));
                    a4 += 2;
                }
                case 0x68 -> { // wait n frames
                    int n = m.read16(a4);
                    a4 += 2;
                    int t = (o.animationTimer() + 1) & 0xffff;
                    o.animationTimer(t);
                    if (n == t) {
                        o.animationTimer(0);
                    } else {
                        a4 -= 4;
                    }
                    endFrame(m, o, a4);
                    return;
                }
                case 0x6c -> { // end of frame
                    endFrame(m, o, a4);
                    return;
                }
                case 0x70 -> o.behaviour(0); // stop the behaviour
                case 0x74 -> { // end of the animation
                    endFrame(m, o, 0);
                    return;
                }
                case 0x78 -> { // sprite base
                    o.spriteBase(m.read16(a4));
                    a4 += 2;
                }
                case 0x7c -> { // restore the scripts saved when hit (0xF8FE)
                    o.behaviour(o.savedBehaviour());
                    o.counters(o.savedCounters());
                    o.behaviourReturn(o.savedBehaviourReturn());
                    a4 = o.savedAnimation();
                    o.animationCounters(o.savedAnimationCounters());
                    o.animationReturn(o.savedAnimationReturn());
                    o.flags(o.savedFlags());
                    endFrame(m, o, a4);
                    return;
                }
                case 0x80 -> { // leave the list $1767A
                    int b = o.solidity();
                    o.solidity(b & ~1);
                    if ((b & 1) != 0) {
                        removeSwap(m, 0x1767a, o);
                    }
                }
                case 0x8c -> { // show sprite f*2 for n frames
                    int n = m.read8(a4);
                    int f = m.read8(a4 + 1);
                    a4 += 2;
                    o.sprite(f * 2);
                    int t = (o.animationTimer() + 1) & 0xffff;
                    o.animationTimer(t);
                    if (n == t) {
                        o.animationTimer(0);
                    } else {
                        a4 -= 4;
                    }
                    endFrame(m, o, a4);
                    return;
                }
                case 0x90 -> { // join the list $1767A
                    int b = o.solidity();
                    o.solidity(b | 1);
                    if ((b & 1) == 0) {
                        int n = m.read16(0x1767a);
                        m.write16(0x1767a, n + 1);
                        m.write32(0x1767c + 4 * n, o.address);
                    }
                }
                case 0x94 -> { // sound d0, d1, d2 (0x7BCA)
                    Sound.play(m, m.read16(a4), m.read16(a4 + 2), m.read16(a4 + 4), o);
                    a4 += 6;
                }
                default -> throw new IllegalStateException(String.format(
                        "anim opcode $%X at $%X (object $%X)", op, a4 - 2, o));
            }
        }
        throw new IllegalStateException(String.format("anim script of $%X does not yield", o));
    }

    private static void endFrame(GameMemory m, Actor o, int a4) {
        o.animation(a4);
    }

    /** Spawn opcodes shared with the behaviour interpreter (0xE080 / 0xE236 / 0xE252 ...). */
    static void spawn(M68k c, GameMemory m, Actor o, int op, int type, int a4) {
        Actor child = ObjectLife.spawnChild(m, o, type & 0xffff);
        if (child == null) {
            return;
        }
        switch (op) {
            case 0x84, 0x98 -> child.varLong(o.varLong());
            case 0x88, 0x9c -> {
                child.record(o.record());
                child.behaviourReturn(child.behaviour());
                child.animationReturn(child.animation());
                child.animation(0);
                child.behaviour(0xe286);
            }
            default -> { }
        }
    }

    /** "subq.w #1,(a0); ... cmpa.l (a0)+,a5; bne; move.l d0,-(a0)": last entry into the hole. */
    static void removeSwap(GameMemory m, int list, Actor o) {
        int n = (m.read16(list) - 1) & 0xffff;
        m.write16(list, n);
        int last = m.read32(list + 2 + 4 * n);
        for (int i = 0; i <= n; i++) {
            if (m.read32(list + 2 + 4 * i) == o.address) {
                m.write32(list + 2 + 4 * i, last);
                return;
            }
        }
    }
}
