package bubba.world;

import bubba.cpu.GameMemory;

/** What the player has: score, lives, energy, bonuses. */
public final class Player extends Record {

    public static final int ADDRESS = 0x108a0;

    public Player(GameMemory memory) {
        super(memory, ADDRESS, 0x22);
    }

    /** Bonuses of the list. */
    public int bonusCount() {
        return wordAt(0x00);
    }

    public void bonusCount(int v) {
        wordAt(0x00, v);
    }

    /** Not 0: Bubba never runs out of energy. */
    public int immortal() {
        return wordAt(0x16);
    }

    public void immortal(int v) {
        wordAt(0x16, v);
    }

    /** Score: 3 bytes of 2 digits. */
    public int score() {
        return longAt(0x18);
    }

    public void score(int v) {
        longAt(0x18, v);
    }

    /** Lives left. */
    public int lives() {
        return wordAt(0x1c);
    }

    public void lives(int v) {
        wordAt(0x1c, v);
    }

    /** Energy, 0-6. */
    public int energy() {
        return wordAt(0x1e);
    }

    public void energy(int v) {
        wordAt(0x1e, v);
    }

    /** Objects to collect found. */
    public int collected() {
        return wordAt(0x20);
    }

    public void collected(int v) {
        wordAt(0x20, v);
    }

    /** The bonus at a place of the list (1-3). */
    public int bonus(int index) {
        return byteAt(0x02 + index);
    }

    public void bonus(int index, int v) {
        byteAt(0x02 + index, v);
    }

    /** Two digits of the score (0 = the highest ones). */
    public int scoreDigits(int index) {
        return byteAt(0x18 + index);
    }

    public void scoreDigits(int index, int v) {
        byteAt(0x18 + index, v);
    }
}
