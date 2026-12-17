package bubba.emu;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.engine.Assets;
import bubba.level.LevelData;

import java.awt.image.BufferedImage;

/**
 * The map shown before each stage (routine 0x532, ported in {@code bubba.game.MapPorts}): one
 * call of {@link #frame} per VBL, with the blitter enabled; {@link AmigaDisplay} shows the
 * copper list it builds at $6321C. The music (map.np) is played by the scene.
 * The routine scrolls to the next stage, shows the arrow, then waits for fire (joystick byte
 * $8269 >= $40) or about 1500 frames, and returns.
 * <p>
 * Dev: {@code interpreted = true} runs 0x532 itself on the 68000 interpreter (its routines
 * stay the Java ports): the reference of {@code dev.MapCompare}.
 */
public final class MapScreen {

    private static final int RETURN = 0x00ffffe0;
    private static final int COPPER = 0x6321c;
    /** Display window of the map ($2C91-$0CC1): 304 x 224 from beam $91, line $2C. */
    public static final int WIDTH = 304, HEIGHT = 224;

    public final GameMemory m;
    private final M68k c;
    private final AmigaDisplay display;
    private final boolean interpreted;
    private final int[] state = new int[2];
    private int pc = 0x532;
    private boolean done;

    /** @param stageIndex index (0-4) of the stage about to start */
    public MapScreen(Assets assets, int stageIndex) {
        this(assets, stageIndex, false);
    }

    public MapScreen(Assets assets, int stageIndex, boolean interpreted) {
        GameEmulator emu = new GameEmulator(assets, LevelData.stage(assets, stageIndex + 1), 3, 6, null);
        this.interpreted = interpreted;
        m = emu.ram;
        c = interpreted ? emu.cpu() : null;
        m.stage.set(stageIndex);
        m.mapWork.show();
        m.enableBlitter();
        display = new AmigaDisplay(m);
        if (interpreted) {
            c.a[7] = GameMemory.STACK_TOP - 4;
            m.write32(c.a[7], RETURN);
            c.hook(0x6ef8, x -> { });  // map.np loaded from the disk: played in Java
            c.hook(0x1bade, x -> { }); // module player
        }
    }

    /** One VBL with the joystick byte; false once the map is over. */
    public boolean frame(int joy) {
        if (done) {
            return false;
        }
        m.screen.joystick(joy);
        if (!interpreted) {
            done = !bubba.game.MapPorts.frame(m, state);
            return !done;
        }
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
