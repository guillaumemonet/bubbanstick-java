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
 * memory differs from the recorded trace. Run with -Dbubba.invincible=true to go far.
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
        List<String> lines = new ArrayList<>();
        long t0 = System.nanoTime();
        for (int stage = 1; stage <= 5; stage++) {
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
        if (record) {
            Files.write(file, lines);
            return;
        }
        List<String> ref = Files.readAllLines(file);
        for (int i = 0; i < Math.max(ref.size(), lines.size()); i++) {
            String a = i < ref.size() ? ref.get(i) : "(end)", b = i < lines.size() ? lines.get(i) : "(end)";
            if (!a.equals(b)) {
                System.out.println("FIRST DIFFERENCE: recorded " + a + " / now " + b);
                System.exit(1);
            }
        }
        System.out.println("identical");
    }

    private static long crc(GameMemory m) {
        byte[] s = m.snapshot();
        CRC32 c = new CRC32();
        c.update(s, 0, GameMemory.STACK_TOP - 0x1000);
        return c.getValue();
    }
}
