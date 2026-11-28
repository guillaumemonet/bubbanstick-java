package bubba.emu;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.engine.Assets;
import bubba.level.LevelData;

import java.awt.image.BufferedImage;

/**
 * The map shown before each stage (code 0x532): the original routine runs on the interpreter,
 * one frame per VBL wait (0x1AE0), with the blitter enabled; {@link AmigaDisplay} shows the
 * copper list it builds at $6321C. The music (map.np) is played by the scene, not loaded here.
 * The routine scrolls to the next stage, shows the arrow, then waits for fire (joystick byte
 * $8269 >= $40) or about 1500 frames, and returns.
 */
public final class MapScreen {

    private static final int RETURN = 0x00ffffe0;
    private static final int COPPER = 0x6321c;
    /** Display window of the map ($2C91-$0CC1): 304 x 224 from beam $91, line $2C. */
    public static final int WIDTH = 304, HEIGHT = 224;

    private final GameMemory m;
    private final M68k c;
    private final AmigaDisplay display;
    private int pc = 0x532;
    private boolean done;

    /** @param stageIndex index (0-4) of the stage about to start */
    public MapScreen(Assets assets, int stageIndex) {
        GameEmulator emu = new GameEmulator(assets, LevelData.stage(assets, stageIndex + 1), 3, 6, null);
        m = emu.ram;
        c = emu.cpu;
        m.write16(0x7ef8, stageIndex);
        m.enableBlitter();
        c.hook(0x6ef8, x -> { });  // map.np loaded from the disk: played in Java
        c.hook(0x1bade, x -> { }); // module player
        display = new AmigaDisplay(m);
        c.a[7] = GameMemory.STACK_TOP - 4;
        m.write32(c.a[7], RETURN);
    }

    /** One VBL with the joystick byte; false once the map is over. */
    public boolean frame(int joy) {
        if (done) {
            return false;
        }
        m.write8(0x8269, joy);
        int stop = c.runUntil(pc, new int[]{0x1ae0, RETURN}, 50_000_000);
        if (stop == RETURN) {
            done = true;
            return false;
        }
        pc = m.read32(c.a[7]); // return from the VBL wait
        c.a[7] += 4;
        return true;
    }

    /** The display window of the current frame. */
    public BufferedImage image() {
        return display.render(COPPER, 0).getSubimage(0x91 - AmigaDisplay.H0, 0, WIDTH, HEIGHT);
    }
}
