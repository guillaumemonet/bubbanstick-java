package bubba.world;

import bubba.cpu.GameMemory;

/** A particle of an effect: an animated picture on a path of its own. */
public final class Particle extends Record {

    public static final int SIZE = 0x44;

    Particle(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** 0 = free, 3 = used. */
    public int state() {
        return wordAt(0x00);
    }

    public void state(int v) {
        wordAt(0x00, v);
    }

    /** Level routine called at each frame (0 = none). */
    public int callback() {
        return longAt(0x02);
    }

    public void callback(int v) {
        longAt(0x02, v);
    }

    /** Position in the animation: frame time, picture (0 = none). */
    public int animation() {
        return longAt(0x06);
    }

    public void animation(int v) {
        longAt(0x06, v);
    }

    /** Frames before the next picture. */
    public int animationTimer() {
        return wordAt(0x0a);
    }

    public void animationTimer(int v) {
        wordAt(0x0a, v);
    }

    /** Times the animation is still played. */
    public int animationLoops() {
        return wordAt(0x0c);
    }

    public void animationLoops(int v) {
        wordAt(0x0c, v);
    }

    /** Start of the animation. */
    public int animationStart() {
        return longAt(0x0e);
    }

    public void animationStart(int v) {
        longAt(0x0e, v);
    }

    /** Picture * 4 (0 = not drawn). */
    public int sprite() {
        return wordAt(0x12);
    }

    public void sprite(int v) {
        wordAt(0x12, v);
    }

    /** Position in the script of the moves (0 = none). */
    public int motion() {
        return longAt(0x14);
    }

    public void motion(int v) {
        longAt(0x14, v);
    }

    /** X speed, 16.16. */
    public int vx() {
        return longAt(0x18);
    }

    public void vx(int v) {
        longAt(0x18, v);
    }

    /** Y speed, 16.16. */
    public int vy() {
        return longAt(0x1c);
    }

    public void vy(int v) {
        longAt(0x1c, v);
    }

    /** X acceleration. */
    public int ax() {
        return longAt(0x20);
    }

    public void ax(int v) {
        longAt(0x20, v);
    }

    /** Y acceleration. */
    public int ay() {
        return longAt(0x24);
    }

    public void ay(int v) {
        longAt(0x24, v);
    }

    /** Highest x speed. */
    public int maxVx() {
        return longAt(0x28);
    }

    public void maxVx(int v) {
        longAt(0x28, v);
    }

    /** Lowest x speed. */
    public int minVx() {
        return longAt(0x2c);
    }

    public void minVx(int v) {
        longAt(0x2c, v);
    }

    /** Highest y speed. */
    public int maxVy() {
        return longAt(0x30);
    }

    public void maxVy(int v) {
        longAt(0x30, v);
    }

    /** Lowest y speed. */
    public int minVy() {
        return longAt(0x34);
    }

    public void minVy(int v) {
        longAt(0x34, v);
    }

    /** X, 16.16. */
    public int x() {
        return longAt(0x38);
    }

    public void x(int v) {
        longAt(0x38, v);
    }

    /** X in pixels. */
    public int px() {
        return wordAt(0x38);
    }

    public void px(int v) {
        wordAt(0x38, v);
    }

    /** Y, 16.16. */
    public int y() {
        return longAt(0x3c);
    }

    public void y(int v) {
        longAt(0x3c, v);
    }

    /** Y in pixels. */
    public int py() {
        return wordAt(0x3c);
    }

    public void py(int v) {
        wordAt(0x3c, v);
    }

    /** Frames before the next move of the script (negative: the last one). */
    public int motionTimer() {
        return wordAt(0x40);
    }

    public void motionTimer(int v) {
        wordAt(0x40, v);
    }

    /** Both marks of the callbacks. */
    public int marks() {
        return wordAt(0x42);
    }

    public void marks(int v) {
        wordAt(0x42, v);
    }

    /** Mark of the callbacks. */
    public int mark() {
        return byteAt(0x42);
    }

    public void mark(int v) {
        byteAt(0x42, v);
    }
}
