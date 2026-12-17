package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Work fields of Bubba's states. The same bytes hold different fields in different states:
 * each field says the state that uses it.
 */
public final class HeroWork extends Record {

    public static final int ADDRESS = 0xbda6;

    public HeroWork(GameMemory memory) {
        super(memory, ADDRESS, 0x24);
    }

    /**
     * Frames or steps left: before an idle animation, before he can stop walking, before
     * standing up, of an action, of being hurt or dying, of the teleport, before leaving.
     */
    public int timer() {
        return wordAt(0x00);
    }

    public void timer(int v) {
        wordAt(0x00, v);
    }

    /** Turning: the state he turns from. */
    public int turnedFrom() {
        return wordAt(0x00);
    }

    public void turnedFrom(int v) {
        wordAt(0x00, v);
    }

    /** Jumping: {@link #jumpPhase} and {@link #highJump}. */
    public int jumpPhases() {
        return longAt(0x00);
    }

    public void jumpPhases(int v) {
        longAt(0x00, v);
    }

    /** Jumping: negative before the take-off, 0 going up, 1 in the air, 2 landed. */
    public int jumpPhase() {
        return byteAt(0x00);
    }

    public void jumpPhase(int v) {
        byteAt(0x00, v);
    }

    /** Jumping: negative for the high take-off. */
    public int highJump() {
        return byteAt(0x01);
    }

    public void highJump(int v) {
        byteAt(0x01, v);
    }

    /** After a jump: shifted left at each frame; the bit 15 set ends the landing. */
    public int landing() {
        return wordAt(0x02);
    }

    public void landing(int v) {
        wordAt(0x02, v);
    }

    /** After a jump: negative when he lands crouching. */
    public int landingLow() {
        return byteAt(0x03);
    }

    public void landingLow(int v) {
        byteAt(0x03, v);
    }

    /** Jumping: highest x speed to the right. */
    public int maxRight() {
        return longAt(0x04);
    }

    public void maxRight(int v) {
        longAt(0x04, v);
    }

    /** Jumping: highest x speed to the left. */
    public int maxLeft() {
        return longAt(0x08);
    }

    public void maxLeft(int v) {
        longAt(0x08, v);
    }

    /** Standing: idle animations played since the last long one. */
    public int idleCount() {
        return wordAt(0x02);
    }

    public void idleCount(int v) {
        wordAt(0x02, v);
    }

    /** Standing: the idle animation playing (frame, delay pairs). */
    public int idleScript() {
        return longAt(0x04);
    }

    public void idleScript(int v) {
        longAt(0x04, v);
    }

    /** Standing: frames before the next frame of the idle animation. */
    public int idleDelay() {
        return byteAt(0x08);
    }

    public void idleDelay(int v) {
        byteAt(0x08, v);
    }

    /** Standing: the last short idle animation. */
    public int lastIdle() {
        return byteAt(0x0a);
    }

    public void lastIdle(int v) {
        byteAt(0x0a, v);
    }

    /** Standing: the last long idle animation. */
    public int lastLongIdle() {
        return byteAt(0x0b);
    }

    public void lastLongIdle(int v) {
        byteAt(0x0b, v);
    }

    /** Standing: $FF while a long idle animation plays. */
    public int longIdle() {
        return byteAt(0x0e);
    }

    public void longIdle(int v) {
        byteAt(0x0e, v);
    }

    /** Standing: frames during which a new walk is still a run. */
    public int runFrames() {
        return wordAt(0x0c);
    }

    public void runFrames(int v) {
        wordAt(0x0c, v);
    }

    /** Crouching: taken from the x speed at each step. */
    public int crouchBrake() {
        return longAt(0x02);
    }

    public void crouchBrake(int v) {
        longAt(0x02, v);
    }

    /** Crouching: steps of getting down. */
    public int crouchSteps() {
        return wordAt(0x06);
    }

    public void crouchSteps(int v) {
        wordAt(0x06, v);
    }

    /** Swimming: the y speed with which he jumps out of the water. */
    public int exitSpeed() {
        return longAt(0x00);
    }

    public void exitSpeed(int v) {
        longAt(0x00, v);
    }

    /** Action with Stix planted: the state before it. */
    public int actionFrom() {
        return wordAt(0x02);
    }

    public void actionFrom(int v) {
        wordAt(0x02, v);
    }

    /** Action with Stix planted: the step at which it acts. */
    public int actionFrame() {
        return wordAt(0x04);
    }

    public void actionFrame(int v) {
        wordAt(0x04, v);
    }

    /** Action with Stix planted: $FF on its first frame. */
    public int actionStart() {
        return byteAt(0x06);
    }

    public void actionStart(int v) {
        byteAt(0x06, v);
    }

    /** Stix thrown or swung: the state before it. */
    public int stixFrom() {
        return wordAt(0x0c);
    }

    public void stixFrom(int v) {
        wordAt(0x0c, v);
    }

    /** Stix thrown or swung: the sub-state before it. */
    public int stixFromSub() {
        return wordAt(0x0e);
    }

    public void stixFromSub(int v) {
        wordAt(0x0e, v);
    }

    /** Stix thrown or swung: steps left. */
    public int stixTime() {
        return wordAt(0x10);
    }

    public void stixTime(int v) {
        wordAt(0x10, v);
    }

    /** Stix: x where it leaves the hand or is planted, from Bubba. */
    public int stixDx() {
        return wordAt(0x12);
    }

    public void stixDx(int v) {
        wordAt(0x12, v);
    }

    /** Stix: y where it leaves the hand or is planted, from Bubba. */
    public int stixDy() {
        return wordAt(0x14);
    }

    public void stixDy(int v) {
        wordAt(0x14, v);
    }

    /** Stix swung: x of its hit box, from Bubba. */
    public int swingDx() {
        return wordAt(0x14);
    }

    public void swingDx(int v) {
        wordAt(0x14, v);
    }

    /** Stix swung: y of its hit box, from Bubba. */
    public int swingDy() {
        return wordAt(0x16);
    }

    public void swingDy(int v) {
        wordAt(0x16, v);
    }

    /** Stix swung: steps before it hits. */
    public int swingDelay() {
        return wordAt(0x18);
    }

    public void swingDelay(int v) {
        wordAt(0x18, v);
    }

    /** Hurt: the state before it. */
    public int hurtFrom() {
        return wordAt(0x10);
    }

    public void hurtFrom(int v) {
        wordAt(0x10, v);
    }

    /** Hurt: negative when thrown to the right. */
    public int hurtSide() {
        return wordAt(0x12);
    }

    public void hurtSide(int v) {
        wordAt(0x12, v);
    }

    /** Hurt: the high byte of {@link #hurtSide}. */
    public int hurtSideHigh() {
        return byteAt(0x12);
    }

    public void hurtSideHigh(int v) {
        byteAt(0x12, v);
    }

    /** Teleport: frames before the sound, while not held. */
    public int teleportWait() {
        return wordAt(0x02);
    }

    public void teleportWait(int v) {
        wordAt(0x02, v);
    }

    /** Teleport: the byte before {@link #faded}, and {@link #faded}. */
    public int teleportFlags() {
        return wordAt(0x04);
    }

    public void teleportFlags(int v) {
        wordAt(0x04, v);
    }

    /** Teleport: $FF once hidden. */
    public int faded() {
        return byteAt(0x05);
    }

    public void faded(int v) {
        byteAt(0x05, v);
    }

    /** Teleport: $FF while something is still to do (an object to create, a place to change). */
    public int pending() {
        return byteAt(0x06);
    }

    public void pending(int v) {
        byteAt(0x06, v);
    }

    /** On an edge: how far he leans (negative: backwards). */
    public int balance() {
        return wordAt(0x00);
    }

    public void balance(int v) {
        wordAt(0x00, v);
    }

    /** On an edge: {@link #wobbling} and {@link #wobbles}. */
    public int wobble() {
        return wordAt(0x02);
    }

    public void wobble(int v) {
        wordAt(0x02, v);
    }

    /** On an edge: $FF while he wobbles. */
    public int wobbling() {
        return byteAt(0x02);
    }

    public void wobbling(int v) {
        byteAt(0x02, v);
    }

    /** On an edge: rounds of wobbling. */
    public int wobbles() {
        return byteAt(0x03);
    }

    public void wobbles(int v) {
        byteAt(0x03, v);
    }

    /** On an edge: the state before it. */
    public int edgeFrom() {
        return wordAt(0x04);
    }

    public void edgeFrom(int v) {
        wordAt(0x04, v);
    }

    /** What to do when the scripted joystick ends (0 = nothing). */
    public int pendingAction() {
        return longAt(0x20);
    }

    public void pendingAction(int v) {
        longAt(0x20, v);
    }
}
