package bubba.dev;

import bubba.emu.MapScreen;
import bubba.engine.Assets;

import java.nio.file.Paths;

/**
 * Dev check of the map routine 0x532 in Java against the same routine on the 68000
 * interpreter: both run side by side with the same joystick (fire from frame {@code fire},
 * -1 = never) and their whole memory is compared after every frame.
 * Usage: MapCompare <assets> <stage index 0-4> <fire frame>
 */
public final class MapCompare {

    private MapCompare() {
    }

    public static void main(String[] args) {
        Assets assets = new Assets(Paths.get(args[0]));
        int stage = Integer.parseInt(args[1]), fire = Integer.parseInt(args[2]);
        MapScreen ref = new MapScreen(assets, stage, true);
        MapScreen java = new MapScreen(assets, stage, false);
        for (int frame = 1; ; frame++) {
            int joy = fire >= 0 && frame >= fire ? bubba.emu.GameEmulator.FIRE : 0;
            boolean a = ref.frame(joy), b = java.frame(joy);
            java.m.write32(0x3688, ref.m.read32(0x3688)); // the stack pointer the unpacker keeps
            int diff = java.m.firstDifference(ref.m.snapshot());
            if (a != b || diff >= 0) {
                System.out.printf("frame %d: running %b / %b, first difference at $%X (68k %02X / java %02X)%n",
                        frame, a, b, diff, diff >= 0 ? ref.m.read8(diff) : 0, diff >= 0 ? java.m.read8(diff) : 0);
                return;
            }
            if (!a) {
                System.out.printf("stage index %d: %d frames, identical%n", stage, frame);
                return;
            }
        }
    }
}
