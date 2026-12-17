package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Bubba. He shares the position, speed, hit box and carrier of every {@link Actor}; from +$44 on
 * his record has its own fields, below (the {@link Actor} properties of the same offsets are
 * those of the objects).
 */
public final class Bubba extends Actor {

    public static final int ADDRESS = 0x10910;

    public Bubba(GameMemory memory) {
        super(memory, ADDRESS, 0x78);
    }

    /** +$44.w: not 0: against the side of a solid object. */
    public int onSide() {
        return wordAt(0x44);
    }

    public void onSide(int v) {
        wordAt(0x44, v);
    }

    /** +$46.w: the y of that side. */
    public int sideEdge() {
        return wordAt(0x46);
    }

    public void sideEdge(int v) {
        wordAt(0x46, v);
    }

    /** +$4C.b: $FF / 0: phase of the gesture in progress. */
    public int gesture() {
        return byteAt(0x4c);
    }

    public void gesture(int v) {
        byteAt(0x4c, v);
    }

    /** +$4C.w: counter over {@link #gesture}. */
    public int gestureCount() {
        return wordAt(0x4c);
    }

    public void gestureCount(int v) {
        wordAt(0x4c, v);
    }

    /** +$4E.w: sub-state of the state machine. */
    public int subState() {
        return wordAt(0x4e);
    }

    public void subState(int v) {
        wordAt(0x4e, v);
    }

    /** +$50.w: frame of the hardware sprites. */
    public int frame() {
        return wordAt(0x50);
    }

    public void frame(int v) {
        wordAt(0x50, v);
    }

    /** +$52.b: joystick byte of the last frame. */
    public int joystick() {
        return byteAt(0x52);
    }

    public void joystick(int v) {
        byteAt(0x52, v);
    }

    /** +$52.w: joystick of the last frame. */
    public int joystickWord() {
        return wordAt(0x52);
    }

    public void joystickWord(int v) {
        wordAt(0x52, v);
    }

    /** +$54.b: {@link #facingLeft} of the last frame drawn. */
    public int lastFacing() {
        return byteAt(0x54);
    }

    public void lastFacing(int v) {
        byteAt(0x54, v);
    }

    /** +$55.b: $FF = facing left. */
    public int facingLeft() {
        return byteAt(0x55);
    }

    public void facingLeft(int v) {
        byteAt(0x55, v);
    }

    /** +$56.b: not 0: Stix is in his hands. */
    public int holdsStix() {
        return byteAt(0x56);
    }

    public void holdsStix(int v) {
        byteAt(0x56, v);
    }

    /** +$57.b: $FF = running. */
    public int running() {
        return byteAt(0x57);
    }

    public void running(int v) {
        byteAt(0x57, v);
    }

    /** +$58.w: y speed at the start of the frame. */
    public int lastPvy() {
        return wordAt(0x58);
    }

    public void lastPvy(int v) {
        wordAt(0x58, v);
    }

    /** +$5A.b: frames fire is held. */
    public int fireTimer() {
        return byteAt(0x5a);
    }

    public void fireTimer(int v) {
        byteAt(0x5a, v);
    }

    /** +$5A.w: frames fire is held, and {@link #noThrow}. */
    public int fireHeld() {
        return wordAt(0x5a);
    }

    public void fireHeld(int v) {
        wordAt(0x5a, v);
    }

    /** +$5B.b: bit 7: Stix cannot be used in this state. */
    public int noThrow() {
        return byteAt(0x5b);
    }

    public void noThrow(int v) {
        byteAt(0x5b, v);
    }

    /** +$5C.l: added to the y speed every frame, 16.16. */
    public int gravity() {
        return longAt(0x5c);
    }

    public void gravity(int v) {
        longAt(0x5c, v);
    }

    /** +$60.l: y speed on slopes and steps, 16.16. */
    public int climbSpeed() {
        return longAt(0x60);
    }

    public void climbSpeed(int v) {
        longAt(0x60, v);
    }

    /** +$65.b: {@link #facingLeft} when he last touched a wall. */
    public int wallFacing() {
        return byteAt(0x65);
    }

    public void wallFacing(int v) {
        byteAt(0x65, v);
    }

    /** +$66.w: attributes of the blocks and objects touched. */
    public int contacts() {
        return wordAt(0x66);
    }

    public void contacts(int v) {
        wordAt(0x66, v);
    }

    /** +$68.w: last {@link #contacts} with a wall. */
    public int lastContacts() {
        return wordAt(0x68);
    }

    public void lastContacts(int v) {
        wordAt(0x68, v);
    }

    /** +$6A.w: his y when he last touched a wall. */
    public int wallPy() {
        return wordAt(0x6a);
    }

    public void wallPy(int v) {
        wordAt(0x6a, v);
    }

    /** +$6C.b: $FF = in the walking state. */
    public int walking() {
        return byteAt(0x6c);
    }

    public void walking(int v) {
        byteAt(0x6c, v);
    }

    /** +$6D.b: $FF = standing on Stix. */
    public int onStix() {
        return byteAt(0x6d);
    }

    public void onStix(int v) {
        byteAt(0x6d, v);
    }

    /** +$70.b: sides blocked: bits 0-3. */
    public int sides() {
        return byteAt(0x70);
    }

    public void sides(int v) {
        byteAt(0x70, v);
    }

    /** +$71.b: byte $71. */
    public int mark71() {
        return byteAt(0x71);
    }

    public void mark71(int v) {
        byteAt(0x71, v);
    }

    /** +$72.b: $FF = on the ground. */
    public int onGround() {
        return byteAt(0x72);
    }

    public void onGround(int v) {
        byteAt(0x72, v);
    }

    /** +$73.b: byte $73. */
    public int mark73() {
        return byteAt(0x73);
    }

    public void mark73(int v) {
        byteAt(0x73, v);
    }

    /** +$74.b: $FF = speed halved (slope, push). */
    public int slowed() {
        return byteAt(0x74);
    }

    public void slowed(int v) {
        byteAt(0x74, v);
    }
}
