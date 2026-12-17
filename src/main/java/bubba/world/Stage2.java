package bubba.world;

import bubba.cpu.GameMemory;

/** The variables of stage 2. */
public final class Stage2 extends StageRecord {

    Stage2(GameMemory memory) {
        super(memory, 2, 0x12c4a, 0x1c);
    }

    /** The 4 doors. */
    public int allDoors() {
        return longAt(0x00);
    }

    public void allDoors(int v) {
        longAt(0x00, v);
    }

    /** Next place where Bubba is carried, 0, 2... 8. */
    public int carriedTo() {
        return byteAt(0x04);
    }

    public void carriedTo(int v) {
        byteAt(0x04, v);
    }

    /** Next one of the table of objects thrown. */
    public int thrown() {
        return byteAt(0x05);
    }

    public void thrown(int v) {
        byteAt(0x05, v);
    }

    /** Counter of an action done one time out of 3. */
    public int oneInThree() {
        return byteAt(0x06);
    }

    public void oneInThree(int v) {
        byteAt(0x06, v);
    }

    /** Kept when the part of the map changes. */
    public int kept() {
        return byteAt(0x07);
    }

    public void kept(int v) {
        byteAt(0x07, v);
    }

    /** Objects arrived. */
    public int arrivals() {
        return byteAt(0x08);
    }

    public void arrivals(int v) {
        byteAt(0x08, v);
    }

    /** $FF: the object of type $7E is gone. */
    public int vanished() {
        return byteAt(0x09);
    }

    public void vanished(int v) {
        byteAt(0x09, v);
    }

    /** $FF: the object that chases Bubba has reached him. */
    public int chaseOver() {
        return byteAt(0x0a);
    }

    public void chaseOver(int v) {
        byteAt(0x0a, v);
    }

    /** Choice shown, 0-4. */
    public int choice() {
        return byteAt(0x0b);
    }

    public void choice(int v) {
        byteAt(0x0b, v);
    }

    /** Not 0: the touched objects no longer take Bubba's target. */
    public int noTarget() {
        return byteAt(0x0c);
    }

    public void noTarget(int v) {
        byteAt(0x0c, v);
    }

    /** Choice made, 0-4. */
    public int chosen() {
        return byteAt(0x0d);
    }

    public void chosen(int v) {
        byteAt(0x0d, v);
    }

    /** Copy of {@link #kept}. */
    public int keptCopy() {
        return byteAt(0x12);
    }

    public void keptCopy(int v) {
        byteAt(0x12, v);
    }

    /** Cleared when an object starts to blink. */
    public int blinking() {
        return byteAt(0x14);
    }

    public void blinking(int v) {
        byteAt(0x14, v);
    }

    /** Side given to the walkers. */
    public int walkersFacing() {
        return byteAt(0x1a);
    }

    public void walkersFacing(int v) {
        byteAt(0x1a, v);
    }

    /** $FF: Bubba is carried away. */
    public int carriedAway() {
        return byteAt(0x1b);
    }

    public void carriedAway(int v) {
        byteAt(0x1b, v);
    }

    /** A door (0-3): $FF until it is drawn. */
    public void door(int index, int v) {
        byteAt(index, v);
    }

    /** $FF once the object of this number (from 0) was created. */
    public int created(int index) {
        return byteAt(0x0e + index);
    }

    public void created(int index, int v) {
        byteAt(0x0e + index, v);
    }

    /** Everything cleared but the first fields, for another part of the map. */
    public void clearPart() {
        for (int i = 0x0b; i < size(); i++) {
            byteAt(i, 0);
        }
        keptCopy(kept());
    }
}
