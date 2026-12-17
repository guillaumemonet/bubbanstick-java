package bubba.world;

import bubba.cpu.GameMemory;

/**
 * Something that lives in a level: Bubba, Stix or an object. It owns its state ({@link Record}).
 * <p>
 * The level scripts name the fields by offset (compare / set the word at +$44...), so the state
 * is kept as the original record and every field has a named property on it; {@link #byteAt},
 * {@link #wordAt} and {@link #longAt} are for the scripts. The values read are unsigned for
 * bytes and words (cast to {@code short} / {@code byte} for the signed value), positions and
 * speeds are 16.16: {@link #x} is the whole value, {@link #px} its pixels.
 * <p>
 * {@link #address} is the actor's identity in the level data (lists, script variables). An
 * actor made for an address that is no actor's slot (the particle callbacks pass a part of a
 * particle as if it were an object) is a view on the game memory there.
 */
public class Actor extends Record {

    /** Size of the record of an object and of Stix. */
    public static final int SIZE = 0xba;

    Actor(GameMemory memory, int address, int size) {
        super(memory, address, size);
    }

    /** False for the actor of a null reference (address 0). */
    public final boolean exists() {
        return address != 0;
    }

    /** The object under the feet ({@link #carrierRef}); check {@link #exists()}. */
    public final Actor carrier() {
        return memory.actor(carrierRef());
    }

    public final void carrier(Actor o) {
        carrierRef(o.address);
    }

    /** Sprite to draw (number + base), or $FFFE and more for nothing. */
    public final int drawnSprite() {
        int s = sprite();
        return s >= 0xfffe ? s : (s + spriteBase()) & 0xffff;
    }

    @Override
    public String toString() {
        return String.format("actor $%X (type %d)", address, type());
    }

    // ------------------------------------------------------------------ fields

    /** +$00.b: high byte of {@link #state}: 1 = in the list $176C0. */
    public int hittable() {
        return byteAt(0x00);
    }

    public void hittable(int v) {
        byteAt(0x00, v);
    }

    /** +$00.w: 0 = free slot; high byte: in the list of the objects hit by Stix, low byte: kind. */
    public int state() {
        return wordAt(0x00);
    }

    public void state(int v) {
        wordAt(0x00, v);
    }

    /** +$01.b: 1 small object, 2 big object, 3 particle. */
    public int kind() {
        return byteAt(0x01);
    }

    public void kind(int v) {
        byteAt(0x01, v);
    }

    /** +$02.w: x position in pixels (word). */
    public int px() {
        return wordAt(0x02);
    }

    public void px(int v) {
        wordAt(0x02, v);
    }

    /** +$02.l: x position, 16.16. */
    public int x() {
        return longAt(0x02);
    }

    public void x(int v) {
        longAt(0x02, v);
    }

    /** +$04.w: fraction of x. */
    public int xFraction() {
        return wordAt(0x04);
    }

    public void xFraction(int v) {
        wordAt(0x04, v);
    }

    /** +$06.w: y position in pixels (word). */
    public int py() {
        return wordAt(0x06);
    }

    public void py(int v) {
        wordAt(0x06, v);
    }

    /** +$06.l: y position, 16.16. */
    public int y() {
        return longAt(0x06);
    }

    public void y(int v) {
        longAt(0x06, v);
    }

    /** +$08.w: fraction of y. */
    public int yFraction() {
        return wordAt(0x08);
    }

    public void yFraction(int v) {
        wordAt(0x08, v);
    }

    /** +$0A.w: sprite number, $FFFE and more: nothing. */
    public int sprite() {
        return wordAt(0x0a);
    }

    public void sprite(int v) {
        wordAt(0x0a, v);
    }

    /** +$0B.b: low byte of {@link #sprite}. */
    public int spriteLow() {
        return byteAt(0x0b);
    }

    public void spriteLow(int v) {
        byteAt(0x0b, v);
    }

    /** +$0C.l: animation script (0 = none). */
    public int animation() {
        return longAt(0x0c);
    }

    public void animation(int v) {
        longAt(0x0c, v);
    }

    /** +$10.l: behaviour script (0 = none). */
    public int behaviour() {
        return longAt(0x10);
    }

    public void behaviour(int v) {
        longAt(0x10, v);
    }

    /** +$14.w: hit box: x offset. */
    public int boxX() {
        return wordAt(0x14);
    }

    public void boxX(int v) {
        wordAt(0x14, v);
    }

    /** +$16.w: hit box: y offset. */
    public int boxY() {
        return wordAt(0x16);
    }

    public void boxY(int v) {
        wordAt(0x16, v);
    }

    /** +$18.w: hit box: width. */
    public int boxWidth() {
        return wordAt(0x18);
    }

    public void boxWidth(int v) {
        wordAt(0x18, v);
    }

    /** +$1A.w: hit box: height. */
    public int boxHeight() {
        return wordAt(0x1a);
    }

    public void boxHeight(int v) {
        wordAt(0x1a, v);
    }

    /** +$1C.w: distance out of the window before the removal. */
    public int margin() {
        return wordAt(0x1c);
    }

    public void margin(int v) {
        wordAt(0x1c, v);
    }

    /** +$1E.b: draw layer (multiple of $41). */
    public int layer() {
        return byteAt(0x1e);
    }

    public void layer(int v) {
        byteAt(0x1e, v);
    }

    /** +$1F.b: behaviour engine: 0, 4 or 8. */
    public int engine() {
        return byteAt(0x1f);
    }

    public void engine(int v) {
        byteAt(0x1f, v);
    }

    /** +$20.w: x at the start of the frame (word). */
    public int lastPx() {
        return wordAt(0x20);
    }

    public void lastPx(int v) {
        wordAt(0x20, v);
    }

    /** +$20.l: x at the start of the frame, 16.16. */
    public int lastX() {
        return longAt(0x20);
    }

    public void lastX(int v) {
        longAt(0x20, v);
    }

    /** +$24.w: y at the start of the frame (word). */
    public int lastPy() {
        return wordAt(0x24);
    }

    public void lastPy(int v) {
        wordAt(0x24, v);
    }

    /** +$24.l: y at the start of the frame, 16.16. */
    public int lastY() {
        return longAt(0x24);
    }

    public void lastY(int v) {
        longAt(0x24, v);
    }

    /** +$28.w: x speed in pixels (word). */
    public int pvx() {
        return wordAt(0x28);
    }

    public void pvx(int v) {
        wordAt(0x28, v);
    }

    /** +$28.l: x speed, 16.16. */
    public int vx() {
        return longAt(0x28);
    }

    public void vx(int v) {
        longAt(0x28, v);
    }

    /** +$2C.w: y speed in pixels (word). */
    public int pvy() {
        return wordAt(0x2c);
    }

    public void pvy(int v) {
        wordAt(0x2c, v);
    }

    /** +$2C.l: y speed, 16.16. */
    public int vy() {
        return longAt(0x2c);
    }

    public void vy(int v) {
        longAt(0x2c, v);
    }

    /** +$2D.b: low byte of {@link #pvy}. */
    public int pvyLow() {
        return byteAt(0x2d);
    }

    public void pvyLow(int v) {
        byteAt(0x2d, v);
    }

    /** +$2E.w: fraction of vy. */
    public int vyFraction() {
        return wordAt(0x2e);
    }

    public void vyFraction(int v) {
        wordAt(0x2e, v);
    }

    /** +$30.b: $FF = facing left. */
    public int facing() {
        return byteAt(0x30);
    }

    public void facing(int v) {
        byteAt(0x30, v);
    }

    /** +$32.b: high byte of {@link #animationLoop}. */
    public int animationLoopHigh() {
        return byteAt(0x32);
    }

    public void animationLoopHigh(int v) {
        byteAt(0x32, v);
    }

    /** +$32.w: loop counter of the animation script. */
    public int animationLoop() {
        return wordAt(0x32);
    }

    public void animationLoop(int v) {
        wordAt(0x32, v);
    }

    /** +$32.l: {@link #animationLoop} and {@link #animationTimer}. */
    public int animationCounters() {
        return longAt(0x32);
    }

    public void animationCounters(int v) {
        longAt(0x32, v);
    }

    /** +$33.b: low byte of {@link #animationLoop}. */
    public int animationLoopLow() {
        return byteAt(0x33);
    }

    public void animationLoopLow(int v) {
        byteAt(0x33, v);
    }

    /** +$34.b: high byte of {@link #animationTimer}. */
    public int animationTimerHigh() {
        return byteAt(0x34);
    }

    public void animationTimerHigh(int v) {
        byteAt(0x34, v);
    }

    /** +$34.w: frame counter of the animation script. */
    public int animationTimer() {
        return wordAt(0x34);
    }

    public void animationTimer(int v) {
        wordAt(0x34, v);
    }

    /** +$36.l: return address of the animation script. */
    public int animationReturn() {
        return longAt(0x36);
    }

    public void animationReturn(int v) {
        longAt(0x36, v);
    }

    /** +$38.w: low word of {@link #animationReturn}. */
    public int animationReturnLow() {
        return wordAt(0x38);
    }

    public void animationReturnLow(int v) {
        wordAt(0x38, v);
    }

    /** +$3A.w: counted down every frame (Bubba: invulnerable while not 0). */
    public int timer() {
        return wordAt(0x3a);
    }

    public void timer(int v) {
        wordAt(0x3a, v);
    }

    /** +$3C.w: {@link #pushX} in pixels. */
    public int pushPx() {
        return wordAt(0x3c);
    }

    public void pushPx(int v) {
        wordAt(0x3c, v);
    }

    /** +$3C.l: x push by a solid object, 16.16. */
    public int pushX() {
        return longAt(0x3c);
    }

    public void pushX(int v) {
        longAt(0x3c, v);
    }

    /** +$40.l: x speed given by the carrier, 16.16. */
    public int carryX() {
        return longAt(0x40);
    }

    public void carryX(int v) {
        longAt(0x40, v);
    }

    /** +$44.b: first script variable (its first byte). */
    public int varByte() {
        return byteAt(0x44);
    }

    public void varByte(int v) {
        byteAt(0x44, v);
    }

    /** +$44.w: first script variable (word). */
    public int var() {
        return wordAt(0x44);
    }

    public void var(int v) {
        wordAt(0x44, v);
    }

    /** +$44.l: first script variable (long, often another object). */
    public int varLong() {
        return longAt(0x44);
    }

    public void varLong(int v) {
        longAt(0x44, v);
    }

    /** +$45.b: second byte of the script variables. */
    public int var1Byte() {
        return byteAt(0x45);
    }

    public void var1Byte(int v) {
        byteAt(0x45, v);
    }

    /** +$46.b: second script variable (its first byte). */
    public int var2Byte() {
        return byteAt(0x46);
    }

    public void var2Byte(int v) {
        byteAt(0x46, v);
    }

    /** +$46.w: second script variable (word). */
    public int var2() {
        return wordAt(0x46);
    }

    public void var2(int v) {
        wordAt(0x46, v);
    }

    /** +$47.b: fourth byte of the script variables. */
    public int var3Byte() {
        return byteAt(0x47);
    }

    public void var3Byte(int v) {
        byteAt(0x47, v);
    }

    /** +$48.l: address of the object under the feet (0 = none), see {@link #carrier()}. */
    public int carrierRef() {
        return longAt(0x48);
    }

    public void carrierRef(int v) {
        longAt(0x48, v);
    }

    /** +$4A.w: low word of {@link #carrierRef}. */
    public int carrierRefLow() {
        return wordAt(0x4a);
    }

    public void carrierRefLow(int v) {
        wordAt(0x4a, v);
    }

    /** +$4C.b: high byte of {@link #loop}. */
    public int loopHigh() {
        return byteAt(0x4c);
    }

    public void loopHigh(int v) {
        byteAt(0x4c, v);
    }

    /** +$4C.w: loop counter of the behaviour script. */
    public int loop() {
        return wordAt(0x4c);
    }

    public void loop(int v) {
        wordAt(0x4c, v);
    }

    /** +$4C.l: {@link #loop} and {@link #step}. */
    public int counters() {
        return longAt(0x4c);
    }

    public void counters(int v) {
        longAt(0x4c, v);
    }

    /** +$4E.w: frame counter of the behaviour script. */
    public int step() {
        return wordAt(0x4e);
    }

    public void step(int v) {
        wordAt(0x4e, v);
    }

    /** +$50.w: high word of {@link #behaviourReturn}. */
    public int behaviourReturnHigh() {
        return wordAt(0x50);
    }

    public void behaviourReturnHigh(int v) {
        wordAt(0x50, v);
    }

    /** +$50.l: return address of the behaviour script. */
    public int behaviourReturn() {
        return longAt(0x50);
    }

    public void behaviourReturn(int v) {
        longAt(0x50, v);
    }

    /** +$52.b: third byte of {@link #behaviourReturn}. */
    public int behaviourReturnByte() {
        return byteAt(0x52);
    }

    public void behaviourReturnByte(int v) {
        byteAt(0x52, v);
    }

    /** +$52.w: low word of {@link #behaviourReturn}. */
    public int behaviourReturnLow() {
        return wordAt(0x52);
    }

    public void behaviourReturnLow(int v) {
        wordAt(0x52, v);
    }

    /** +$54.l: level record the object comes from (0 = none). */
    public int record() {
        return longAt(0x54);
    }

    public void record(int v) {
        longAt(0x54, v);
    }

    /** +$58.l: class definition. */
    public int definition() {
        return longAt(0x58);
    }

    public void definition(int v) {
        longAt(0x58, v);
    }

    /** +$5C.w: type index (record number - 1). */
    public int type() {
        return wordAt(0x5c);
    }

    public void type(int v) {
        wordAt(0x5c, v);
    }

    /** +$5C.l: {@link #type} and {@link #score}. */
    public int typeLong() {
        return longAt(0x5c);
    }

    public void typeLong(int v) {
        longAt(0x5c, v);
    }

    /** +$5E.w: points given when beaten (BCD). */
    public int score() {
        return wordAt(0x5e);
    }

    public void score(int v) {
        wordAt(0x5e, v);
    }

    /** +$62.b: $FF = Bubba stands on it. */
    public int ridden() {
        return byteAt(0x62);
    }

    public void ridden(int v) {
        byteAt(0x62, v);
    }

    /** +$63.b: not 0: never removed when out of the window. */
    public int kept() {
        return byteAt(0x63);
    }

    public void kept(int v) {
        byteAt(0x63, v);
    }

    /** +$64.b: $FF = on the ground. */
    public int landed() {
        return byteAt(0x64);
    }

    public void landed(int v) {
        byteAt(0x64, v);
    }

    /** +$64.w: {@link #landed} and the next byte. */
    public int landedWord() {
        return wordAt(0x64);
    }

    public void landedWord(int v) {
        wordAt(0x64, v);
    }

    /** +$65.b: byte $65. */
    public int landedLow() {
        return byteAt(0x65);
    }

    public void landedLow(int v) {
        byteAt(0x65, v);
    }

    /** +$66.b: $FF = in a trigger zone / hit. */
    public int touched() {
        return byteAt(0x66);
    }

    public void touched(int v) {
        byteAt(0x66, v);
    }

    /** +$66.w: {@link #touched} and the next byte. */
    public int touchedWord() {
        return wordAt(0x66);
    }

    public void touchedWord(int v) {
        wordAt(0x66, v);
    }

    /** +$67.b: byte $67. */
    public int touchedLow() {
        return byteAt(0x67);
    }

    public void touchedLow(int v) {
        byteAt(0x67, v);
    }

    /** +$68.b: byte $68. */
    public int mark68() {
        return byteAt(0x68);
    }

    public void mark68(int v) {
        byteAt(0x68, v);
    }

    /** +$69.b: byte $69, set by Stix landing on it. */
    public int mark69() {
        return byteAt(0x69);
    }

    public void mark69(int v) {
        byteAt(0x69, v);
    }

    /** +$6A.b: hit a solid object from below. */
    public int bumped() {
        return byteAt(0x6a);
    }

    public void bumped(int v) {
        byteAt(0x6a, v);
    }

    /** +$6B.b: $FF = standing on {@link #carrier()}. */
    public int carried() {
        return byteAt(0x6b);
    }

    public void carried(int v) {
        byteAt(0x6b, v);
    }

    /** +$6C.b: byte $6C. */
    public int mark6c() {
        return byteAt(0x6c);
    }

    public void mark6c(int v) {
        byteAt(0x6c, v);
    }

    /** +$6D.b: number of the trigger zone that fired. */
    public int zone() {
        return byteAt(0x6d);
    }

    public void zone(int v) {
        byteAt(0x6d, v);
    }

    /** +$6E.b: big objects: 3 / 4 / 6 = frozen / one-shot / armed.... */
    public int triggerFlags() {
        return byteAt(0x6e);
    }

    public void triggerFlags(int v) {
        byteAt(0x6e, v);
    }

    /** +$6E.w: {@link #triggerFlags} and the next byte. */
    public int triggerWord() {
        return wordAt(0x6e);
    }

    public void triggerWord(int v) {
        wordAt(0x6e, v);
    }

    /** +$70.w: big objects: action on trigger. */
    public int triggerAction() {
        return wordAt(0x70);
    }

    public void triggerAction(int v) {
        wordAt(0x70, v);
    }

    /** +$72.l: big objects: the other state. */
    public int otherAnimation() {
        return longAt(0x72);
    }

    public void otherAnimation(int v) {
        longAt(0x72, v);
    }

    /** +$76.l: big objects: the other state. */
    public int otherBehaviour() {
        return longAt(0x76);
    }

    public void otherBehaviour(int v) {
        longAt(0x76, v);
    }

    /** +$7A.l: big objects: the other state. */
    public int other7a() {
        return longAt(0x7a);
    }

    public void other7a(int v) {
        longAt(0x7a, v);
    }

    /** +$7E.l: big objects: the other state. */
    public int other7e() {
        return longAt(0x7e);
    }

    public void other7e(int v) {
        longAt(0x7e, v);
    }

    /** +$82.w: behaviour towards the others (word). */
    public int flags() {
        return wordAt(0x82);
    }

    public void flags(int v) {
        wordAt(0x82, v);
    }

    /** +$82.l: {@link #flags} and {@link #savedFlags}. */
    public int flagsLong() {
        return longAt(0x82);
    }

    public void flagsLong(int v) {
        longAt(0x82, v);
    }

    /** +$83.b: low byte of {@link #flags}: 1 solid, 2 can be picked up, 4 hurts Bubba, 8 / 4 hit by Stix. */
    public int solidity() {
        return byteAt(0x83);
    }

    public void solidity(int v) {
        byteAt(0x83, v);
    }

    /** +$84.w: {@link #flags} before a hit. */
    public int savedFlags() {
        return wordAt(0x84);
    }

    public void savedFlags(int v) {
        wordAt(0x84, v);
    }

    /** +$86.w: x relative to Bubba (pixels). */
    public int dx() {
        return wordAt(0x86);
    }

    public void dx(int v) {
        wordAt(0x86, v);
    }

    /** +$88.w: y relative to Bubba (pixels). */
    public int dy() {
        return wordAt(0x88);
    }

    public void dy(int v) {
        wordAt(0x88, v);
    }

    /** +$8A.w: random byte drawn at the creation. */
    public int random() {
        return wordAt(0x8a);
    }

    public void random(int v) {
        wordAt(0x8a, v);
    }

    /** +$8B.b: counter, 2 a frame from a random start. */
    public int phase() {
        return byteAt(0x8b);
    }

    public void phase(int v) {
        byteAt(0x8b, v);
    }

    /** +$8C.l: lowest x speed. */
    public int minVx() {
        return longAt(0x8c);
    }

    public void minVx(int v) {
        longAt(0x8c, v);
    }

    /** +$90.l: highest x speed. */
    public int maxVx() {
        return longAt(0x90);
    }

    public void maxVx(int v) {
        longAt(0x90, v);
    }

    /** +$94.l: lowest y speed. */
    public int minVy() {
        return longAt(0x94);
    }

    public void minVy(int v) {
        longAt(0x94, v);
    }

    /** +$98.l: highest y speed. */
    public int maxVy() {
        return longAt(0x98);
    }

    public void maxVy(int v) {
        longAt(0x98, v);
    }

    /** +$9C.b: not 0: Stix is planted in it. */
    public int stuckByStix() {
        return byteAt(0x9c);
    }

    public void stuckByStix(int v) {
        byteAt(0x9c, v);
    }

    /** +$9C.w: {@link #stuckByStix} and {@link #strength}. */
    public int stuckByStixWord() {
        return wordAt(0x9c);
    }

    public void stuckByStixWord(int v) {
        wordAt(0x9c, v);
    }

    /** +$9D.b: hit points. */
    public int strength() {
        return byteAt(0x9d);
    }

    public void strength(int v) {
        byteAt(0x9d, v);
    }

    /** +$9E.b: $FF / 1 = stopped by a wall on the left / right. */
    public int wallHit() {
        return byteAt(0x9e);
    }

    public void wallHit(int v) {
        byteAt(0x9e, v);
    }

    /** +$9E.w: {@link #wallHit} and {@link #floorHit}. */
    public int mapHits() {
        return wordAt(0x9e);
    }

    public void mapHits(int v) {
        wordAt(0x9e, v);
    }

    /** +$9F.b: 1 = landed, $FF = stopped by a ceiling. */
    public int floorHit() {
        return byteAt(0x9f);
    }

    public void floorHit(int v) {
        byteAt(0x9f, v);
    }

    /** +$A0.w: added to {@link #sprite}. */
    public int spriteBase() {
        return wordAt(0xa0);
    }

    public void spriteBase(int v) {
        wordAt(0xa0, v);
    }

    /** +$A2.l: state before a hit (restored by the animation opcode $7C). */
    public int savedBehaviour() {
        return longAt(0xa2);
    }

    public void savedBehaviour(int v) {
        longAt(0xa2, v);
    }

    /** +$A6.l: state before a hit (restored by the animation opcode $7C). */
    public int savedCounters() {
        return longAt(0xa6);
    }

    public void savedCounters(int v) {
        longAt(0xa6, v);
    }

    /** +$AA.l: state before a hit (restored by the animation opcode $7C). */
    public int savedBehaviourReturn() {
        return longAt(0xaa);
    }

    public void savedBehaviourReturn(int v) {
        longAt(0xaa, v);
    }

    /** +$AE.l: state before a hit (restored by the animation opcode $7C). */
    public int savedAnimation() {
        return longAt(0xae);
    }

    public void savedAnimation(int v) {
        longAt(0xae, v);
    }

    /** +$B2.l: state before a hit (restored by the animation opcode $7C). */
    public int savedAnimationCounters() {
        return longAt(0xb2);
    }

    public void savedAnimationCounters(int v) {
        longAt(0xb2, v);
    }

    /** +$B6.l: state before a hit (restored by the animation opcode $7C). */
    public int savedAnimationReturn() {
        return longAt(0xb6);
    }

    public void savedAnimationReturn(int v) {
        longAt(0xb6, v);
    }
}
