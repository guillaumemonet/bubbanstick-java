package bubba.world;

import bubba.cpu.GameMemory;

/** Music fade and ends of the level. */
public final class LevelEnd extends Record {

    public static final int ADDRESS = 0x108e2;

    public LevelEnd(GameMemory memory) {
        super(memory, ADDRESS, 0xc);
    }

    /** The music fades. */
    public int musicFade() {
        return byteAt(0x00);
    }

    public void musicFade(int v) {
        byteAt(0x00, v);
    }

    /** Speed of the fade. */
    public int musicStep() {
        return byteAt(0x01);
    }

    public void musicStep(int v) {
        byteAt(0x01, v);
    }

    /** Period of the filtered music. */
    public int musicPeriod() {
        return wordAt(0x02);
    }

    public void musicPeriod(int v) {
        wordAt(0x02, v);
    }

    /** The level is completed. */
    public int done() {
        return byteAt(0x05);
    }

    public void done(int v) {
        byteAt(0x05, v);
    }

    /** Not 0: the level starts again with its variables. */
    public int again() {
        return byteAt(0x06);
    }

    public void again(int v) {
        byteAt(0x06, v);
    }

    /** The last boss is beaten. */
    public int gameOver() {
        return byteAt(0x07);
    }

    public void gameOver(int v) {
        byteAt(0x07, v);
    }

    /** Address of the sound driver. */
    public int soundDriver() {
        return longAt(0x08);
    }

    public void soundDriver(int v) {
        longAt(0x08, v);
    }

    /** The music of the map is playing. */
    public int mapMusic() {
        return byteAt(0x04);
    }

    public void mapMusic(int v) {
        byteAt(0x04, v);
    }
}
