package bubba.world;

import bubba.cpu.GameMemory;

/** The joystick, the pause, the options and the scroll of the display. */
public final class Screen extends Record {

    public static final int ADDRESS = 0x8264;

    public Screen(GameMemory memory) {
        super(memory, ADDRESS, 0x3a);
    }

    /** Both moves of the frame. */
    public int scroll() {
        return longAt(0x00);
    }

    public void scroll(int v) {
        longAt(0x00, v);
    }

    /** Camera move of the frame, x (pixels). */
    public int scrollX() {
        return wordAt(0x00);
    }

    public void scrollX(int v) {
        wordAt(0x00, v);
    }

    /** Camera move of the frame, y (pixels). */
    public int scrollY() {
        return wordAt(0x02);
    }

    public void scrollY(int v) {
        wordAt(0x02, v);
    }

    /** Joystick byte of the frame (bits 0-3 up, down, left, right, bit 7 fire). */
    public int joystick() {
        return byteAt(0x05);
    }

    public void joystick(int v) {
        byteAt(0x05, v);
    }

    /** Not 0 in the pause. */
    public int paused() {
        return byteAt(0x07);
    }

    public void paused(int v) {
        byteAt(0x07, v);
    }

    /** The display waits for the logic. */
    public int waiting() {
        return byteAt(0x08);
    }

    public void waiting(int v) {
        byteAt(0x08, v);
    }

    /** Last key stored by the keyboard. */
    public int lastKey() {
        return byteAt(0x0a);
    }

    public void lastKey(int v) {
        byteAt(0x0a, v);
    }

    /** $FF once the frame is ready. */
    public int drawn() {
        return byteAt(0x0c);
    }

    public void drawn(int v) {
        byteAt(0x0c, v);
    }

    /** The camera jumped in this frame. */
    public int jumped() {
        return byteAt(0x0f);
    }

    public void jumped(int v) {
        byteAt(0x0f, v);
    }

    /** The camera has to jump. */
    public int jumping() {
        return byteAt(0x11);
    }

    public void jumping(int v) {
        byteAt(0x11, v);
    }

    /** Bit 7: music option. */
    public int music() {
        return byteAt(0x12);
    }

    public void music(int v) {
        byteAt(0x12, v);
    }

    /** The player gave the level up. */
    public int abandoned() {
        return byteAt(0x14);
    }

    public void abandoned(int v) {
        byteAt(0x14, v);
    }

    /** The music goes on at the next start. */
    public int musicKept() {
        return byteAt(0x15);
    }

    public void musicKept(int v) {
        byteAt(0x15, v);
    }

    /** Cleared when a frame starts. */
    public int frameStart() {
        return byteAt(0x18);
    }

    public void frameStart(int v) {
        byteAt(0x18, v);
    }

    /** Not 0: no action of Bubba. */
    public int locked() {
        return byteAt(0x19);
    }

    public void locked(int v) {
        byteAt(0x19, v);
    }

    /** Cleared when the pause ends. */
    public int keyWanted() {
        return byteAt(0x1a);
    }

    public void keyWanted(int v) {
        byteAt(0x1a, v);
    }

    /** The bonus that ends the level was taken. */
    public int bonusLevel() {
        return byteAt(0x1b);
    }

    public void bonusLevel(int v) {
        byteAt(0x1b, v);
    }

    /** First screen. */
    public int screen1() {
        return longAt(0x1e);
    }

    public void screen1(int v) {
        longAt(0x1e, v);
    }

    /** Second screen. */
    public int screen2() {
        return longAt(0x22);
    }

    public void screen2(int v) {
        longAt(0x22, v);
    }

    /** First block column shown. */
    public int column() {
        return wordAt(0x26);
    }

    public void column(int v) {
        wordAt(0x26, v);
    }

    /** First block row shown. */
    public int row() {
        return wordAt(0x28);
    }

    public void row(int v) {
        wordAt(0x28, v);
    }

    /** Both fine x scrolls. */
    public int fineBoth() {
        return longAt(0x2a);
    }

    public void fineBoth(int v) {
        longAt(0x2a, v);
    }

    /** Fine scroll of the two playfields. */
    public int delay() {
        return wordAt(0x2a);
    }

    public void delay(int v) {
        wordAt(0x2a, v);
    }

    /** X within the block. */
    public int fineX() {
        return wordAt(0x2c);
    }

    public void fineX(int v) {
        wordAt(0x2c, v);
    }

    /** Y within the block. */
    public int fineY() {
        return wordAt(0x2e);
    }

    public void fineY(int v) {
        wordAt(0x2e, v);
    }

    /** Screen displayed. */
    public int shown() {
        return longAt(0x32);
    }

    public void shown(int v) {
        longAt(0x32, v);
    }

    /** X origin of the objects on the screen. */
    public int originX() {
        return wordAt(0x36);
    }

    public void originX(int v) {
        wordAt(0x36, v);
    }

    /** Y origin of the objects on the screen. */
    public int originY() {
        return wordAt(0x38);
    }

    public void originY(int v) {
        wordAt(0x38, v);
    }

    /** Not 0: the map screen is short and has no music. */
    public int mapShort() {
        return byteAt(0x0d);
    }

    public void mapShort(int v) {
        byteAt(0x0d, v);
    }

    /** Cleared by the map screen, never read. */
    public int mapMark() {
        return byteAt(0x06);
    }

    public void mapMark(int v) {
        byteAt(0x06, v);
    }
}
