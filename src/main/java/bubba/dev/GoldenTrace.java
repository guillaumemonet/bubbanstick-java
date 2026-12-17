package bubba.dev;

import bubba.cpu.GameMemory;
import bubba.emu.GameEmulator;
import bubba.emu.MapScreen;
import bubba.engine.Assets;
import bubba.level.LevelData;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Dev oracle for refactoring the Java game code: plays every stage (and every map) with seeded
 * random joysticks and records a CRC of the whole game memory (the stack excepted) after every
 * frame. {@code record} writes the trace; {@code check} replays and reports the first frame whose
 * memory differs from the recorded trace; with -Dbubba.leaks=true it also lists the code that
 * reaches Bubba, Stix or an object through the memory instead of their {@link bubba.world.Actor}. With
 * -Dbubba.verifyFrames=true every frame is compared with the original code alone. Run with -Dbubba.invincible=true to go far.
 * Usage: GoldenTrace <assets> record|check <file> [frames per stage] [seeds]
 */
public final class GoldenTrace {

    private GoldenTrace() {
    }

    public static void main(String[] args) throws Exception {
        Assets assets = new Assets(Paths.get(args[0]));
        boolean record = args[1].equals("record");
        Path file = Paths.get(args[2]);
        int frames = args.length > 3 ? Integer.parseInt(args[3]) : 2500;
        int seeds = args.length > 4 ? Integer.parseInt(args[4]) : 2;
        // check: every frame against the recorded CRC of the same run and frame, stopping at the
        // first difference (a shorter run, -Dgolden.stages=1,3: a part of the trace)
        java.util.Map<String, String> ref = new java.util.HashMap<>();
        if (!record) {
            for (String l : Files.readAllLines(file)) {
                int sp = l.lastIndexOf(' ');
                ref.put(l.substring(0, sp), l.substring(sp + 1));
            }
        }
        String only = System.getProperty("golden.stages", "12345");
        List<String> lines = new ArrayList<>() {
            @Override
            public boolean add(String line) {
                int sp = line.lastIndexOf(' ');
                String want = ref.get(line.substring(0, sp));
                if (!record && !line.substring(sp + 1).equals(want)) {
                    System.out.println("FIRST DIFFERENCE: " + line.substring(0, sp) + " recorded " + want
                            + " / now " + line.substring(sp + 1));
                    System.exit(1);
                }
                return super.add(line);
            }
        };
        long t0 = System.nanoTime();
        for (int stage = 1; stage <= 5; stage++) {
            if (only.indexOf('0' + stage) < 0) {
                continue;
            }
            MapScreen map = new MapScreen(assets, stage - 1);
            for (int f = 0; map.frame(f >= 100 ? GameEmulator.FIRE : 0); f++) {
                lines.add("map" + stage + " " + f + " " + crc(map.m));
            }
            for (int seed = 1; seed <= seeds; seed++) {
                GameEmulator emu = new GameEmulator(assets, LevelData.stage(assets, stage), 9, 6, null);
                java.util.Random r = new java.util.Random(stage * 1000 + seed);
                int joy = 0;
                for (int f = 0; f < frames; f++) {
                    if (f % 12 == 0) {
                        int[] choices = {0, 8, 4, 9, 5, 0x80, 0x88, 0x84, 2, 1, 8, 8, 4, 0x89, 0x40};
                        joy = choices[r.nextInt(choices.length)];
                    }
                    boolean go = emu.frame(joy);
                    lines.add("s" + stage + "." + seed + " " + f + " " + crc(emu.ram));
                    if (!go) {
                        break;
                    }
                }
            }
        }
        System.out.printf("%d frames in %.1f s%n", lines.size(), (System.nanoTime() - t0) / 1e9);
        GameMemory.leaks().forEach((site, n) -> System.out.println("actor reached through the memory: " + site + " x" + n));
        if (GameEmulator.FRAMES_COMPARED[0] > 0) { // -Dbubba.verifyFrames
            System.out.printf("%d frames compared with the 68000 (%d not finished), %d bytes differ%n",
                    GameEmulator.FRAMES_COMPARED[0], GameEmulator.FRAMES_COMPARED[1], GameEmulator.FRAME_DIFFERENCES.size());
            GameEmulator.FRAME_DIFFERENCES.forEach((a, d) -> System.out.printf("  $%05X: %d frames, stage %d: 68000 %02X java %02X%n", a, d[0], d[1], d[2], d[3]));
        }
        if (record) {
            Files.write(file, lines);
            return;
        }
        if (lines.size() != ref.size() && only.equals("12345") && frames == 2500) {
            System.out.println("FIRST DIFFERENCE: recorded " + ref.size() + " frames / now " + lines.size());
            System.exit(1);
        }
        System.out.println("identical");
    }

    private static long crc(GameMemory m) {
        byte[] s = m.snapshot();
        // fade target $42AA and table $42B0: 0x79EE stores whatever d0 / a2 hold, also for the
        // fades that ignore them (0x4092, 0x41CA...): leftover registers, not game state
        for (int a : new int[]{0x42aa, 0x42ab, 0x42b0, 0x42b1, 0x42b2, 0x42b3}) {
            s[a] = 0;
        }
        CRC32 c = new CRC32();
        c.update(s, 0, GameMemory.STACK_TOP - 0x1000);
        return c.getValue();
    }
}
