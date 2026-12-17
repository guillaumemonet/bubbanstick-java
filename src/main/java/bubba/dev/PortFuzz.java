package bubba.dev;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.emu.GameEmulator;
import bubba.engine.Assets;
import bubba.game.Ports;
import bubba.level.LevelData;

import java.nio.file.Paths;
import java.util.Random;

/**
 * Checks a Java port against the original routine on random object states (for the routines the
 * scripted runs do not reach). Usage: PortFuzz <assets> <stage> <routine hex> [trials].
 * The level is started (60 frames), then for every trial random objects are set up, the
 * original runs on the interpreter and the port in Java from the same memory; the whole memory
 * must be identical.
 */
public final class PortFuzz {

    /** The callbacks of block animations, stage:address. */
    private static final java.util.Set<String> BLOCK_CALLBACKS =
            java.util.Set.of("1:11ce0", "2:12c12", "2:12c18", "3:12d26", "4:12586", "5:129ee");

    private PortFuzz() {
    }

    public static void main(String[] args) throws Exception {
        Assets assets = new Assets(Paths.get(args[0]));
        LevelData level = LevelData.stage(assets, Integer.parseInt(args[1]));
        int routine = Integer.parseInt(args[2], 16);
        int trials = args.length > 3 ? Integer.parseInt(args[3]) : 2000;
        GameEmulator emu = new GameEmulator(assets, level, 3, 6, null);
        for (int i = 0; i < 60; i++) {
            emu.frame(0);
        }
        GameMemory m = emu.ram;
        M68k c = emu.cpu();
        // the original calls the ports of its subroutines: -Dfuzz.original=hex,hex runs these on the
        // 68000 too; "all" = everything but the sound, the BOB display and the ports of -Dfuzz.keep
        String original = System.getProperty("fuzz.original", "");
        java.util.Set<Integer> pure = new java.util.HashSet<>();
        for (String s : original.equals("all") ? new String[0] : original.split(",")) {
            if (!s.isEmpty()) {
                pure.add(Integer.parseInt(s, 16));
            }
        }
        java.util.Set<Integer> kept = new java.util.HashSet<>(java.util.List.of(0x7bc8, 0x7bca, 0x8470));
        for (String s : System.getProperty("fuzz.keep", "").split(",")) {
            if (!s.isEmpty()) {
                kept.add(Integer.parseInt(s, 16));
            }
        }
        java.util.function.IntPredicate ignored = original.equals("all") ? pc -> !kept.contains(pc) : pure::contains;
        int idle = 0; // trials where the original changed nothing: they prove little
        byte[] base = m.snapshot();
        int[] regs = c.saveRegisters();
        Random rnd = new Random(routine);
        int bad = 0, skipped = 0, jumps = 0;
        boolean script = c.hookAt(routine) instanceof Ports.Port port
                && java.util.Arrays.equals(port.outputs(), new int[]{12}); // a script routine: a4 in and out
        int sp = regs[15];
        for (int t = 0; t < trials; t++) {
            m.restore(base);
            c.restoreRegisters(regs);
            if (routine == 0x9fd8) { // always for Bubba and his work area
                c.a[0] = 0xbda6;
                c.a[1] = 0x10910;
            } else if (routine == 0xd850) { // every caller passes Bubba
                setup(m, rnd);
                c.a[5] = 0x10910;
            } else if (routine >= 0xa318 && routine < 0xbea8) {
                setupHero(c, m, rnd, routine);
            } else if (BLOCK_CALLBACKS.contains(args[1] + ":" + args[2].toLowerCase())) {
                setupBlocks(c, m, rnd, Integer.parseInt(args[1]));
            } else if (routine >= 0x11000) { // an object native: flags, held object
                int n = m.read16(0x17514);
                int o = n > 0 ? m.read32(0x17516 + 4 * rnd.nextInt(n)) : 0x17ed8;
                c.a[5] = o;
                c.a[4] = 0x12000 + 2 * rnd.nextInt(0x800);
                m.write8(0x1750b, rnd.nextInt(256));
                m.write32(0x17506, rnd.nextBoolean() ? o : 0);
                m.write32(0x1098a, (m.read16(o + 2) + rnd.nextInt(64) - 32) << 16);
                m.write32(0x1098e, (m.read16(o + 6) + rnd.nextInt(64) - 32) << 16);
                if (Boolean.getBoolean("fuzz.script")) {
                    setupScript(c, m, rnd, o, Integer.parseInt(args[1]));
                }
                if (args[1].equals("5") && routine >= 0x12300 && routine < 0x17000) {
                    setupBoss(c, m, rnd);
                }
            } else if (routine == 0xf7fe) {
                setupStixHits(m, rnd);
            } else if (routine == 0xbea8) {
                setupStix(m, rnd);
            } else {
                setup(m, rnd);
            }
            byte[] before = m.snapshot();
            int[] setRegs = c.saveRegisters();
            if (Integer.getInteger("fuzz.dump", -1) == t) {
                System.out.printf("a5 %X a0 %X d %X %X %X %X%n", c.a[5], c.a[0], c.d[0], c.d[1], c.d[2], c.d[3]);
                for (int i = 0; i < 6; i++) {
                    System.out.printf("part %d at %X%n", i, m.read32(0x10aea + 4 * i));
                }
                c.trace = pc -> System.out.printf("  %05X d0 %08X d1 %08X d2 %08X d3 %08X d4 %08X a0 %05X a2 %05X%n",
                        pc, c.d[0], c.d[1], c.d[2], c.d[3], c.d[4], c.a[0], c.a[2]);
            } else {
                c.trace = null;
            }
            try {
                c.ignoredHooks = ignored;
                c.callNested(routine, 200_000, true);
            } catch (IllegalStateException e) {
                if (skipped < 2 && Boolean.getBoolean("fuzz.why")) {
                    System.out.println("skipped: " + e.getMessage());
                }
                skipped++; // the random state loops the original too (carrier cycle)
                continue;
            } finally {
                c.ignoredHooks = null;
            }
            byte[] orig = m.snapshot();
            if (java.util.Arrays.equals(before, 0, GameMemory.STACK_TOP - 0x1000, orig, 0, GameMemory.STACK_TOP - 0x1000)) {
                idle++;
            }
            int[] origRegs = c.saveRegisters();
            m.restore(before);
            c.restoreRegisters(setRegs);
            Ports.runJava(c, routine);
            byte[] mine = m.snapshot();
            int[] mineRegs = c.saveRegisters();
            if (script && origRegs[12] != mineRegs[12]) { // where the script goes on
                if (bad < 10) {
                    System.out.printf("trial %d: script original %X java %X%n", t, origRegs[12], mineRegs[12]);
                }
                bad++;
                continue;
            }
            if (origRegs[12] != setRegs[12]) {
                jumps++;
            }
            if (Boolean.getBoolean("fuzz.regs")) {
                for (int r = 0; r < 15; r++) {
                    if (r != 7 && origRegs[r] != mineRegs[r]) {
                        if (bad < 10) {
                            System.out.printf("trial %d: register %d original %X java %X%n", t, r, origRegs[r], mineRegs[r]);
                        }
                        bad++;
                        break;
                    }
                }
            }
            for (int a = 0; a < orig.length; a++) {
                // fade target $42AA / table $42B0: 0x79EE stores whatever d0 / a2 hold, also for
                // the fades that ignore them (as in GoldenTrace: leftover registers)
                if (a == 0x42aa || a == 0x42ab || (a >= 0x42b0 && a <= 0x42b3)) {
                    continue;
                }
                if (orig[a] != mine[a] && (a >= sp || a < sp - 0x400)) {
                    if (bad < 10) {
                        System.out.printf("trial %d: $%05X original %02X java %02X%n", t, a, orig[a] & 0xff, mine[a] & 0xff);
                    }
                    bad++;
                    break;
                }
            }
        }
        System.out.printf("$%X: %d trials, %d skipped, %d different, %d idle, %d script jumps%n",
                routine, trials, skipped, bad, idle, jumps);
    }

    /** The callbacks of block animations: their queue entry, then the work bytes each one reads. */
    private static void setupBlocks(M68k c, GameMemory m, Random r, int stage) {
        c.a[0] = 0xc750 + 2 + 0x16 * 20;
        m.write32(0x10894, r.nextInt());
        m.write32(0x10898, r.nextInt());
        m.write16(0x10912, r.nextInt(0x1000));
        int n = m.read16(0x17514);
        int channel = m.read32(0x108ea) + 0x7ba; // the sound driver's channels
        for (int i = 1; i <= 4; i++) {
            m.write16(channel + 0xe * i, new int[]{0, 0, 0xfffe, 0xfffd}[r.nextInt(4)]);
            m.write16(channel + 0xe * i + 0xa, r.nextInt(5) == 0 ? r.nextInt(3) : r.nextInt(0x100));
        }
        switch (stage) {
            case 1 -> m.write8(0x11e3a, r.nextBoolean() ? 0xff : 0);
            case 2 -> { // map switch requested or not
                m.write8(0x10ad9, r.nextInt(2));
                m.write8(0x12c57, r.nextInt(256));
            }
            case 3 -> {
                int o = 0x17ed8 + 0xba * r.nextInt(5);
                m.write16(o + 6, r.nextInt(0x400));
                m.write32(0x10aea, r.nextInt(3) == 0 ? 0 : o);
                m.write16(0x10a64, 4 * r.nextInt(16));
                m.write16(0x12e90, r.nextInt(8));
                m.write16(0x12e92, r.nextBoolean() ? 0xffff : 0);
                m.write8(0x12e94, r.nextInt(5));
                m.write16(0x12ea6, r.nextInt(4) == 0 ? 0 : r.nextInt(0x400));
            }
            case 4 -> {
                m.write8(0x10a5c, new int[]{0, 1, 0xff}[r.nextInt(3)]);
                m.write8(0x125f7, r.nextInt(4));
            }
            case 5 -> {
                m.write8(0x12d52, new int[]{0, 0xff, 1, 0x80, 0x80}[r.nextInt(5)]);
                for (int a : new int[]{0x12d53, 0x12d54, 0x12d55}) {
                    m.write8(a, new int[]{0, 0, 1, 2, 0x80}[r.nextInt(5)]);
                }
                m.write8(0x12d57, r.nextInt(4) == 0 ? 1 : 0);
                m.write16(0x12b1a, r.nextInt(3));
                int[] scripts = {0x12bb0, 0x12bfe, 0x12c32, 0x12c4e, 0x12cc4};
                m.write32(0x12ba0, r.nextInt(3) == 0 ? 0 : scripts[r.nextInt(5)]);
                m.write32(0x12b16, r.nextInt(3) == 0 ? 0 : scripts[r.nextInt(5)]);
                m.write8(0x12ba4, r.nextInt(5));
            }
            default -> throw new IllegalArgumentException("stage " + stage);
        }
    }

    /**
     * -Dfuzz.script=true: the routines only rare scripts name. The object near Bubba with random
     * run-time fields, Bubba, Stix and the work bytes of the level in plausible states.
     */
    private static void setupScript(M68k c, GameMemory m, Random r, int o, int stage) {
        int h = 0x10910, s = 0x10988;
        int[] spread = {4, 24, 80, 400};
        int near = spread[r.nextInt(4)];
        m.write32(o + 2, (m.read16(h + 2) + r.nextInt(2 * near + 1) - near) << 16 | r.nextInt(0x10000));
        m.write32(o + 6, (m.read16(h + 6) + r.nextInt(2 * near + 1) - near) << 16 | r.nextInt(0x10000));
        m.write32(s + 2, (m.read16(o + 2) + r.nextInt(41) - 20) << 16);
        m.write32(s + 6, (m.read16(o + 6) + r.nextInt(81) - 40) << 16);
        for (int a : new int[]{o + 0x28, o + 0x2c, h + 0x28, h + 0x2c, h + 0x40, o + 0x36, o + 0x44, o + 0x50}) {
            m.write32(a, r.nextInt(4) == 0 ? 0 : r.nextInt(0x200000) - 0x100000);
        }
        for (int f : new int[]{0x30, 0x32, 0x33, 0x62, 0x64, 0x66, 0x69, 0x9e, 0x9f}) {
            m.write8(o + f, new int[]{0, 0, 1, 0xff, r.nextInt(256)}[r.nextInt(5)]);
        }
        m.write8(o + 0x6d, r.nextInt(4));
        for (int f : new int[]{0x46, 0x48, 0x4a, 0x86, 0x88}) {
            m.write16(o + f, r.nextInt(60) - 30);
        }
        m.write16(o + 0x0a, 2 * r.nextInt(0x180));
        m.write16(o + 0xa0, r.nextBoolean() ? 0x8000 : 0);
        m.write32(0x10894, r.nextInt());
        m.write32(0x10898, r.nextInt());
        m.write8(h + 0x71, r.nextInt(3) == 0 ? 0xff : 0);
        m.write16(s + 0x9c, new int[]{0xfffe, 0, 2, 4, 6, 6, 6, 8, 0xa}[r.nextInt(9)]);
        m.write16(0xbda4, r.nextInt(4) == 0 ? 0x34 : 0);
        m.write16(0x108c0, r.nextInt(10));
        m.write8(0x1112f, r.nextBoolean() ? 0xff : 0);
        m.write32(0x11130, r.nextInt());
        m.write16(0x11134, m.read16(h + 2) + (r.nextInt(3) == 0 ? 0 : r.nextInt(101) - 50));
        m.write16(0x11136, m.read16(h + 6) + (r.nextInt(3) == 0 ? 0 : r.nextInt(101) - 50));
        m.write16(0x10ad4, r.nextInt(0x10000));
        m.write16(0x10ad6, r.nextInt(0x10000));
        m.write8(0x10ad5, new int[]{0, 1, 0xff}[r.nextInt(3)]);
        m.write16(0x10ada, 4 * r.nextInt(stage == 5 ? 19 : 9)); // stage 5: the boss sequencer
        m.write16(0x10adc, r.nextBoolean() ? 0 : r.nextInt(0x1000));
        m.write16(0x10ade, r.nextInt(10));
        m.write16(0x10ae0, r.nextBoolean() ? 0 : m.read16(o + 2) + r.nextInt(9) - 4);
        switch (Integer.getInteger("fuzz.var", 0)) { // what +$44 is for the routine
            case 1 -> m.write16(o + 0x44, 1 + r.nextInt(4)); // a small number
            case 2 -> m.write32(o + 0x44, m.read32(0x17516 + 4 * r.nextInt(Math.max(1, m.read16(0x17514))))); // an object
            case 3 -> m.write16(o + 0x48, 0xa2 + r.nextInt(5)); // type created at (+$44, +$46)
            case 4 -> m.write16(o + 0x44, m.read16(0x10ade));
            default -> {
            }
        }
        if (stage == 2) {
            for (int a = 0x12c4a; a <= 0x12c66; a++) {
                m.write8(a, r.nextInt(3) == 0 ? r.nextInt(5) : 0);
            }
            m.write8(0x12c4e, 2 * r.nextInt(5));
            int list = 0x17514;
            m.write32(0x10aac, list);
            m.write16(list, 1 + r.nextInt(6));
            for (int i = 0; i < m.read16(list); i++) {
                m.write32(list + 2 + 4 * i, 0x17ed8 + 0xba * i);
                m.write16(m.read32(list + 2 + 4 * i) + 0x5c, r.nextInt(3) == 0 ? 0x7e : 0x10);
            }
        } else if (stage == 4) {
            m.write32(0x10a5e, r.nextInt(0x4000000));
            m.write16(0x175d8, r.nextInt(16));
            m.write8(0x12f8c, r.nextInt(12));
            m.write8(0x12f8d, r.nextInt(4));
            m.write16(o + 0x48, r.nextInt(4));
        }
        if (stage == 3) {
            m.write32(0x10aac, 0x17514);
            m.write32(0x10aa8, 0x17596);
            m.write16(0x17514, 1 + r.nextInt(6));
            for (int i = 0; i < m.read16(0x17514); i++) {
                int other = 0x17ed8 + 0xba * i;
                m.write32(0x17516 + 4 * i, other);
                m.write16(other + 0x5c, r.nextInt(3) == 0 ? 0xb7 : 0x10);
                m.write32(other + 2, m.read32(o + 2) + ((r.nextInt(31) - 15) << 16));
                m.write32(other + 6, m.read32(o + 6) + ((r.nextInt(7) - 15) << 16));
            }
            m.write32(0x10aea, 0x17ed8 + 0xba * r.nextInt(6));
            for (int a = 0x12e94; a <= 0x12ea4; a++) {
                m.write8(a, r.nextInt(4));
            }
            m.write16(0x10ace, m.read16(o + 2) + (r.nextBoolean() ? 0 : r.nextInt(120) - 60));
            m.write16(0x10ad0, m.read16(o + 6) + (r.nextBoolean() ? 0 : r.nextInt(120) - 60));
            if (r.nextInt(3) == 0) { // on a floor, the lift near it
                m.write16(o + 6, m.read16(0x14abe + 2 * r.nextInt(6)));
                m.write16(m.read32(0x10aea) + 6, m.read16(o + 6));
            }
        } else if (stage == 2) {
            m.write8(0x10ad8, r.nextInt(5));
            m.write16(0x10ace, m.read16(o + 2) + (r.nextBoolean() ? 0 : r.nextInt(120) - 60));
            m.write16(0x10ad0, m.read16(o + 6) + (r.nextBoolean() ? 0 : r.nextInt(120) - 60));
        }
        if (stage == 5) {
            m.write8(0x10ad4, r.nextBoolean() ? 0xff : 0);
            m.write8(0x12d50, r.nextBoolean() ? 0xff : 0);
            m.write8(0x12d51, r.nextBoolean() ? 0xff : 0);
            m.write8(0x12d56, r.nextInt(3) == 0 ? 1 : 0);
        } else { // a particle, for its callbacks
            c.a[0] = 0x195d6 + 0x44 * (1 + r.nextInt(8));
            m.write16(c.a[0] + 0x40, r.nextInt(3));
            m.write8(c.a[0] + 0x42, r.nextBoolean() ? 0xff : 0);
            m.write16(c.a[0] + 0x3c, m.read16(0x10a5e) + r.nextInt(30) - 12);
        }
        if (stage == 1) {
            m.write16(o + 0x46, r.nextInt(4));
            m.write16(o + 0x48, r.nextInt(4));
            m.write16(o + 0x4a, r.nextInt(4));
        }
    }

    /** Stage 5 boss: the parts $10AEA-$10AFE, their fields random. */
    private static void setupBoss(M68k c, GameMemory m, Random r) {
        for (int i = 0; i < 6; i++) {
            int o = 0x17ed8 + 0xba * (6 + i); // six different objects
            m.write32(0x10aea + 4 * i, o);
            for (int f : new int[]{2, 4, 6, 8, 0x28, 0x2a, 0x2c, 0x2e, 0x44, 0x46}) {
                m.write16(o + f, r.nextInt(0x10000));
            }
            m.write8(o + 0x30, r.nextInt(256));
            m.write16(o + 0x86, r.nextInt(64) - 40);
            m.write8(o + 0x9d, 0x60 + r.nextInt(0x20));
            m.write16(o + 0x3a, r.nextInt(3) == 0 ? 7 : r.nextInt(10));
        }
        int o = c.a[5];
        for (int f : new int[]{2, 4, 6, 8, 0x28, 0x2a, 0x2c, 0x2e, 0x44, 0x46, 0x16}) {
            m.write16(o + f, r.nextInt(0x10000));
        }
        m.write16(o + 0x46, r.nextInt(3) - 1);
        m.write16(o + 0x3a, r.nextBoolean() ? 7 : 0);
        m.write32(0x12d5e, r.nextBoolean() ? 0 : r.nextInt());
        m.write32(0x10894, r.nextInt());
        m.write32(0x10898, r.nextInt());
        m.write16(0x10912, r.nextInt(0x400));
        c.a[0] = m.read32(0x10aea + 4 * r.nextInt(6));
        for (int i = 0; i < 4; i++) {
            c.d[i] = r.nextInt();
        }
    }

    /** Bubba's state handlers: random joystick (and condition codes), sub-state, hero fields. */
    private static void setupHero(M68k c, GameMemory m, Random r, int routine) {
        int h = 0x10910;
        int joy = r.nextInt(256);
        m.write8(0x8269, joy);
        c.d[0] = (c.d[0] & 0xffffff00) | joy;
        c.setCcr(joy & 0x1f);
        c.d[1] = r.nextInt(0x1a) * 2;
        c.a[0] = 0xbda6;
        c.a[1] = h;
        for (int i = 0; i < 0x1a; i++) {
            if (r.nextInt(3) == 0) {
                m.write8(0xbda6 + i, r.nextInt(256));
            }
        }
        m.write16(0xbda6, r.nextInt(0x50) - 0x28);
        m.write8(0xbda8, r.nextBoolean() ? 0xff : 0);
        m.write8(0xbda9, r.nextInt(5));
        m.write8(h + 0x4c, r.nextInt(256));
        m.write8(h + 0x55, r.nextBoolean() ? 0xff : 0);
        m.write8(h + 0x56, r.nextBoolean() ? 0xff : 0);
        m.write8(h + 0x57, r.nextBoolean() ? 0xff : 0);
        m.write8(h + 0x72, r.nextBoolean() ? 0xff : 0);
        m.write32(h + 0x28, r.nextInt(0x100000) - 0x80000);
        m.write32(h + 0x2c, r.nextInt(0x100000) - 0x80000);
        m.write16(h + 0x3a, r.nextInt(3) == 0 ? 5 : 0);
        m.write8(0xcad9, r.nextInt(256));
        m.write8(0x10ad5, new int[]{0, 1, 0xff}[r.nextInt(3)]);
        m.write8(0x10ad2, r.nextInt(3));
        m.write8(0x10acb, r.nextInt(5));
        m.write8(0x10acc, r.nextInt(2));
        m.write8(0x10acd, r.nextInt(2));
        m.write8(h + 0x1bb, r.nextInt(5));
        m.write16(0x42a8, r.nextInt(3) - 1);
        m.write8(0x11138, r.nextInt(2));
        m.write8(0x1112e, r.nextInt(4) == 0 ? 1 : 0);
        m.write8(0x1112f, r.nextInt(2));
        m.write32(0xbdc6, new int[]{0xb966, 0xbd28, 0xbd2c}[r.nextInt(3)]);
        m.write16(h, r.nextInt(0x14));
        m.write16(0x10ab4, 0);
    }

    /** Stix (0xBEA8): random state, timers, speeds, carrier, near Bubba or an enemy, or far. */
    private static void setupStix(GameMemory m, Random r) {
        int s = 0x10988, h = 0x10910;
        int n = m.read16(0x17514);
        int[] objs = new int[n];
        for (int i = 0; i < n; i++) {
            objs[i] = m.read32(0x17516 + 4 * i);
            if (r.nextInt(3) == 0) {
                m.write8(objs[i] + 0x9d, r.nextInt(4));
                m.write16(objs[i] + 0x3a, r.nextInt(4) == 0 ? 5 : 0);
            }
        }
        int[] states = {0, 2, 4, 6, 8, 0xa, 0xc};
        m.write16(s + 0x9c, states[r.nextInt(states.length)]);
        int x, y;
        int where = r.nextInt(4);
        if (where == 0 && n > 0) {
            int o = objs[r.nextInt(n)];
            x = (short) m.read16(o + 2) + r.nextInt(25) - 12;
            y = (short) m.read16(o + 6) + r.nextInt(25) - 12;
        } else if (where == 1) {
            x = (short) m.read16(h + 2) + r.nextInt(1200) - 600;
            y = (short) m.read16(h + 6) + r.nextInt(800) - 400;
        } else {
            x = (short) m.read16(h + 2) + r.nextInt(97) - 48;
            y = (short) m.read16(h + 6) + r.nextInt(97) - 48;
        }
        m.write32(s + 2, x << 16 | r.nextInt(0x10000));
        m.write32(s + 6, y << 16 | r.nextInt(0x10000));
        m.write16(s + 0x34, r.nextInt(17) - 6);
        m.write16(s + 0x4e, r.nextInt(12) - 1);
        m.write32(s + 0x28, r.nextInt(0x180000) - 0xc0000);
        m.write32(s + 0x2c, r.nextInt(0x180000) - 0xc0000);
        int carrier = n > 0 ? objs[r.nextInt(n)] : 0;
        if (carrier != 0) {
            m.write8(carrier + 0x9c, r.nextInt(2));
        }
        int[] p44 = {0, s + 0x28, s + 0x2c, carrier};
        boolean thrown = m.read16(s + 0x9c) < 4; // then always one of the two speeds
        m.write32(s + 0x44, p44[thrown ? 1 + r.nextInt(2) : r.nextInt(4)]);
        m.write32(0xbf14, r.nextBoolean() ? 0 : carrier);
        m.write32(s + 0xc, (r.nextBoolean() ? 0xbfb4 : 0xbfc4) + 2 * r.nextInt(8));
        m.write16(s + 0xa, r.nextInt(16));
        m.write8(s + 0x30, r.nextBoolean() ? 0xff : 0);
        m.write8(0x1750b, r.nextInt(8));
        m.write8(0xbdd7, r.nextBoolean() ? 0xff : 0);
        m.write16(0xbdd2, r.nextInt(0x10000));
        m.write16(0xbdd4, r.nextInt(0x10000));
        m.write16(0x7ef8, r.nextInt(3) == 0 ? 2 : 0);
        m.write16(0xbda4, new int[]{0, 2, 0x14, 0x26, 0x34}[r.nextInt(5)]);
        m.write8(h + 0x55, r.nextBoolean() ? 0x80 : 0);
    }

    /** Stix's swing (0xF7FE): the level's objects around Bubba, with hit points; 0 to 32 particles. */
    private static void setupStixHits(GameMemory m, Random r) {
        int h = 0x10910;
        int x = 1000 + r.nextInt(64), y = 500 + r.nextInt(64);
        m.write32(h + 2, x << 16);
        m.write32(h + 6, y << 16);
        m.write32(h + 0x28, r.nextInt(0x100000) - 0x80000);
        m.write16(0xbdba, r.nextInt(64) - 48);
        m.write16(0xbdbc, r.nextInt(64) - 64);
        int n = m.read16(0x17514);
        for (int i = 0; i < n; i++) {
            int o = m.read32(0x17516 + 4 * i);
            m.write32(o + 2, (x + r.nextInt(160) - 80) << 16);
            m.write32(o + 6, (y + r.nextInt(160) - 80) << 16);
            m.write8(o + 0x9d, r.nextInt(4));
            m.write16(o + 0x3a, r.nextInt(4) == 0 ? 5 : 0);
        }
        int used = r.nextInt(4) == 0 ? 32 : r.nextInt(33);
        m.write16(0x175d8, used);
        for (int i = 0; i < 40; i++) {
            int p = 0x195d6 + 0x44 * (i + 1);
            m.write16(p, i < used ? 3 : 0);
            if (i < used) {
                m.write32(0x175da + 4 * i, p);
            }
        }
    }

    private static void setup(GameMemory m, Random r) {
        int k = 2 + r.nextInt(6);
        int[] objs = new int[k];
        for (int i = 0; i < k; i++) {
            int o = 0x17ed8 + 0xba * (i + 3);
            objs[i] = o;
            m.write16(o, 1);
            m.write32(o + 2, (1000 + r.nextInt(80)) << 16 | r.nextInt(0x10000));
            m.write32(o + 6, (500 + r.nextInt(80)) << 16 | r.nextInt(0x10000));
            m.write16(o + 0x14, -r.nextInt(17));
            m.write16(o + 0x16, -r.nextInt(33));
            m.write16(o + 0x18, 8 + r.nextInt(25));
            m.write16(o + 0x1a, 8 + r.nextInt(33));
            m.write32(o + 0x28, r.nextInt(0x60000) - 0x30000);
            m.write32(o + 0x2c, r.nextInt(0x60000) - 0x30000);
            m.write32(o + 0x40, r.nextInt(0x20000) - 0x10000);
            boolean carried = i > 0 && r.nextInt(3) == 0;
            m.write8(o + 0x6b, carried ? 0xff : 0);
            m.write32(o + 0x48, carried ? objs[r.nextInt(i)] : 0);
            m.write8(o + 0x9e, new int[]{0, 1, 0xff}[r.nextInt(3)]);
            m.write8(o + 0x64, r.nextBoolean() ? 0xff : 0);
            m.write8(o + 0x83, r.nextInt(4) == 0 ? 0 : 0x80);
        }
        m.write16(0x17514, k);
        for (int i = 0; i < k; i++) {
            m.write32(0x17516 + 4 * i, objs[i]);
        }
        int n = r.nextInt(k + 1);
        m.write16(0x1767a, n);
        for (int i = 0; i < n; i++) {
            m.write32(0x1767c + 4 * i, objs[r.nextInt(k)]);
        }
        int s = 0x10988;
        m.write8(s + 0x83, r.nextBoolean() ? 0x80 : 0);
        m.write32(s + 2, (1000 + r.nextInt(80)) << 16);
        m.write32(s + 6, (500 + r.nextInt(80)) << 16);
        m.write16(s + 0x0a, r.nextInt(16));
        m.write16(s + 0x16, -r.nextInt(17));
        m.write16(s + 0x1a, 8 + r.nextInt(17));
        m.write32(s + 0x28, r.nextInt(0x40000) - 0x20000);
        m.write32(s + 0x2c, r.nextInt(0x40000) - 0x20000);
        m.write8(s + 0x6b, 0);
        m.write8(s + 0x9e, new int[]{0, 1, 0xff}[r.nextInt(3)]);
    }
}
