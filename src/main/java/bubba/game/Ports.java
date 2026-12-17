package bubba.game;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.world.Actor;
import bubba.world.Bubba;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The Java routines of the game seen from the original code: for each one, its address and the
 * registers it takes and leaves. The game itself does not use them: this is the only class of the
 * package that knows the processor, for the verification and the dev tools.
 * <p>
 * With -Dbubba.verifyPorts=true the original main loop runs beside the Java one, and every routine
 * it calls also runs in Java from the same state: the first difference in memory (and in the
 * registers the original callers read) is reported.
 */
public final class Ports {

    /** A routine in Java: same effect on memory (and on {@link #outputs} registers) as the original. */
    public interface Port extends M68k.Hook {
        /** Registers the callers read after the call (indices 0-7 = d0-d7, 8-15 = a0-a7, 16 = ccr). */
        default int[] outputs() {
            return new int[0];
        }
    }

    /** A routine that leaves its result in registers. */
    private record Result(M68k.Hook routine, int[] outputs) implements Port {
        @Override
        public void run(M68k c) {
            routine.run(c);
        }
    }

    public static final boolean VERIFY = bubba.emu.GameEmulator.VERIFY_PORTS;

    private static final Map<Integer, Port> PORTS = new LinkedHashMap<>();

    /** A routine on the memory alone. */
    private static void plain(int addr, Consumer<GameMemory> routine) {
        PORTS.put(addr, c -> routine.accept(c.mem));
    }

    private static Port result(M68k.Hook routine, int... outputs) {
        return new Result(routine, outputs);
    }

    /** A hero state: joystick d0, sub-state d1 in; d1 out (with a0 / a1 as the epilogue wants). */
    private static void handler(int addr) {
        PORTS.put(addr, c -> {
            c.d[1] = HeroHandlers.handle(c.mem, addr, c.d[0], c.d[1]) & 0xffff;
            c.a[0] = bubba.world.HeroWork.ADDRESS;
            c.a[1] = Bubba.ADDRESS;
        });
    }

    private interface Ending {
        int run(GameMemory m, int joy, int sub);
    }

    /** An entry of 0x9EFA that ends through the epilogue itself (it pushed 0x9FD8). */
    private static void ending(int addr, Ending body) {
        PORTS.put(addr, c -> HeroStates.epilogue(c.mem, body.run(c.mem, c.d[0], c.d[1])));
    }

    private static int low(int reg, int word) {
        return (reg & 0xffff0000) | (word & 0xffff);
    }

    static {
        // main loop
        plain(0xc6b4, BlockAnims::run);
        plain(0xdee0, ObjectLoop::update);
        plain(0xbea8, StixPort::run);
        plain(0xf04e, BigObjects::update);
        plain(0xf9a2, SolidObjects::run);
        plain(0x9efa, HeroStates::frame);
        PORTS.put(0xd042, result(c -> { // the main loop goes on with a5 = Bubba
            HeroPhysics.move(c.mem);
            c.a[5] = Bubba.ADDRESS;
        }, 13));
        plain(0xf5f6, HeroContacts::contacts);
        plain(0x4a3a, CameraPorts::camera);
        plain(0x4bfc, CameraPorts::scroll);
        plain(0x51d4, BlockAnims::phase);
        plain(0xfeaa, ObjectLife::activate);
        plain(0xfdba, ObjectLoop::particles);
        plain(0x539e, HeroSprite::run);
        plain(0x872a, StatusValues::run);
        plain(0xdcb6, ObjectLife::endOfFrame);
        PORTS.put(0x79ce, result(c -> { // next key of the keyboard buffer $7EE4 (8 bytes)
            c.a[0] = 0x7ee2;
            int r = c.mem.read16(0x7ee2);
            int key = MainLoop.readKey(c.mem);
            c.z = key < 0;
            c.d[0] = key < 0 ? 0 : (c.d[0] & 0xffffff00) | key;
            c.d[1] = key < 0 ? low(c.d[1], r) : 1;
        }, 0, 1, 8));
        // objects (a5)
        PORTS.put(0xdf38, c -> AnimPort.run(c.mem, object(c)));
        for (int engine : new int[]{0xe6ec, 0xe4ea, 0xeaae}) {
            PORTS.put(engine, c -> BehaviourPort.engine(c.mem, object(c), engine));
        }
        PORTS.put(0xf222, result(c -> c.d[0] = MapCollision.boxAttributes(c.mem, object(c), c.d[0], c.d[1]), 0));
        PORTS.put(0xf3e6, result(c -> c.d[0] = ObjectPhysics.groundProbe(c.mem, object(c), c.d[0], c.d[1]), 0));
        PORTS.put(0xf2c2, result(c -> {
            int r = ObjectPhysics.slopeProbe(c.mem, object(c), c.d[0], c.d[1]);
            c.d[0] = low(c.d[0], r >>> 16);
            c.d[3] = r & 0xffff;
        }, 0, 3));
        PORTS.put(0xdc90, c -> ObjectLoop.destroyLater(c.mem, object(c)));
        PORTS.put(0xfb58, c -> {
            bubba.world.Particle last = ObjectLoop.effect(c.mem, object(c), c.d[0]);
            if (last != null) {
                c.a[1] = last.address + 0x44; // the end of the last particle: 0xF7FE uses it
            }
        });
        PORTS.put(0x103d8, result(c -> { // a2 = record; d5 and the condition codes
            boolean inside = ObjectLife.zones(c.mem, c.a[2], object(c));
            c.d[5] = inside ? 1 : 0;
            flags(c, !inside);
        }, 5, 16));
        PORTS.put(0x107b2, result(c -> { // d0 = definition; a5 = the new object, Z = created
            Actor parent = object(c);
            Actor o = ObjectLife.spawnChild(c.mem, parent, c.d[0] & 0xffff);
            c.a[4] = parent.address;
            c.a[5] = o == null ? 0x17844 : o.address; // full: the allocator fails before its (a5)+
            flags(c, o != null);
        }, 13, 16));
        // hero
        for (int addr : new int[]{0xa3b2, 0xa54a, 0xa6c4, 0xa706, 0xa9f4, 0xaa88, 0xabe6, 0xacae, 0xacc6, 0xad08,
            0xae38, 0xb028, 0xb094, 0xb1d8, 0xb248, 0xb298, 0xb2ca, 0xb2fe, 0xb35c, 0xb736, 0xb8ae, 0xb97e, 0xba36,
            0xba46, 0xbb3e, 0xbbc4, 0xbc3e, 0xbd34, 0xb966, 0xb96e}) {
            handler(addr);
        }
        ending(0xadde, HeroHandlers::intoWater);
        ending(0xa8e6, HeroHandlers::throwStix);
        ending(0xa970, HeroHandlers::hitWithStix);
        ending(0xb6fc, HeroHandlers::teleportStart);
        // a1 = Bubba, a0 = the work area (state word at -2), d1 = sub-state
        PORTS.put(0x9fd8, c -> HeroStates.epilogue(c.mem, c.d[1]));
        PORTS.put(0xbdea, c -> HeroHandlers.releaseStix(c.mem, c.d[7])); // d7 = Stix's new state
        plain(0xf7fe, HeroHandlers::stixHits);
        PORTS.put(0xd850, result(c -> { // d6 = kind
            c.a[0] = 0x10aba;
            int d6 = HeroContacts.hurt(c.mem, c.d[6]);
            if (d6 != HeroContacts.NOT_HURT) {
                c.d[6] = d6;
                c.a[0] = 0xa04c;
            }
        }, 6, 8));
        // level start, check points
        plain(0x6c18, LevelStart::start);
        plain(0x8638, LevelStart::statusBar);
        plain(0x6cd8, m -> { }); // input routine: nothing (rts)
        PORTS.put(0xc666, result(c -> {
            BlockAnims.clear(c.mem);
            c.a[0] = 0xc752 + 20 * 0x16;
            c.d[0] = 0xffff;
        }, 0, 8));
        plain(0xcaea, Respawn::checkPoint);
        plain(0x102c4, Respawn::loadObjects);
        plain(0x10354, Respawn::killAll);
        plain(0x103aa, Respawn::rearm);
        plain(0x10268, Respawn::window);
        plain(0x10184, m -> Respawn.forward(m, false));
        plain(0x101bc, m -> Respawn.forward(m, true));
        plain(0x101f4, m -> Respawn.backward(m, false));
        plain(0x1022e, m -> Respawn.backward(m, true));
        PORTS.put(0x79ee, result(c -> { // display request (palette fade) at $42A2
            Fades.request(c.mem, c.a[0], c.a[1], c.d[0], c.a[2]);
            c.a[3] = 0x42a2 + 18;
        }, 11));
        // sound requests and BOB display: in Java only
        PORTS.put(0x7bc8, c -> Sound.play(c.mem, c.d[0], c.d[1], object(c)));
        PORTS.put(0x7bca, c -> Sound.play(c.mem, c.d[0], c.d[1], c.d[2], object(c)));
        plain(0x8470, m -> { });
    }

    /** The routines that have no original to compare with: never run on the 68000. */
    private static final Set<Integer> OUTPUT = Set.of(0x7bc8, 0x7bca, 0x8470);

    /** True for the sound and display routines, which only exist in Java. */
    public static boolean javaOnly(int addr) {
        return OUTPUT.contains(addr);
    }

    private static Actor object(M68k c) {
        return c.mem.actor(c.a[5]);
    }

    private static void flags(M68k c, boolean z) {
        c.n = false;
        c.z = z;
        c.v = false;
        c.c = false;
    }

    private Ports() {
    }

    /** Statistics of the verification: calls and differences per routine. */
    public static final Map<Integer, int[]> STATS = new java.util.TreeMap<>();
    private static final Set<Integer> REPORTED = new HashSet<>();

    static {
        if (VERIFY) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> STATS.forEach((a, st) ->
                    System.err.printf("port $%05X: %d calls, %d different%n", a, st[0], st[1]))));
        }
    }

    /** Runs the Java routine installed at addr (dev tools: fuzzing against the original). */
    public static void runJava(M68k c, int addr) {
        (PORTS.containsKey(addr) ? PORTS.get(addr) : c.hookAt(addr)).run(c);
    }

    /** The Java routines installed at their addresses, those of the level included. */
    public static void install(M68k cpu, LevelRoutines level) {
        PORTS.forEach((addr, port) -> install(cpu, addr, port));
        // object in a5, script position in a4 (in and out)
        level.scripts.keySet().forEach(addr -> install(cpu, addr,
                result(c -> c.a[4] = level.script(addr, object(c), c.a[4]), 12)));
        level.particles.keySet().forEach(addr -> install(cpu, addr, c -> level.particle(addr, c.mem.particle(c.a[0]))));
        // a0 = the end of the animation's record
        level.blocks.keySet().forEach(addr -> install(cpu, addr, c -> level.blockAnimation(addr,
                c.mem.blockAnimation((c.a[0] - 0xc752) / 0x16 - 1))));
        level.starts.keySet().forEach(addr -> install(cpu, addr, c -> level.start(addr)));
    }

    private static void install(M68k cpu, int addr, Port port) {
        cpu.hook(addr, VERIFY && !javaOnly(addr) ? c -> verify(c, addr, port) : port);
    }

    private static void verify(M68k c, int addr, Port port) {
        GameMemory ram = c.mem;
        int[] regs = c.saveRegisters();
        byte[] before = ram.snapshot();
        // the original runs on the same stack as the port: its return address replaces the
        // caller's (callNested pushes a sentinel), so a stored stack pointer is the same
        int ret = ram.read32(c.a[7]);
        c.a[7] += 4;
        c.callNested(addr, 5_000_000, true);
        c.a[7] -= 4;
        ram.write32(c.a[7], ret);
        int[] origRegs = c.saveRegisters();
        byte[] orig = ram.snapshot();
        ram.restore(before);
        c.restoreRegisters(regs);
        port.run(c);
        int diff = ram.firstDifference(orig);
        int badReg = -1;
        for (int r : port.outputs()) {
            int mask = r == 16 ? 0x0f : -1; // ccr: N Z V C (callers do not test X)
            if ((c.saveRegisters()[r] & mask) != (origRegs[r] & mask)) {
                badReg = r;
                break;
            }
        }
        int[] st = STATS.computeIfAbsent(addr, k -> new int[2]);
        st[0]++;
        if (diff >= 0 || badReg >= 0) {
            st[1]++;
            if (REPORTED.add(addr)) {
                System.err.printf("PORT $%05X differs: memory at $%X (68k %02X / java %02X)%s%n", addr, diff,
                        diff >= 0 ? orig[diff] & 0xff : 0, diff >= 0 ? ram.read8(diff) : 0,
                        badReg >= 0 ? String.format(", register %d 68k %X / java %X", badReg, origRegs[badReg],
                                c.saveRegisters()[badReg]) : "");
                // every differing byte (address: before / 68k / java), to locate the cause
                StringBuilder b = new StringBuilder("   ");
                int shown = 0;
                for (int a = 0; a < orig.length && shown < 32; a++) {
                    int j = ram.read8(a);
                    if ((orig[a] & 0xff) != j) {
                        b.append(String.format(" $%X:%02X/%02X/%02X", a, before[a] & 0xff, orig[a] & 0xff, j));
                        shown++;
                    }
                }
                System.err.println(b);
            }
            // keep the original's result so the game goes on exactly
            ram.restore(orig);
            c.restoreRegisters(origRegs);
        }
    }
}
