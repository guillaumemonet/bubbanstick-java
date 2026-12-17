package bubba.game;

import bubba.world.Actor;

import bubba.cpu.GameMemory;

/** The game's sound request (0x7BC8 / 0x7BCA), sent to the game's {@link GameMemory.SoundOut}. */
public final class Sound {

    private Sound() {
    }

    /** 0x7BC8: sound n from the object obj, period added. */
    public static void play(GameMemory m, int n, int period, Actor obj) {
        at(m, n, period, 0, false, obj.px(), obj.py());
    }

    /** 0x7BCA: the same with a volume added. */
    public static void play(GameMemory m, int n, int period, int volume, Actor obj) {
        at(m, n, period, volume, true, obj.px(), obj.py());
    }

    /** A sound made at (x, y): n and the period / volume words as the game passes them. */
    public static void at(GameMemory m, int n, int period, int volume, boolean withVolume, int x, int y) {
        if (m.sound != null) {
            m.sound.play(n & 0xffff, (short) period, (short) volume, withVolume, x & 0xffff, y & 0xffff);
        }
    }
}
