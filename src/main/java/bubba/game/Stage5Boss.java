package bubba.game;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;

import java.util.Map;

/**
 * The final boss of stage 5 (level file "6"): the object-script natives of its parts. The parts
 * are the objects whose addresses are kept at $10AEA, $10AEE, $10AF2, $10AF6, $10AFA (body
 * pieces) and $10AFE (the brain: its +$9D is the boss energy, beaten at $6C or below). $10AD6 =
 * the phase, $10ADA = the sequencer counter (0x14E9C clears it).
 * <p>
 * $12356 is the end of the game: $108E9 set, then 1000 frames of the recorded exit walk
 * ($BDA1 / $BDA2), after which the level ends and the ending starts.
 * <p>
 * The routines are plain Java methods on the game memory; at each hook address a thin adapter
 * reads the input registers, calls them and leaves every register (d0-d7/a0-a6) with the final
 * value the original routine gives it.
 */
final class Stage5Boss {

    private static final int[] ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
    private static final int P0 = 0x10aea, P1 = 0x10aee, P2 = 0x10af2, P3 = 0x10af6, P4 = 0x10afa,
            BRAIN = 0x10afe, PHASE = 0x10ad6;
    /** The sequencer counter. */
    private static final int SEQUENCER = 0x10ada;
    /** Bubba's x (16.16) at $10912, his y at $10916. */
    private static final int HERO_X = 0x10912, HERO_Y = 0x10916;
    /** The boss energy (byte, in the brain). */
    private static final int ENERGY = 0x9d;
    /** Returned by the methods choosing the next script when the script goes on (a4 unchanged). */
    private static final int KEEP = 0;

    private Stage5Boss() {
    }

    private static void add(Map<Integer, Ports.Port> m, int addr, M68k.Hook h) {
        m.put(addr, new Ports.Port() {
            @Override
            public void run(M68k c) {
                h.run(c);
            }

            @Override
            public int[] outputs() {
                return ALL;
            }
        });
    }

    /** a4 = the next script, unless {@link #KEEP}. */
    private static void jump(M68k c, int script) {
        if (script != KEEP) {
            c.a[4] = script;
        }
    }

    static void register(Map<Integer, Ports.Port> m) {
        add(m, 0x12356, c -> { // the end of the game
            endOfGame(c.mem);
            c.a[0] = 0xbda4;
        });
        add(m, 0x12414, c -> { // (a0): random x offset -8..7, no position
            drawRandom(c, 1);
            int dx = (c.d[1] & 0xf) - 8;
            nudgeX(c.mem, c.a[0], dx);
            c.d[1] = sw(c.d[1], dx);
        });
        add(m, 0x12508, c -> nearPart1(c, 0x1e));
        add(m, 0x12522, c -> nearPart1(c, 7));
        add(m, 0x124d2, c -> {
            nearPart1(c, 0x1e);
            releaseUnlessFlag(c);
        });
        add(m, 0x124d6, c -> {
            nearPart1(c, 7);
            releaseUnlessFlag(c);
        });
        add(m, 0x1380E, c -> {
            restoreSavedPosition(c.mem);
            c.a[0] = 0x10a62;
        });
        add(m, 0x148e2, Stage5Boss::spawnRandom);
        add(m, 0x14aba, c -> { // a new random frame (2, 4 or 6, not the current one)
            GameMemory g = c.mem;
            int obj = c.a[5];
            drawRandom(c, 0);
            int current = g.read16(obj + 0x44);
            int frame = newRandomFrame(g, obj, c.d[1]);
            c.d[2] = sw(c.d[2], current);
            c.d[1] = sw(c.d[1], frame + 0x104);
        });
        add(m, 0x14b44, c -> leap(c, false));
        add(m, 0x14b82, c -> leap(c, true));
        add(m, 0x14bda, c -> atPart1(c, 0xff0b));
        add(m, 0x14be0, c -> atPart1(c, 0x22));
        add(m, 0x14dbe, c -> c.a[0] = copyPositionOf(c.mem, c.a[5], P2));
        add(m, 0x14eba, c -> { // the parts gather on part 0 (x), 30 lower
            GameMemory g = c.mem;
            gatherOnPart0(g, c.a[5]);
            c.a[1] = 0x14f1a;
            c.a[2] = g.read32(P4);
            belowPart0(c, P4);
        });
        add(m, 0x1505a, c -> belowPart0(c, P4));
        add(m, 0x16628, c -> belowPart0(c, P3));
        add(m, 0x1507c, c -> {
            GameMemory g = c.mem;
            setScript(g, P0, 0x10, 0x150a0);
            int part4 = setScript(g, P4, 0xc, 0x152a6);
            setScript(g, P4, 0x10, 0x152b2);
            resetSequencer(g);
            c.a[1] = part4;
            c.a[0] = SEQUENCER;
        });
        for (int a : new int[]{0x15146, 0x15872, 0x15f88}) {
            add(m, a, c -> flagBrainBeaten(c, 0x64));
        }
        for (int a : new int[]{0x161aa, 0x1635a}) {
            add(m, a, c -> flagBrainBeaten(c, 0x46));
        }
        add(m, 0x16618, c -> flagBrainBeaten(c, 0x44));
        add(m, 0x1529c, c -> {
            c.mem.write8(PHASE, c.mem.read8(c.a[5] + 0x64));
            c.a[0] = PHASE;
        });
        add(m, 0x15440, c -> { // y speed -(4 - n), n counting up
            int n = c.mem.read8(c.a[5] + 0x44);
            c.d[1] = riseSpeed(c.mem, c.a[5]);
            c.d[0] = sb(c.d[0], n);
        });
        add(m, 0x154a2, c -> {
            GameMemory g = c.mem;
            int part4 = g.read32(P4);
            int x = g.read16(part4 + 2) + 6;
            g.write16(c.a[5] + 2, x);
            c.a[0] = part4;
            c.d[0] = sw(c.d[0], x);
        });
        add(m, 0x154d0, c -> { // parts 0-2 to part 3's x
            GameMemory g = c.mem;
            int x = g.read32(g.read32(P3) + 2);
            arrange(c, P0, 3, x);
        });
        add(m, 0x154e4, c -> { // part 0 then parts 2-4 to part 1's x
            GameMemory g = c.mem;
            int x = g.read32(g.read32(P1) + 2);
            moveX(g, g.read32(P0), x);
            arrange(c, P2, 3, x);
        });
        add(m, 0x15506, c -> { // parts 1-4 to part 0's x
            GameMemory g = c.mem;
            int x = g.read32(g.read32(P0) + 2);
            arrange(c, P1, 4, x);
        });
        add(m, 0x155ee, Stage5Boss::hitSparks);
        add(m, 0x1577e, c -> {
            startScripts(c.mem, 0x157e6, 0x158ca);
            c.a[1] = 0x158ca;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x157c0, c -> {
            GameMemory g = c.mem;
            int part1 = g.read32(P1);
            g.write8(c.a[5] + 0x46, part1LowAndFacing(g, part1) ? 0xff : 0);
            c.a[0] = part1;
        });
        add(m, 0x15882, c -> c.d[0] = halveSpeed(c.mem, c.a[5] + 0x28));
        add(m, 0x1588e, c -> { // x speed towards Bubba's x (kept within $1B0..$2B0)
            c.d[0] = aimAtHero(c.mem, c.a[5]);
            c.d[1] = 0xc;
        });
        add(m, 0x1592c, c -> {
            jump(c, slowFall(c.mem, c.a[5]));
            c.d[0] = c.mem.read32(c.a[5] + 0x44);
        });
        add(m, 0x15948, c -> c.mem.write32(c.a[5] + 0x44, c.mem.read32(c.a[5] + 0x2c)));
        add(m, 0x15950, c -> {
            startScripts(c.mem, 0x15974, 0x15a58);
            c.a[1] = 0x15a58;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x159ec, Stage5Boss::choosePhase);
        add(m, 0x15ad0, c -> {
            setScript(c.mem, P0, 0x10, 0x15ae0);
            resetSequencer(c.mem);
            c.a[1] = 0x15ae0;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x15b0c, c -> c.d[0] = slowDownX(c.mem, c.a[5]));
        add(m, 0x15b18, c -> {
            setScript(c.mem, P3, 0x10, 0x15b34);
            setScript(c.mem, P4, 0x10, 0x15b44);
            resetSequencer(c.mem);
            c.a[1] = 0x15b44;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x15be2, c -> {
            setScript(c.mem, P4, 0x10, 0x15bf2);
            resetSequencer(c.mem);
            c.a[1] = 0x15bf2;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x15c74, c -> { // parts 0-2 move with part 4 (y)
            c.d[0] = followPart4Y(c.mem);
            c.a[0] = P0 + 12;
            c.a[1] = c.mem.read32(P2);
            c.d[1] = 0xffff; // moveq #2 then dbra
        });
        add(m, 0x15c92, c -> {
            GameMemory g = c.mem;
            g.write16(c.a[5] + 0x46, 0xffff);
            setScript(g, P0, 0x10, 0x15cb4);
            setScript(g, P3, 0x10, 0x16370);
            resetSequencer(g);
            c.a[1] = 0x16370;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x15f98, c -> { // +$64 = parts 1 and 2 face different ways
            GameMemory g = c.mem;
            int facing1 = g.read8(g.read32(P1) + 0x30);
            int part2 = g.read32(P2);
            g.write8(c.a[5] + 0x64, facing1 != g.read8(part2 + 0x30) ? 0xff : 0);
            c.d[0] = sb(c.d[0], facing1);
            c.a[0] = part2;
        });
        add(m, 0x15fae, c -> {
            int brain = c.mem.read32(BRAIN);
            c.mem.write8(brain + ENERGY, 0x78);
            c.a[0] = brain;
        });
        add(m, 0x15fba, c -> {
            int part4 = setScript(c.mem, P4, 0xc, 0x15fcc);
            c.mem.write32(part4 + 0x32, 0);
            c.a[0] = part4;
            c.a[1] = 0x15fcc;
        });
        add(m, 0x1576c, c -> { // part 4 follows part 0's y speed
            GameMemory g = c.mem;
            int speed = g.read32(g.read32(P0) + 0x2c);
            int part4 = g.read32(P4);
            g.write32(part4 + 6, g.read32(part4 + 6) + speed);
            c.d[0] = speed;
            c.a[0] = part4;
        });
        add(m, 0x15250, c -> setY(c.mem, c.a[5], 0x14b0000));
        add(m, 0x13e2a, c -> { // the held object +$44 released
            int held = c.mem.read32(c.a[5] + 0x44);
            c.d[0] = held;
            if (held != 0) {
                c.mem.write8(held + 0x63, 0);
                c.a[0] = held;
            }
        });
        add(m, 0x14c36, c -> { // on part 1 (left or right of it), or the script waits
            GameMemory g = c.mem;
            int part1 = g.read32(P1);
            boolean left = (g.read8(part1 + 0x30) & 0x80) != 0;
            int flag = g.read8(0x10ad4);
            c.a[0] = part1;
            if ((flag & 0x80) != 0) {
                atPart1(c, left ? 0xff0b : 0x22);
            } else {
                c.d[0] = sb(c.d[0], flag);
                c.a[4] = left ? 0x14c2c : 0x14c22;
            }
        });
        add(m, 0x16202, c -> {
            drawRandomWords(c);
            c.d[0] = sw(c.d[0], c.d[0] & 3);
            c.mem.write16(c.a[5] + 0x46, c.d[0]);
        });
        add(m, 0x16e2c, c -> { // the carrier swings, Bubba moves with it
            GameMemory g = c.mem;
            int obj = c.a[5];
            jump(c, carrier(g, obj));
            c.d[0] = g.read32(obj + 0x28);
            c.d[1] = g.read32(obj + 0x2c);
            c.d[2] = sw(c.d[2], g.read16(0x1090e));
            c.a[0] = HERO_Y;
        });
        add(m, 0x16f0e, c -> { // object $1C at Bubba's x
            GameMemory g = c.mem;
            int obj = c.a[5];
            int x = g.read16(obj + 2);
            g.write16(obj + 2, g.read16(HERO_X));
            c.d[0] = 0x1c;
            c.a[7] -= 2;
            g.write16(c.a[7], x);
            callKeeping345(c, 0x107b2);
            g.write16(c.a[5] + 2, g.read16(c.a[7]));
            c.a[7] += 2;
        });
        add(m, 0x16f2c, c -> { // speed from the distance to Bubba (table $16F54)
            GameMemory g = c.mem;
            int obj = c.a[5];
            int distance = g.read16(obj + 2) - g.read16(HERO_X);
            if ((short) distance < 0) {
                waitForHero(g, obj);
                c.d[0] = sw(c.d[0], distance);
                c.a[4] = 0x16ee4;
                return;
            }
            int entry = speedEntry(g, (short) distance);
            c.d[0] = setSwingSpeed(g, obj, g.read16(entry));
            c.a[0] = entry;
        });
        add(m, 0x17020, c -> {
            c.mem.write16(0x10adc, c.mem.read16(0x10adc) + 1);
            c.a[0] = 0x10adc;
        });
        add(m, 0x1709e, c -> { // next position / frame of the table $170C6, until the end
            int step = c.mem.read16(SEQUENCER);
            jump(c, nextTablePosition(c.mem, c.a[5]));
            c.d[0] = sw(c.d[0], step);
            c.a[0] = SEQUENCER;
        });
        add(m, 0x173f8, c -> {
            GameMemory g = c.mem;
            int flag = g.read8(0x10ad5);
            c.d[0] = sb(c.d[0], flag);
            if ((flag & 0x80) != 0) {
                c.d[0] = sw(c.d[0], g.read16(0x10ade));
            }
            jump(c, waitForTurn(g, c.a[5]));
        });
        add(m, 0x17490, c -> {
            GameMemory g = c.mem;
            int n = g.read16(0x10ade);
            int next = nextInRow(g, c.a[5]);
            c.a[0] = 0x10ade;
            if (next != KEEP) {
                c.d[0] = sw(c.d[0], n);
                c.a[4] = next;
            } else {
                int product = n * 0x16; // mulu
                c.d[0] = sw(product, product + 0xb4);
            }
        });
        add(m, 0x15fec, c -> c.mem.write16(c.a[5] + 0x44, c.mem.read16(c.a[5] + 6)));
        add(m, 0x15ff4, c -> {
            int y = c.mem.read16(c.a[5] + 0x44) << 16;
            setY(c.mem, c.a[5], y);
            c.d[0] = y;
        });
        add(m, 0x161de, c -> {
            drawRandomWords(c);
            c.d[0] = sw(c.d[0], c.d[0] & 1);
            c.mem.write16(c.a[5] + 0x46, c.d[0]);
        });
        add(m, 0x162a0, c -> {
            GameMemory g = c.mem;
            g.write32(c.a[5] + 0xc, 0x15644);
            setScript(g, P2, 0x10, 0x162b8);
            resetSequencer(g);
            c.a[1] = 0x162b8;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x16460, c -> {
            c.a[0] = setScript(c.mem, P4, 0xc, 0x1646e);
            c.a[1] = 0x1646e;
        });
        add(m, 0x1648a, c -> {
            GameMemory g = c.mem;
            g.write32(c.a[5] + 0xc, 0x154bc);
            setScript(g, P1, 0x10, 0x164a8);
            g.write8(c.a[5] + ENERGY, 0x78);
            resetSequencer(g);
            c.a[1] = 0x164a8;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x166d2, c -> setX(c.mem, c.a[5], 0x21a0000));
        add(m, 0x166e2, c -> {
            GameMemory g = c.mem;
            g.write32(c.a[5] + 0xc, 0x154c6);
            setScript(g, P0, 0x10, 0x16706);
            setScript(g, P3, 0x10, 0x16796);
            resetSequencer(g);
            c.a[1] = 0x16796;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x16786, c -> setY(c.mem, c.a[5], 0x1770000));
        add(m, 0x167f6, c -> {
            GameMemory g = c.mem;
            g.write16(c.a[5] + 0x46, 0);
            setScript(g, P0, 0x10, 0x16816);
            setScript(g, P3, 0x10, 0x16a22);
            resetSequencer(g);
            c.a[1] = 0x16a22;
            c.a[0] = SEQUENCER;
        });
        add(m, 0x16a9c, c -> {
            int x = 0x2190000;
            c.d[1] = moveToX(c.mem, c.a[5], x);
            c.d[0] = x;
        });
        add(m, 0x16ab8, c -> {
            int part1 = c.mem.read32(P1);
            c.mem.write8(c.a[5] + 0x30, c.mem.read8(part1 + 0x30));
            c.a[0] = part1;
        });
        add(m, 0x16ad0, c -> {
            c.mem.write16(0x10ade, c.mem.read16(c.a[5] + 2));
            c.mem.write16(0x10ae0, c.mem.read16(c.a[5] + 6));
            c.a[0] = 0x10ae2;
        });
        add(m, 0x16c34, c -> {
            c.mem.write16(c.a[5] + 2, c.mem.read16(0x10ade));
            c.mem.write16(c.a[5] + 6, c.mem.read16(0x10ae0));
        });
        add(m, 0x16c42, c -> { // every part stops
            stopAllParts(c.mem, c.a[5]);
            c.a[4] = 0x16c70;
            c.a[0] = P0 + 20;
            c.a[1] = 0x16c64;
            c.a[2] = c.mem.read32(P4);
            c.d[0] = 0xffff; // moveq #4 then dbra
        });
    }

    // ------------------------------------------------------------------ random generators

    /**
     * The generator inlined in $12414 / $14ABA / $14B44: d0 = the drawn long, d1 = the new long
     * at $10894, a[reg] = $10894.
     */
    private static void drawRandom(M68k c, int reg) {
        c.d[0] = random(c.mem);
        c.d[1] = c.mem.read32(RND);
        c.a[reg] = RND;
    }

    /** The generator of $148E2 / $161DE / $16202 (a0 = $10894, movem.w: sign-extended d0-d3). */
    private static void drawRandomWords(M68k c) {
        GameMemory g = c.mem;
        c.a[0] = RND;
        int d0 = (short) g.read16(RND), d1 = (short) g.read16(RND + 2), d2 = (short) g.read16(RND + 4),
                d3 = (short) g.read16(RND + 6);
        d1 = sw(d1, d1 ^ d0);
        d2 = sw(d2, d2 ^ d1);
        d3 = sw(d3, d3 ^ d2);
        d3 = rorw(d3);
        d0 = sw(d0, d0 ^ d3);
        d2 = sw(d2, d2 + d0);
        d1 = sw(d1, d1 - d3);
        g.write16(RND, d0);
        g.write16(RND + 2, d1);
        g.write16(RND + 4, d2);
        g.write16(RND + 6, d3);
        c.d[0] = d0;
        c.d[1] = d1;
        c.d[2] = d2;
        c.d[3] = d3;
    }

    // ------------------------------------------------------------------ helpers

    /** The part whose address is kept at {@code ptr}: its script field {@code off} = script. */
    private static int setScript(GameMemory g, int ptr, int off, int script) {
        int part = g.read32(ptr);
        g.write32(part + off, script);
        return part;
    }

    /** 0x14E9C. */
    private static void resetSequencer(GameMemory g) {
        g.write16(SEQUENCER, 0);
    }

    /** Part 0's script +$10 and part 4's, their +$4E / +$4C cleared, the sequencer reset. */
    private static void startScripts(GameMemory g, int part0Script, int part4Script) {
        setScript(g, P0, 0x10, part0Script);
        int part4 = setScript(g, P4, 0x10, part4Script);
        g.write16(part4 + 0x4e, 0);
        g.write16(part4 + 0x4c, 0);
        resetSequencer(g);
    }

    /** x (16.16) at +2, the move in the x speed +$28; returns the speed. */
    private static int moveX(GameMemory g, int obj, int x) {
        int speed = x - g.read32(obj + 2);
        g.write32(obj + 0x28, speed);
        g.write32(obj + 2, x);
        return speed;
    }

    /** y (16.16) at +6, the move in the y speed +$2C; returns the speed. */
    private static int moveY(GameMemory g, int obj, int y) {
        int speed = y - g.read32(obj + 6);
        g.write32(obj + 0x2c, speed);
        g.write32(obj + 6, y);
        return speed;
    }

    /**
     * $16A9C: x = {@code x}, the start x +$20 too, the x speed +$28 = old x - x (the move
     * reversed); returns that speed.
     */
    private static int moveToX(GameMemory g, int obj, int x) {
        int speed = g.read32(obj + 2) - x;
        g.write32(obj + 0x28, speed);
        g.write32(obj + 2, x);
        g.write32(obj + 0x20, x);
        return speed;
    }

    /** x and the start x +$20. */
    private static void setX(GameMemory g, int obj, int x) {
        g.write32(obj + 2, x);
        g.write32(obj + 0x20, x);
    }

    /** y and the start y +$24. */
    private static void setY(GameMemory g, int obj, int y) {
        g.write32(obj + 6, y);
        g.write32(obj + 0x24, y);
    }

    private static int divs(int dividend, int divisor) {
        int q = dividend / (short) divisor, r = dividend % (short) divisor;
        return (r << 16) | (q & 0xffff);
    }

    /** The calls to 0x107B2 of $16F0E: a3, a4, a5 saved around (movem.l on the stack). */
    private static void callKeeping345(M68k c, int routine) {
        GameMemory g = c.mem;
        c.a[7] -= 12;
        g.write32(c.a[7], c.a[3]);
        g.write32(c.a[7] + 4, c.a[4]);
        g.write32(c.a[7] + 8, c.a[5]);
        Calls.call(c, routine);
        c.a[3] = g.read32(c.a[7]);
        c.a[4] = g.read32(c.a[7] + 4);
        c.a[5] = g.read32(c.a[7] + 8);
        c.a[7] += 12;
    }

    // ------------------------------------------------------------------ routines

    /** $12356. */
    private static void endOfGame(GameMemory g) {
        g.write8(0x108e9, 0xff);
        g.write8(0xbda1, 0);
        g.write16(0xbda2, 1000);
    }

    /** $12414: +$38 += dx, no position. */
    private static void nudgeX(GameMemory g, int obj, int dx) {
        g.write16(obj + 0x38, g.read16(obj + 0x38) + dx);
        g.write32(obj + 2, 0);
    }

    /** $1380E: $10A60 = $40, $10A62 = the word $12D58, $1089C = the long $12D5A. */
    private static void restoreSavedPosition(GameMemory g) {
        g.write16(0x10a60, 0x40);
        g.write16(0x10a62, g.read16(0x12d58));
        g.write32(0x1089c, g.read32(0x12d5a));
    }

    /** $148E2: one time in 5, a new object $9A-$9D (in turn), the script waiting at $14930. */
    private static void spawnRandom(M68k c) {
        GameMemory g = c.mem;
        drawRandomWords(c);
        if ((c.d[0] & 0xffff) >= 0x3333) {
            return;
        }
        int obj = c.a[5];
        int slot = g.read16(obj + 0x46);
        c.d[0] = sw(c.d[0], 0x9a + slot);
        int next = (slot + 1) & 0xffff;
        c.d[1] = (short) next >= 4 ? 0 : sw(c.d[1], next);
        g.write16(obj + 0x46, c.d[1]);
        push(c, c.a[4]);
        push(c, c.a[5]);
        Calls.call(c, 0x107b2);
        c.a[5] = pop(c);
        c.a[4] = pop(c);
        g.write32(c.a[5] + 0x36, c.a[4]);
        c.a[4] = 0x14930;
    }

    /** $14ABA: +$44 = a random frame 2, 4 or 6 other than the current one, +$A its image. */
    private static int newRandomFrame(GameMemory g, int obj, int rnd) {
        int current = g.read16(obj + 0x44);
        int frame = rnd & 0xffff;
        for (int guard = 0; guard < 16; guard++) {
            frame &= 6;
            if (frame != 0 && frame != current) {
                break;
            }
            frame = (frame - 6) & 0xffff;
        }
        g.write16(obj + 0x44, frame);
        g.write16(obj + 0xa, frame + 0x104);
        return frame;
    }

    /** $14B44 / $14B82: random speed, x $50000-$8C000 (to the left when d2 < 0), y up. */
    private static void leap(M68k c, boolean left) {
        c.d[2] = left ? -1 : 0;
        drawRandom(c, 0);
        int vx = (c.d[0] & 0x3c000) + 0x50000;
        if (left) {
            vx = -vx;
        }
        int vy = -((c.d[1] & 0x1f000) + 0x40000);
        c.mem.write32(c.a[5] + 0x28, vx);
        c.mem.write32(c.a[5] + 0x2c, vy);
        c.d[0] = vx;
        c.d[1] = vy;
    }

    /**
     * Words at {@code xField} / {@code yField} = part 1's position + (dx, -18); returns the y
     * written.
     */
    private static int placeByPart1(GameMemory g, int part1, int xField, int yField, int dx) {
        g.write16(xField, g.read16(part1 + 2) + dx);
        int y = (g.read16(part1 + 6) - 18) & 0xffff;
        g.write16(yField, y);
        return y;
    }

    /** $12508 / $12522: (a0) +$38/+$3C = part 1's position + (dx, -18). */
    private static void nearPart1(M68k c, int dx) {
        int part1 = c.mem.read32(P1);
        c.d[0] = 0xffff0000 | placeByPart1(c.mem, part1, c.a[0] + 0x38, c.a[0] + 0x3c, dx);
        c.a[1] = part1;
    }

    /** $14BDA / $14BE0: the object at part 1's position + (dx, -18). */
    private static void atPart1(M68k c, int dx) {
        int part1 = c.mem.read32(P1);
        c.d[0] = 0xffff0000 | placeByPart1(c.mem, part1, c.a[5] + 2, c.a[5] + 6, dx);
        c.a[0] = part1;
    }

    /** $124D8 adapter: d0.b = the flag, a1 = $16DB4 when released. */
    private static void releaseUnlessFlag(M68k c) {
        c.d[0] = sb(c.d[0], c.mem.read8(0x10ad4));
        if (releaseUnlessHeld(c.mem, c.a[0])) {
            c.a[1] = 0x16db4;
        }
    }

    /** $124D8: unless $10AD4 is negative, the record +$40 = 0 and its script $16DB4, at rest. */
    private static boolean releaseUnlessHeld(GameMemory g, int rec) {
        if ((g.read8(0x10ad4) & 0x80) != 0) {
            return false;
        }
        g.write16(rec + 0x40, 0);
        g.write32(rec + 0x14, 0x16db4);
        g.write32(rec + 2, 0);
        return true;
    }

    /** $14DBE: the object at the position of the part kept at {@code ptr}; returns the part. */
    private static int copyPositionOf(GameMemory g, int obj, int ptr) {
        int part = g.read32(ptr);
        g.write32(obj + 2, g.read32(part + 2));
        g.write32(obj + 6, g.read32(part + 6));
        return part;
    }

    /**
     * $14EBA: the object's script $154B2, the sequencer at $48, part 0 given the scripts
     * $14F2E / $14F6E, parts 1-4 on part 0's x, 30 lower, with the frames of $14F12 and the
     * script $14F1A.
     */
    private static void gatherOnPart0(GameMemory g, int obj) {
        g.write32(obj + 0xc, 0x154b2);
        g.write16(SEQUENCER, 0x48);
        int part0 = g.read32(P0);
        g.write32(part0 + 0xc, 0x14f2e);
        g.write32(part0 + 0x10, 0x14f6e);
        int x = g.read16(part0 + 2);
        for (int i = 0; i < 4; i++) {
            int part = g.read32(P1 + 4 * i);
            g.write16(part + 0xa, g.read16(0x14f12 + 2 * i));
            g.write16(part + 2, x);
            g.write16(part + 6, g.read16(part + 6) + 0x1e);
            g.write32(part + 0x10, 0x14f1a);
        }
    }

    /** $1505A / $16628 adapter: a0 = the part, d0 = its y speed, d1 = its old y. */
    private static void belowPart0(M68k c, int ptr) {
        GameMemory g = c.mem;
        int y = g.read32(g.read32(P0) + 6) + 0x200000;
        int part = g.read32(ptr);
        c.d[1] = g.read32(part + 6);
        c.d[0] = moveY(g, part, y);
        c.a[0] = part;
    }

    /** $15146...: {@code field} = $FF when the brain's energy is $6C or below. */
    private static void flagBrainBeaten(M68k c, int field) {
        int brain = c.mem.read32(BRAIN);
        c.mem.write8(c.a[5] + field, brainBeaten(c.mem, brain) ? 0xff : 0);
        c.a[0] = brain;
    }

    private static boolean brainBeaten(GameMemory g, int brain) {
        return (byte) g.read8(brain + ENERGY) <= 0x6c;
    }

    /** $15440: y speed -(4 - n), n (+$44) counting up; returns the speed. */
    private static int riseSpeed(GameMemory g, int obj) {
        int n = g.read8(obj + 0x44);
        g.write8(obj + 0x44, n + 1);
        int speed = (-((4 - n) & 0xff) & 0xffff) << 16;
        g.write32(obj + 0x2c, speed);
        return speed;
    }

    /** The final registers of $15514, for the adapter. */
    private record Arranged(int d0, int d1, int d2, int d3, int d4, int ref) {
    }

    /** $15514 adapter (a2 = part 0 on entry), then $155EE. */
    private static void arrange(M68k c, int list, int count, int x) {
        GameMemory g = c.mem;
        Arranged r = arrangeParts(g, c.a[5], list, count, x);
        c.d[0] = r.d0();
        c.d[1] = r.d1();
        c.d[2] = r.d2();
        c.d[3] = r.d3();
        c.d[4] = r.d4();
        c.a[2] = r.ref();
        c.a[1] = g.read32(P1);
        c.a[0] = g.read32(P0);
        hitSparks(c);
    }

    /**
     * $15514...: the {@code count} parts listed from {@code list} to x, then the column below
     * part 0: part 1 30 lower, a reference part (by the mode +$46: 0 = part 3 at most $7F
     * below part 1; > 0 = part 4 at most $54 below; < 0 = part 3 at most $38 below) pulled
     * up if too far, part 2 (and part 3, or part 4 under part 3 in mode < 0) spread evenly
     * between; the object on part 0, its +$1A = the reference's y - part 0's - its +$16.
     */
    private static Arranged arrangeParts(GameMemory g, int obj, int list, int count, int x) {
        for (int i = 0; i < count; i++) {
            moveX(g, g.read32(list + 4 * i), x);
        }
        int part0 = g.read32(P0);
        int part1 = g.read32(P1);
        moveY(g, part1, g.read32(part0 + 6) + 0x1e0000);
        int maxGap = 0x540000, parts = 3;
        int ref = part0;
        short mode = (short) g.read16(obj + 0x46);
        boolean viaPart3;
        if (mode == 0) {
            maxGap = 0x7f0000;
            viaPart3 = true;
        } else {
            ref = g.read32(P4);
            viaPart3 = mode < 0;
            if (viaPart3) {
                maxGap = 0x380000;
            }
        }
        if (viaPart3) {
            ref = g.read32(P3);
            parts = 2;
        }
        int gap = g.read32(ref + 6);
        int top = g.read32(g.read32(P1) + 6);
        gap -= top;
        int excess = gap - maxGap;
        if (gap > maxGap) { // sub.l / ble: the signed comparison (with overflow)
            gap -= excess;
            g.write32(ref + 6, g.read32(ref + 6) - excess);
        }
        int step = (short) divs((short) (gap >> 8), parts) << 8;
        int y = top + step;
        int speed = moveY(g, g.read32(P2), y);
        int last = g.read32(P3);
        int add = step;
        if ((short) g.read16(obj + 0x46) < 0) {
            y = 0;
            add = g.read32(last + 6) + 0x180000;
            last = g.read32(P4);
        }
        y += add;
        speed = moveY(g, last, y);
        int height = sw(y, g.read16(ref + 6));
        part0 = g.read32(P0);
        g.write16(obj + 2, g.read16(part0 + 2));
        g.write16(obj + 6, g.read16(part0 + 6));
        height = sw(height, height - g.read16(part0 + 6));
        height = sw(height, height - g.read16(obj + 0x16));
        g.write16(obj + 0x1a, height);
        return new Arranged(height, add, speed, parts, maxGap, ref);
    }

    /** $155EE: in state 7, the script waits at $1563C; sparks $AF and $B0 at the hit point $12D5E. */
    private static void hitSparks(M68k c) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        if (g.read16(obj + 0x3a) != 7) {
            return;
        }
        g.write32(obj + 0x36, c.a[4]);
        c.a[4] = 0x1563c;
        c.d[0] = g.read32(0x12d5e);
        if (c.d[0] == 0) {
            return;
        }
        push(c, c.a[4]);
        push(c, obj);
        c.a[7] -= 2;
        g.write16(c.a[7], g.read16(obj + 2));
        c.a[7] -= 2;
        g.write16(c.a[7], g.read16(obj + 6));
        g.write16(obj + 2, g.read16(0x12d5e));
        g.write16(obj + 6, g.read16(0x12d60));
        g.write32(0x12d5e, 0);
        c.a[0] = 0x12d5e;
        c.d[0] = sw(c.d[0], 0xaf);
        ObjectLoop.effect(g, c.a[5], 0xaf);
        c.d[0] = sw(c.d[0], 0xb0);
        ObjectLoop.effect(g, c.a[5], 0xb0);
        g.write16(c.a[5] + 6, g.read16(c.a[7]));
        c.a[7] += 2;
        g.write16(c.a[5] + 2, g.read16(c.a[7]));
        c.a[7] += 2;
        c.a[5] = pop(c);
        c.a[4] = pop(c);
    }

    /** $157C0: part 1 is low (+$86 below -$16) exactly when it faces right (+$30 positive). */
    private static boolean part1LowAndFacing(GameMemory g, int part1) {
        boolean low = (short) g.read16(part1 + 0x86) < -0x16;
        boolean left = (g.read8(part1 + 0x30) & 0x80) != 0;
        return left == low;
    }

    /** $15882: the long at {@code addr} halved (asr); returns it. */
    private static int halveSpeed(GameMemory g, int addr) {
        int v = g.read32(addr) >> 1;
        g.write32(addr, v);
        return v;
    }

    /** $1588E: x speed towards Bubba's x (kept within $1B0..$2B0), over 24 steps; returns it. */
    private static int aimAtHero(GameMemory g, int obj) {
        int hero = g.read32(HERO_X);
        int x = (short) (hero >>> 16);
        if (x <= 0x1b0) {
            x = 0x1b0;
        } else if (x >= 0x2b0) {
            x = 0x2b0;
        }
        int target = (x << 16) | (hero & 0xffff);
        int distance = target - g.read32(obj + 2) - 0x160000;
        int speed = (short) divs((short) (distance >> 12), 0x18) << 12;
        g.write32(obj + 0x28, speed);
        return speed;
    }

    /** $1592C: +$44 halved; once at -1.0 or less it is the y speed and the script $15902. */
    private static int slowFall(GameMemory g, int obj) {
        int v = halveSpeed(g, obj + 0x44);
        if (v <= -0x10000) {
            g.write32(obj + 0x2c, v);
            return 0x15902;
        }
        return KEEP;
    }

    /** $159EC adapter: the registers as the table scan leaves them. */
    private static void choosePhase(M68k c) {
        GameMemory g = c.mem;
        int obj = c.a[5];
        if (brainBeaten(g, g.read32(BRAIN))) {
            g.write8(PHASE, 3);
            c.a[0] = PHASE;
            return;
        }
        int x = g.read16(obj + 2);
        int index = xRangeIndex(g, x);
        int scanned = index < 0 ? 2 : index;
        int range = g.read32(X_RANGES + 4 * scanned);
        c.d[2] = (short) range >= (short) x ? swap(range) : range;
        c.d[1] = sw(c.d[1], x);
        if (index >= 0) {
            g.write8(PHASE, 2);
            c.d[0] = 2 - index;
            c.a[0] = PHASE;
        } else {
            c.d[0] = 0xffff; // moveq #2 then dbra
            c.a[0] = X_RANGES + 12;
        }
    }

    /** $15A28: three x ranges (long = min word, max word). */
    private static final int X_RANGES = 0x15a28;

    /** $159EC: the index of the first range of $15A28 holding x, or -1. */
    private static int xRangeIndex(GameMemory g, int x) {
        for (int i = 0; i < 3; i++) {
            int range = g.read32(X_RANGES + 4 * i);
            if ((short) range >= (short) x && (short) (range >>> 16) <= (short) x) {
                return i;
            }
        }
        return -1;
    }

    /** $15B0C: the x speed loses a quarter; returns the quarter. */
    private static int slowDownX(GameMemory g, int obj) {
        int quarter = g.read32(obj + 0x28) >> 2;
        g.write32(obj + 0x28, g.read32(obj + 0x28) - quarter);
        return quarter;
    }

    /** $15C74: parts 0-2 move by part 4's y speed (returned). */
    private static int followPart4Y(GameMemory g) {
        int speed = g.read32(g.read32(P4) + 0x2c);
        for (int i = 0; i < 3; i++) {
            int part = g.read32(P0 + 4 * i);
            g.write32(part + 0x2c, speed);
            g.write32(part + 6, g.read32(part + 6) + speed);
        }
        return speed;
    }

    /**
     * $16E2C: an object carrying Bubba swings around ($6C, $A2): on each axis the speed grows by
     * $8000 towards the centre, halved when the side changes; it stops (+$32 / +$33) once slow.
     * Bubba moves with it. The script $16EF2 when both axes have stopped.
     */
    private static int carrier(GameMemory g, int obj) {
        swing(g, obj, 0x32, 2, 0x6c, 0x44, 0x28);
        swing(g, obj, 0x33, 6, 0xa2, 0x46, 0x2c);
        int vx = g.read32(obj + 0x28);
        int vy = g.read32(obj + 0x2c);
        g.write32(obj + 2, g.read32(obj + 2) + vx);
        g.write32(obj + 6, g.read32(obj + 6) + vy);
        g.write32(HERO_X, g.read32(HERO_X) + vx);
        g.write16(0x1090e, g.read16(obj + 6) - g.read16(HERO_Y));
        g.write8(0x108c2, 0xff);
        return g.read16(obj + 0x32) == 0xffff ? 0x16ef2 : KEEP;
    }

    private static void swing(GameMemory g, int obj, int stop, int pos, int centre, int side, int speed) {
        if (g.read8(obj + stop) != 0) {
            g.write32(obj + speed, 0);
            return;
        }
        int offset = (g.read16(obj + pos) - centre) & 0xffff;
        int pull = (short) offset >= 0 ? -0x8000 : 0x8000;
        if ((short) (g.read16(obj + side) ^ offset) < 0) { // the side changed
            g.write32(obj + speed, g.read32(obj + speed) >> 1); // asr.w / roxr.w
            int v = (short) g.read16(obj + speed);
            if (v < 0) {
                v = (short) -v;
            }
            g.write8(obj + stop, v <= 1 ? 0xff : 0); // subq.w #1 / sle (with overflow)
        }
        g.write16(obj + side, offset);
        g.write32(obj + speed, g.read32(obj + speed) + pull);
    }

    /** $16F2C (Bubba to the right): no swing, +$44 = $FFFF. */
    private static void waitForHero(GameMemory g, int obj) {
        g.write16(obj + 0x32, 0);
        g.write32(obj + 0x44, 0xffff);
    }

    /** $16F54: (distance word, speed word) pairs; the address of the speed for the distance. */
    private static int speedEntry(GameMemory g, int distance) {
        int a = 0x16f54;
        for (int guard = 0; guard < 0x8000; guard++) {
            boolean ge = distance >= (short) g.read16(a);
            a += 4;
            if (!ge) {
                break;
            }
        }
        return a - 2;
    }

    /** $16F2C: swing speeds +$90 = 2 * speed, +$8C = -(it); returns +$8C. */
    private static int setSwingSpeed(GameMemory g, int obj, int speed) {
        int v = ((speed * 2) & 0xffff) << 16;
        g.write32(obj + 0x90, v);
        g.write32(obj + 0x8c, -v);
        return -v;
    }

    /** $1709E: y $10, the next position / frame of the table $170C6, the script $170E6 at the end. */
    private static int nextTablePosition(GameMemory g, int obj) {
        g.write16(obj + 6, 0x10);
        int step = g.read16(SEQUENCER);
        if (step == 0x20) {
            return 0x170e6;
        }
        g.write16(SEQUENCER, step + 4);
        g.write16(obj + 2, g.read16(0x170c6 + (short) step));
        g.write16(obj + 0xa, g.read16(0x170c8 + (short) step));
        return KEEP;
    }

    /** $173F8: the script $173B6 when $10AD5 is set (when negative: and $10ADE is this one's +$44). */
    private static int waitForTurn(GameMemory g, int obj) {
        byte flag = (byte) g.read8(0x10ad5);
        if (flag == 0) {
            return KEEP;
        }
        if (flag < 0 && g.read16(0x10ade) != g.read16(obj + 0x44)) {
            return KEEP;
        }
        return 0x173b6;
    }

    /**
     * $17490: the next of a row: +$44 = ++$10ADE, x = n * $16 + $B4, y 0; the script $173F6
     * once $10ADE reaches $108C0.
     */
    private static int nextInRow(GameMemory g, int obj) {
        int n = g.read16(0x10ade);
        if ((short) n >= (short) g.read16(0x108c0)) {
            return 0x173f6;
        }
        g.write16(0x10ade, n + 1);
        g.write16(obj + 0x44, g.read16(0x10ade));
        g.write16(obj + 2, n * 0x16 + 0xb4);
        g.write16(obj + 6, 0);
        return KEEP;
    }

    /** $16C42: no script for the object, every part to the script $16C64, no +$10. */
    private static void stopAllParts(GameMemory g, int obj) {
        g.write32(obj + 0xc, 0);
        for (int i = 0; i < 5; i++) {
            int part = g.read32(P0 + 4 * i);
            g.write32(part + 0xc, 0x16c64);
            g.write32(part + 0x10, 0);
        }
    }
}
