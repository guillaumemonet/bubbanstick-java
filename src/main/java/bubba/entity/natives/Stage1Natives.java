package bubba.entity.natives;

import bubba.world.Actor;

import java.util.Map;

import static bubba.entity.natives.NativeContext.SET;

/**
 * Native routines of stage 1 (set1.bin), ported from the 68k code. Addresses are offsets in
 * set1.bin (loaded at $108EE); comments give the original instructions' logic.
 */
final class Stage1Natives {

    private Stage1Natives() {
    }

    static void register(Map<Integer, NativeRoutine> r) {
        r.put(0x1910, Stage1Natives::walkerWatch);
        r.put(0x1940, Stage1Natives::walkerStep);
        r.put(0x2a62, (c, o, a4) -> markerSprite(o, a4, 0x90));
        r.put(0x2a78, (c, o, a4) -> markerSprite(o, a4, 0x8f));
        r.put(0x356e, Stage1Natives::random44);
        r.put(0x202a, Stage1Natives::inBlock);
    }

    /**
     * $1910 (type 16, idle): is Bubba close? (-124 < dy < 80, -160 < dx < 160) - if so, face him
     * (+$30 = dx < 0) and go to the walking script $18A4, else stay in the idle loop $1898.
     */
    static int walkerWatch(NativeContext c, Actor o, int a4) {
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -124 || dy >= 80 || dx <= -160 || dx >= 160) {
            return SET + 0x1898;
        }
        o.facing(dx < 0 ? 0xff : 0);
        return SET + 0x18a4;
    }

    /**
     * $1940 (type 16, walking): back to idle when Bubba is far, turn around on a wall hit, when
     * Bubba is close behind, at the edge of a platform or in front of a wall (map test on the
     * block attributes: $13 = ground, $11 = wall, 4 = special block below).
     */
    static int walkerStep(NativeContext c, Actor o, int a4) {
        if (o.landed() == 0 || o.var2Byte() != 0) {
            return walkExit(o);
        }
        int dy = (short) o.dy(), dx = (short) o.dx();
        if (dy <= -164 || dy >= 120 || dx <= -256 || dx >= 256) {
            o.vx(0);
            o.vy(0);
            setAnim(o, SET + 0x183c);
            return SET + 0x1898; // Bubba far: back to the idle script
        }
        if (o.wallHit() != 0) { // hit a wall: turn around
            o.facing(~o.facing());
            return walkExit(o);
        }
        int face = (byte) o.facing();
        if (((face ^ dx) & 0x8000) != 0 && Math.abs(dx) <= 0x58 && dy < 40) {
            return turn(o); // Bubba close behind
        }
        // edge / wall test, only in the half of the block facing the walking direction
        int xl = (short) o.px() & 15;
        if (face < 0 ? xl >= 8 : xl < 8) {
            return walkExit(o);
        }
        int bx = (short) o.px() >> 4, by = ((short) o.py() - 1) >> 4;
        if ((c.cellAttribute(bx, by + 1) & 4) != 0) {
            return (byte) o.facing() < 0 ? SET + 0x18d4 : SET + 0x18f2;
        }
        int dir = face < 0 ? -1 : 1;
        if ((c.cellAttribute(bx + dir, by + 1) & 0x13) == 0) {
            return turn(o); // no ground ahead
        }
        for (int k = 0; k < 4; k++) {
            if ((c.cellAttribute(bx + k * dir, by) & 0x11) != 0) {
                return turn(o); // wall ahead
            }
        }
        return walkExit(o);
    }

    private static int turn(Actor o) {
        o.var2Byte(0xff);
        setAnim(o, SET + 0x184c);
        return walkExit(o);
    }

    private static int walkExit(Actor o) {
        return (byte) o.facing() < 0 ? SET + 0x18bc : SET + 0x18c8;
    }

    private static void setAnim(Actor o, int script) {
        o.animation(script);
        o.animationTimer(0);
        o.animationLoop(0);
    }

    /** $2A62 / $2A78 (types 65-76): sprite = ((type index - $40) * 2 + base) * 2. */
    static int markerSprite(Actor o, int a4, int base) {
        int d0 = (o.type() - 0x40) & 0xffff;
        d0 = ((d0 * 2 + base) * 2) & 0xffff;
        o.sprite(d0);
        return a4;
    }

    /** $202A: +$44 = $FF when the block at the object's position is a wall or a ground (bits $11). */
    static int inBlock(NativeContext c, Actor o, int a4) {
        int row = (((short) o.py() >> 4) & 0xffff) * c.ram.read16(0x10a48); // mulu.w
        int column = ((short) o.px() >> 4) * 2;
        int cell = (row & 0xffff0000) | ((row + column) & 0xffff); // add.w
        int block = (row & 0xffff0000) | c.ram.read16(c.ram.read32(0x10888) + cell);
        o.varByte((c.ram.read16(c.ram.read32(0x10890) + block) & 0x11) != 0 ? 0xff : 0);
        return a4;
    }

    /** $356E (types 79, 83): +$44 = random word. */
    static int random44(NativeContext c, Actor o, int a4) {
        o.var(c.random());
        return a4;
    }
}
