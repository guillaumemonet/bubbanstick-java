package bubba.world;

import bubba.cpu.GameMemory;

/** The objects that hold or hurt Bubba, and values kept for the scripts. */
public final class Contacts extends Record {

    public static final int ADDRESS = 0x11120;

    public Contacts(GameMemory memory) {
        super(memory, ADDRESS, 0x32);
    }

    /** Bubba's y speed in the last frame. */
    public int lastVy() {
        return wordAt(0x00);
    }

    public void lastVy(int v) {
        wordAt(0x00, v);
    }

    /** The one before. */
    public int olderVy() {
        return wordAt(0x02);
    }

    public void olderVy(int v) {
        wordAt(0x02, v);
    }

    /** The one before. */
    public int oldestVy() {
        return wordAt(0x04);
    }

    public void oldestVy(int v) {
        wordAt(0x04, v);
    }

    /** Object that hurts by its back. */
    public int guard() {
        return longAt(0x0a);
    }

    public void guard(int v) {
        longAt(0x0a, v);
    }

    /** Not 0: {@link #guard} is in use. */
    public int guardActive() {
        return byteAt(0x0e);
    }

    public void guardActive(int v) {
        byteAt(0x0e, v);
    }

    /** Not 0: Bubba is caught by {@link #catcher}. */
    public int caught() {
        return byteAt(0x0f);
    }

    public void caught(int v) {
        byteAt(0x0f, v);
    }

    /** Object that caught Bubba. */
    public int catcher() {
        return longAt(0x10);
    }

    public void catcher(int v) {
        longAt(0x10, v);
    }

    /** Where Bubba is dropped. */
    public int dropPoint() {
        return longAt(0x14);
    }

    public void dropPoint(int v) {
        longAt(0x14, v);
    }

    /** X where Bubba is dropped. */
    public int dropX() {
        return wordAt(0x14);
    }

    public void dropX(int v) {
        wordAt(0x14, v);
    }

    /** Y where Bubba is dropped. */
    public int dropY() {
        return wordAt(0x16);
    }

    public void dropY(int v) {
        wordAt(0x16, v);
    }

    /** How he is caught. */
    public int swallowed() {
        return byteAt(0x18);
    }

    public void swallowed(int v) {
        byteAt(0x18, v);
    }

    /** $FF: the objects were loaded again. */
    public int reload() {
        return byteAt(0x19);
    }

    public void reload(int v) {
        byteAt(0x19, v);
    }

    /** Data of the protection. */
    public int protection() {
        return longAt(0x1a);
    }

    public void protection(int v) {
        longAt(0x1a, v);
    }

    /** Colours of the level. */
    public int colours() {
        return longAt(0x1e);
    }

    public void colours(int v) {
        longAt(0x1e, v);
    }

    /** Camera x, 16.16. */
    public int cameraX() {
        return longAt(0x22);
    }

    public void cameraX(int v) {
        longAt(0x22, v);
    }

    /** Camera x (pixels). */
    public int cameraPx() {
        return wordAt(0x22);
    }

    public void cameraPx(int v) {
        wordAt(0x22, v);
    }

    /** Camera y (pixels). */
    public int cameraPy() {
        return wordAt(0x26);
    }

    public void cameraPy(int v) {
        wordAt(0x26, v);
    }

    /** Lowest camera x of the level. */
    public int minX() {
        return longAt(0x2a);
    }

    public void minX(int v) {
        longAt(0x2a, v);
    }

    /** Highest camera x of the level. */
    public int maxX() {
        return longAt(0x2e);
    }

    public void maxX(int v) {
        longAt(0x2e, v);
    }
}
