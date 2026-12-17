package bubba.world;

import bubba.cpu.GameMemory;

/** Work fields of Bubba's states: what the first ones hold depends on the state. */
public final class HeroWork extends Record {

    public static final int ADDRESS = 0xbda6;

    public HeroWork(GameMemory memory) {
        super(memory, ADDRESS, 0x24);
    }

    /** What to do when the scripted joystick ends (0 = nothing). */
    public int pendingAction() {
        return longAt(0x20);
    }

    public void pendingAction(int v) {
        longAt(0x20, v);
    }
}
