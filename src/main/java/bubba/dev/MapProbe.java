package bubba.dev;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.emu.AmigaDisplay;
import bubba.engine.Assets;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Paths;
import java.util.Set;

/**
 * Dev probe of the map screen between stages (code 0x532): runs it on the interpreter, one VBL
 * wait (0x1AE0) per frame, and saves some frames drawn by {@link AmigaDisplay}.
 * Usage: MapProbe <assets> <stage index 0-4> <out dir> <frame,frame,...>
 */
public final class MapProbe {

    private static final int RETURN = 0x00ffffe0;

    private MapProbe() {
    }

    public static void main(String[] args) throws Exception {
        Assets assets = new Assets(Paths.get(args[0]));
        int stage = Integer.parseInt(args[1]);
        File out = new File(args[2]);
        out.mkdirs();
        Set<Integer> shots = new java.util.TreeSet<>();
        for (String s : args[3].split(",")) {
            shots.add(Integer.parseInt(s));
        }
        bubba.emu.GameEmulator emu = new bubba.emu.GameEmulator(assets,
                bubba.level.LevelData.stage(assets, Math.min(5, stage + 1)), 3, 6, null);
        GameMemory m = emu.ram;
        M68k c = emu.cpu();
        m.write16(0x7ef8, stage);
        m.enableBlitter();
        c.hook(0x6ef8, x -> { });   // map.np loaded from disk: the music is played in Java
        c.hook(0x1bade, x -> { });  // module player
        AmigaDisplay display = new AmigaDisplay(m);
        c.a[7] = GameMemory.STACK_TOP;
        c.a[7] -= 4;
        m.write32(c.a[7], RETURN);
        int pc = 0x532, frame = 0;
        while (true) {
            int stop = c.runUntil(pc, new int[]{0x1ae0, RETURN}, 50_000_000);
            if (stop == RETURN) {
                break;
            }
            frame++;
            GameMemory.frame = frame;
            if (shots.contains(frame)) {
                ImageIO.write(display.render(0x6321c, 0), "png", new File(out, String.format("map_%04d.png", frame)));
                if (Boolean.getBoolean("sprites")) {
                    System.out.println("frame " + frame + " sprite lines shown " + java.util.Arrays.toString(display.shownLines));
                    int nz = 0;
                    for (int a = 0x8557e; a < 0x86d7e; a += 2) {
                        nz += m.read16(a) != 0 ? 1 : 0;
                    }
                    System.out.println("arrow source words non-zero: " + nz + " / " + (0x86d7e - 0x8557e) / 2);
                    System.out.printf("$1088C = %08X%n", m.read32(0x1088c));
                    for (int start = 0; start < 0xa29e; start += 0x1000) {
                        int n = 0;
                        for (int a = start; a < Math.min(0xa29e, start + 0x1000); a++) {
                            n += m.read8(0x80000 + a) != 0 ? 1 : 0;
                        }
                        System.out.printf("0x%x %d%n", start, n);
                    }
                    for (int s = 0; s < 8; s++) {
                        // SPRxPT moves at the top of the list (low word, then high word)
                        int pt = m.read16(0x63242 + 8 * s) << 16 | m.read16(0x6323e + 8 * s);
                        System.out.printf("frame %d spr%d pt %05X:", frame, s, pt);
                        for (int k = 0; k < 6; k++) {
                            System.out.printf(" %04X", m.read16(pt + 2 * k));
                        }
                        int lines = 0;
                        int first = ((m.read16(pt + 2) >> 8) | (m.read16(pt + 2) & 2) << 7)
                                - ((m.read16(pt) >> 8) | (m.read16(pt + 2) & 4) << 6);
                        for (int k = 0; k < Math.max(0, first); k++) {
                            if (m.read32(pt + 4 + 4 * k) != 0) {
                                lines++;
                            }
                        }
                        System.out.printf(" | %d non-empty data lines", lines);
                        System.out.println();
                    }
                }
                if (Boolean.getBoolean("dump")) {
                    for (int a = 0x6321c, i = 0; i < 400; i++, a += 4) {
                        int w1 = m.read16(a), w2 = m.read16(a + 2);
                        System.out.printf("%04X %04X%s", w1, w2, i % 8 == 7 ? "\n" : "  ");
                    }
                    System.out.println();
                }
            }
            pc = c.mem.read32(c.a[7]); // return from the VBL wait
            c.a[7] += 4;
            if (frame >= 2000) {
                break;
            }
        }
        System.out.println("frames " + frame);
    }
}
