package bubba.game;

import bubba.world.Actor;

import bubba.cpu.GameMemory;

/**
 * Exact port of the object behaviour interpreters: engine 0 (0xE6EC, table 0xE39A), engine 4
 * (0xE4EA, table 0xE2F2, moves with map collisions) and engine 8 (0xEAAE, table 0xE442,
 * physics). a5 = object, script pointer +$10.
 * <p>
 * Entry (0xE4EE): +$20/+$24 = position; then opcodes run until one ends the frame (0xE504):
 * velocity +$28/+$2C = position - saved position, script pointer stored back. Dispatch goes
 * through the jump tables in memory like the original (each opcode = a "bra.w" to its handler),
 * and the handlers are identified by address.
 * <p>
 * Not yet ported (run on the interpreter as fragments until they come back to the dispatcher):
 * the collision moves 0xE522 / 0xE53E (engine 4) and the physics step 0xEAB6 (engine 8).
 */
final class BehaviourPort {

    private static final int DISPATCH = 0xe4fe, END = 0xe504;

    private BehaviourPort() {
    }

    /** 0xF00C: big objects' interpreter (table 0xEF64), called by 0xF04E. */
    static void engineBig(GameMemory m, Actor o) {
        run(m, o, 0xef64);
    }

    /** The behaviour script of o for one frame, by the engine routine of its type (table 0xDF2C). */
    static void engine(GameMemory m, Actor o, int routine) {
        switch (routine) {
            case 0xe6ec -> run(m, o, 0xe39a);
            case 0xe4ea -> run(m, o, 0xe2f2);
            case 0xeaae -> run(m, o, 0xe442);
            default -> throw new IllegalStateException(String.format("behaviour engine $%X of %s", routine, o));
        }
    }

    private static void run(GameMemory m, Actor o, int table) {
        o.lastX(o.x());
        o.lastY(o.y());
        int a4 = o.behaviour();
        for (int guard = 0; guard < 10000; guard++) {
            int op = (short) m.read16(a4);
            a4 += 2;
            int entry = table + op;
            if (m.read16(entry) != 0x6000) {
                throw new IllegalStateException(String.format("behaviour opcode $%X at $%X", op, a4 - 2));
            }
            int handler = entry + 2 + (short) m.read16(entry + 2);
            int next = handle(m, o, table, handler, a4);
            if (next == Integer.MIN_VALUE) {
                return; // frame ended (stored by endFrame)
            }
            a4 = next;
        }
        throw new IllegalStateException(String.format("behaviour script of $%X does not yield", o));
    }

    /** 0xE504. */
    private static int endFrame(GameMemory m, Actor o, int a4) {
        o.vx(o.x() - o.lastX());
        o.vy(o.y() - o.lastY());
        o.behaviour(a4);
        return Integer.MIN_VALUE;
    }

    private static int branch(GameMemory m, Actor o, int a4, boolean jump) {
        if (jump) {
            o.step(0);
            return a4 + (short) m.read16(a4);
        }
        return a4 + 2;
    }

    /** One opcode; returns the next script pointer, or MIN_VALUE when the frame ended. */
    private static int handle(GameMemory m, Actor o, int table, int h, int a4) {
        switch (h) {
            case 0xe6f4 -> { // destroy (0xDC90), end of frame
                ObjectLoop.destroyLater(m, o);
                return endFrame(m, o, a4);
            }
            case 0xf014 -> { // big objects: jump, flag $DC8E, end of frame
                a4 += (short) m.read16(a4);
                o.step(0);
                o.loop(0);
                m.bigJumped.set(0xff);
                return endFrame(m, o, a4);
            }
            case 0xf028 -> { // big objects: move n, dx, dy (words)
                int n = m.read16(a4), dx = m.read16(a4 + 2), dy = m.read16(a4 + 4);
                a4 += 6;
                o.px(o.px() + dx);
                o.py(o.py() + dy);
                return count(m, o, a4, n, 8);
            }
            case 0xe6fc -> { // +$44 = word of data
                int d0 = (short) m.read16(a4);
                a4 += 2;
                o.var(m.peek16(a4 - 2 + d0));
                return a4;
            }
            case 0xe708 -> { // move n, dx, dy (words)
                int n = m.read16(a4), dx = m.read16(a4 + 2), dy = m.read16(a4 + 4);
                a4 += 6;
                o.px(o.px() + dx);
                o.py(o.py() + dy);
                return count(m, o, a4, n, 8);
            }
            case 0xe72e -> { // loop n
                int n = m.read16(a4);
                a4 += 2;
                int t = (o.loop() + 1) & 0xffff;
                o.loop(t);
                if (n == t) {
                    o.loop(0);
                    return a4 + 2;
                }
                return a4 + (short) m.read16(a4);
            }
            case 0xe74a -> { // jump
                o.step(0);
                return a4 + (short) m.read16(a4);
            }
            case 0xe754 -> { // native routine
                int d0 = (short) m.read16(a4);
                a4 += 2;
                return m.levelCode.script(a4 - 2 + d0, o, a4);
            }
            case 0xe75e -> { // call
                o.behaviourReturn(a4 + 2);
                return a4 + (short) m.read16(a4);
            }
            case 0xe76c -> { // return
                return o.behaviourReturn();
            }
            case 0xe774 -> { // sound
                Sound.play(m, m.read16(a4), m.read16(a4 + 2), o);
                return a4 + 4;
            }
            case 0xe780 -> { // sound (3 parameters)
                Sound.play(m, m.read16(a4), m.read16(a4 + 2), m.read16(a4 + 4), o);
                return a4 + 6;
            }
            case 0xe78c -> { // poke a word into the script
                int d0 = (short) m.read16(a4);
                int v = m.read16(a4 + 2);
                a4 += 4;
                m.poke16(a4 - 4 + d0, v);
                return a4;
            }
            case 0xe796 -> { // set animation script
                o.animation(a4 + (short) m.read16(a4));
                o.animationTimer(0);
                o.animationLoop(0);
                return a4 + 2;
            }
            case 0xe7aa -> { // object word = v
                int d1 = (short) m.read16(a4);
                o.wordAt(d1, m.read16(a4 + 2));
                return a4 + 4;
            }
            case 0xe7b4, 0xea34, 0xea50 -> { // create an object
                int type = m.read16(a4);
                a4 += 2;
                AnimPort.spawn(m, o, h == 0xe7b4 ? 0x34 : h == 0xea34 ? 0x98 : 0x9c, type, a4);
                return a4;
            }
            case 0xe7c6 -> { // effect 0xFB58
                ObjectLoop.effect(m, o, m.read16(a4));
                return a4 + 2;
            }
            case 0xe7d0, 0xe7ea, 0xe804, 0xe81e -> { // compare object word, branch
                int d0 = (short) m.read16(a4);
                int d1 = (short) m.read16(a4 + 2);
                a4 += 4;
                int v = (short) o.wordAt(d0);
                boolean j = switch (h) {
                    case 0xe7d0 -> d1 == v;
                    case 0xe7ea -> d1 != v;
                    case 0xe804 -> d1 <= v;
                    default -> d1 >= v;
                };
                return branch(m, o, a4, j);
            }
            case 0xe838 -> { // move n, dx.l, dy.l
                int n = m.read16(a4);
                int dx = m.read32(a4 + 2), dy = m.read32(a4 + 6);
                a4 += 10;
                o.x(o.x() + dx);
                o.y(o.y() + dy);
                return count(m, o, a4, n, 12);
            }
            case 0xe860 -> { // velocity
                o.vx(m.read32(a4));
                o.vy(m.read32(a4 + 4));
                return a4 + 8;
            }
            case 0xe86c -> { // velocity limits
                int x = m.read32(a4), y = m.read32(a4 + 4);
                o.maxVx(x);
                o.minVx(-x);
                o.maxVy(y);
                o.minVy(-y);
                return a4 + 8;
            }
            case 0xe888, 0xe8fa -> { // accelerate (+ move)
                int n = m.read16(a4);
                int vx = clamp(m, o, ((short) m.read16(a4 + 2) << 8) + o.vx(), 0x8c, 0x90);
                int vy = clamp(m, o, ((short) m.read16(a4 + 4) << 8) + o.vy(), 0x94, 0x98);
                a4 += 6;
                int t = (o.step() + 1) & 0xffff;
                o.step(t);
                if (h == 0xe8fa) {
                    o.vx(vx);
                    o.vy(vy);
                    o.step(0);
                    return a4;
                }
                o.x(o.x() + vx);
                o.y(o.y() + vy);
                if (n == t) {
                    o.step(0);
                    return endFrame(m, o, a4);
                }
                return endFrame(m, o, a4 - 8);
            }
            case 0xe90a, 0xe926, 0xe942, 0xe95e -> { // compare object byte, branch
                int d0 = m.read8(a4);
                int d1 = (byte) m.read8(a4 + 1);
                a4 += 2;
                int v = (byte) o.byteAt(d0);
                boolean j = switch (h) {
                    case 0xe90a -> d1 == v;
                    case 0xe926 -> d1 != v;
                    case 0xe942 -> d1 <= v;
                    default -> d1 >= v;
                };
                return branch(m, o, a4, j);
            }
            case 0xe97a -> { // poke a byte into the script
                int d1 = (short) m.read16(a4);
                int d0 = m.read16(a4 + 2);
                a4 += 4;
                m.poke8(a4 - 4 + d1, d0);
                return a4;
            }
            case 0xe986 -> { // +$44 = byte of data
                int d0 = (short) m.read16(a4);
                a4 += 2;
                o.varByte(m.peek8(a4 - 2 + d0));
                return a4;
            }
            case 0xe992 -> { // object byte = v
                o.byteAt(m.read8(a4), m.read8(a4 + 1));
                return a4 + 2;
            }
            case 0xe99e -> { // move by velocity n frames
                int n = m.read16(a4);
                a4 += 2;
                o.x(o.x() + o.vx());
                o.y(o.y() + o.vy());
                return count(m, o, a4, n, 4);
            }
            case 0xe9c6 -> {
                o.vx(m.read32(a4));
                return a4 + 4;
            }
            case 0xe9ce -> {
                o.vy(m.read32(a4));
                return a4 + 4;
            }
            case 0xe9d6 -> { // stop the animation
                o.animation(0);
                return a4;
            }
            case 0xe9de -> { // end of the behaviour
                return endFrame(m, o, 0);
            }
            case 0xe9e4 -> { // water level / current ($10A54, $10A58)
                m.level.waterGoalPy(m.read16(a4));
                int v = (m.read8(a4 + 2) << 16) | (m.read8(a4 + 3) << 8);
                m.level.waterSpeed(v);
                return a4 + 4;
            }
            case 0xe9fe -> { // move n, dx, dy in 8.8 bytes
                int n = m.read16(a4);
                int dx = ((byte) m.read8(a4 + 2) << 16) | (m.read8(a4 + 3) << 8);
                int dy = ((byte) m.read8(a4 + 4) << 16) | (m.read8(a4 + 5) << 8);
                a4 += 6;
                o.x(o.x() + dx);
                o.y(o.y() + dy);
                return count(m, o, a4, n, 8);
            }
            case 0xea84 -> { // move n, dx, dy (bytes)
                int n = m.read16(a4);
                int dx = (byte) m.read8(a4 + 2), dy = (byte) m.read8(a4 + 3);
                a4 += 4;
                o.px(o.px() + dx);
                o.py(o.py() + dy);
                return count(m, o, a4, n, 6);
            }
            case 0xeab6 -> { // engine 8 (and engine 0 $AC): physics step
                int next = ObjectPhysics.step(m, o, a4);
                return endFrame(m, o, next);
            }
            case 0xe53e -> { // engine 4: move n, vx, vy (words) with map collisions
                return collisionMove(m, o, a4, m.read16(a4), m.read16(a4 + 2), m.read16(a4 + 4), false);
            }
            case 0xe522 -> { // engine 4: same with vx, vy in bytes (expanded to $17CD8)
                int vx = (byte) m.read8(a4 + 2), vy = (byte) m.read8(a4 + 3);
                m.layerSort.wordAt(0, m.read16(a4)); // where the original expands them
                m.layerSort.wordAt(2, vx);
                m.layerSort.wordAt(4, vy);
                return collisionMove(m, o, a4, m.read16(a4), vx, vy, true);
            }
            default -> throw new IllegalStateException(String.format("behaviour handler $%X of %s", h, o));
        }
    }

    /**
     * 0xE53E: operands: n ({@code count}; negative = keep the current velocity), vx, vy. The
     * object moves by its velocity, vertically then horizontally, each axis tested with 0xF222:
     * landing on a floor / ladder top sets +$64 and +$9F = 1, a ceiling +$9F = $FF, a wall +$9E =
     * $FF / 1 (the position is snapped to the block edge and that velocity cleared). Ends the
     * frame itself (0xE51C: script pointer stored, velocity kept).
     */
    private static int collisionMove(GameMemory m, Actor o, int a4, int count, int vx, int vy, boolean bytes) {
        o.landed(0);
        o.mapHits(0);
        boolean setVel = (short) count >= 0;
        if (setVel) {
            o.vy(vy << 16);
        }
        // vertical
        int y = o.y() + o.vy();
        int yi = (short) (y >> 16);
        int f = probe(m, o, (short) o.px(), yi);
        int dy = (short) o.boxY(), h = (short) o.boxHeight();
        boolean land = false, stopped = false;
        if ((f & 2) != 0 && (short) o.pvy() >= 0
                && (short) ((yi + dy + h - 1) & 15) <= (short) o.pvy()) {
            land = true;
        } else if ((f & 0x18) != 0 || (f & 0x21) != 0) {
            if ((short) o.pvy() < 0) {
                yi = (short) (((yi + dy + 16) & 0xfff0) - dy);
                o.floorHit(0xff);
                stopped = true;
            } else {
                land = true;
            }
        }
        if (land) {
            yi = (short) ((((yi + dy + h - 16) | 15) - dy - h) + 1);
            o.landed(0xff);
            o.floorHit(1);
            stopped = true;
        }
        if (stopped) {
            o.vy(0);
            o.y((yi & 0xffff) << 16);
        } else {
            o.y(y);
        }
        // horizontal
        if (setVel) {
            o.vx(vx << 16);
        }
        int x = o.x() + o.vx() + o.carryX() + o.pushX();
        int xi = (short) (x >> 16);
        o.carried(0);
        o.bumped(0);
        o.carrierRef(0);
        o.carryX(0);
        o.pushX(0);
        f = probe(m, o, xi, (short) o.py());
        if ((f & 0x18) != 0 || (f & 0x21) != 0) {
            int dx = (short) o.boxX(), w = (short) o.boxWidth();
            if ((short) o.pvx() < 0) {
                xi = (short) (((xi + dx + 16) & 0xfff0) - dx);
                o.wallHit(0xff);
            } else {
                xi = (short) ((((xi + dx + w - 16) | 15) - dx - w) + 1);
                o.wallHit(1);
            }
            o.vx(0);
            o.x((xi & 0xffff) << 16);
        } else {
            o.x(x);
        }
        // count (0xE6B4)
        int t = (o.step() + 1) & 0xffff;
        o.step(t);
        int n = (short) m.read16(a4);
        int next = a4 + 2;
        if (n < 0) {
            if (-n == t) {
                o.step(0);
            } else {
                next -= 4;
            }
        } else if (n == t) {
            o.step(0);
            next += bytes ? 2 : 4;
        } else {
            next -= 4;
        }
        o.behaviour(next);
        return Integer.MIN_VALUE;
    }

    /** 0xF222 at (x, y) for the object o: attribute bits. */
    private static int probe(GameMemory m, Actor o, int x, int y) {
        return MapCollision.boxAttributes(m, o, x, y);
    }

    /** Counted move: +$4E++, frame ends; at the count it is reset, else the opcode repeats. */
    private static int count(GameMemory m, Actor o, int a4, int n, int size) {
        int t = (o.step() + 1) & 0xffff;
        o.step(t);
        if (n == t) {
            o.step(0);
            return endFrame(m, o, a4);
        }
        return endFrame(m, o, a4 - size);
    }

    private static int clamp(GameMemory m, Actor o, int v, int min, int max) {
        if (v >= 0) {
            int hi = o.longAt(max);
            return v > hi ? hi : v;
        }
        int lo = o.longAt(min);
        return v < lo ? lo : v;
    }

    private static int op(GameMemory m, int a) {
        return m.read16(a);
    }
}
