package bubba.game;

import bubba.world.Actor;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
import bubba.cpu.M68k;
import bubba.entity.natives.NativeContext;

/**
 * Routines of the levels' own code (set*.bin, loaded at $108EE), by level file id and address:
 * block animation callbacks, level start and respawn routines, and some object-script natives
 * (the others are in {@link bubba.entity.natives}, {@link LevelNatives} and {@link Stage5Boss}).
 * <p>
 * Also 0xC67A (shared): start a block animation.
 */
final class SetCode {

    private SetCode() {
    }

    static void register(String fileId, LevelRoutines r) {
        switch (fileId) {
            case "1" -> {
                r.start(0x11caa, SetCode::stage1Start);
                r.start(0x12346, m -> checkCode(m, 0x13e96, 0xb043ac46));
                r.start(0x13636, SetCode::stage1SecondPart);
                r.block(0x11ce0, (c, entryEnd) -> stage1Lights(c.mem, entryEnd));
                r.particle(0x12f86, SetCode::particleEnd);
            }
            case "5" -> {
                r.start(0x12612, SetCode::stage2Start);
                r.start(0x1258c, SetCode::stage2MapHalf);
                r.block(0x12c18, SetCode::stage2Callback);
                r.block(0x12c12, (c, entryEnd) -> {
                    c.mem.write16(entryEnd - 0x16, 1);
                    stage2Callback(c, entryEnd);
                });
                r.action(0x1302e, SetCode::stage2Bounce);
                r.script(0x15f40, SetCode::scriptAfterCheck);
                r.action(0x144e6, SetCode::stage2NewDirection);
                r.action(0x14440, (m, o) -> { // vx = +$44, vy = -2
                    o.pvx(o.var());
                    o.pvy(-2);
                });
            }
            case "3" -> {
                r.start(0x11376, SetCode::stage3LevelStart);
                r.start(0x12cf0, SetCode::stage3Start);
                r.block(0x12d26, (c, entryEnd) -> stage3Lava(c.mem, entryEnd));
                r.script(0x15836, SetCode::scriptAfterCheck);
                r.action(0x1430e, SetCode::stage3NearB7);
                r.action(0x144ae, (m, o) -> o.varLong(o.vy()));
                r.action(0x1457e, SetCode::stage3Timer);
                r.action(0x137d0, (m, o) -> { // at the point $11142 / $11146 (y: top of the screen)
                    o.px(m.read16(0x11142) + 0x90);
                    o.py(m.read16(0x11146));
                });
                r.action(0x13616, SetCode::stage3RandomJump);
                r.action(0x13a7a, (m, o) -> m.write8(0x12e9e, ~m.read8(0x12e9e)));
                r.action(0x15816, (m, o) -> stage3ClearHits(m));
                r.action(0x156de, SetCode::stage3RandomSpeed);
                r.action(0x15454, (m, o) -> m.write32(0x10af2, o.address));
                r.action(0x12ea8, (m, o) -> { // Bubba held by the demo joystick for a frame
                    m.write8(0xbda1, 0);
                    m.write16(0xbda2, 1);
                });
                r.script(0x14218, (c, o, next) -> stage3Aim(c.ram, o));
                r.action(0x142aa, (m, o) -> stixOn(m, o, true));
            }
            case "4" -> {
                r.start(0x12566, SetCode::stage4Start);
                r.start(0x12540, m -> {
                    m.write32(0x10ad4, 0x03060700);
                    checkCode(m, 0x14720, 0xb043b4fc);
                });
                r.block(0x12586, (c, entryEnd) -> {
                    c.mem.write16(entryEnd - 0x16, 1);
                    stage4Current(c.mem, entryEnd);
                });
                r.particle(0x1323a, (m, p) -> {
                    m.write32(p + 2, 0);
                    playSoundAt(m, p, 0x51, 0, -0x20);
                });
                r.particle(0x1323e, (m, p) -> playSoundAt(m, p, 0x51, 0, -0x20));
                r.particle(0x131c6, SetCode::stage4Surface);
                r.action(0x12614, SetCode::stage4UnderBlock);
            }
            case "6" -> {
                r.start(0x12386, SetCode::stage5Start);
                r.start(0x123aa, SetCode::stage5Respawn);
                r.start(0x137f8, SetCode::stage5Water);
                r.start(0x16d2e, SetCode::stage5SecondPart);
                r.start(0x129a2, SetCode::stage5Blocks);
                r.block(0x129ee, (c, entryEnd) -> stage5Callback(c.mem, entryEnd));
                r.particle(0x12622, (m, p) -> m.write32(0x12d5e, 0));
                r.action(0x12fcc, (m, o) -> {
                    m.write32(0x1112a, o.address);
                    m.write8(0x1112e, 0xff);
                });
                r.action(0x1316c, (m, o) -> stixOn(m, o, false));
                r.action(0x1315e, (m, o) -> { // at Stix's position
                    o.x(m.stix.x());
                    o.y(m.stix.y());
                });
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ 0xC67A

    /** The block animation queue: a word count, then 20 entries of $16 bytes. */
    private static final int ANIM_QUEUE = 0xc750;
    private static final int ANIM_ENTRIES = 0x14;
    private static final int ANIM_ENTRY = 0x16;

    /**
     * 0xC67A: a new entry in the block animation queue $C750 (20 entries, the last free one):
     * timer 1, frame list, size, source, destination, step, blit size from the size. Returns the
     * end of the entry (the callers set its timer at -$16), or $C752 when the queue is full
     * (the callers still write the timer there).
     */
    static int startAnim(GameMemory m, int frames, int size, int source, int dest, int step) {
        int count = m.read16(ANIM_QUEUE);
        if ((short) count >= ANIM_ENTRIES) {
            return ANIM_QUEUE + 2;
        }
        int entry = ANIM_QUEUE + 2 + ANIM_ENTRIES * ANIM_ENTRY;
        do {
            entry -= ANIM_ENTRY;
        } while ((short) m.read16(entry) > 0);
        m.write16(ANIM_QUEUE, count + 1);
        m.write16(entry, 1);
        m.write32(entry + 2, frames);
        m.write16(entry + 6, 0);
        m.write16(entry + 8, size);
        m.write32(entry + 0xa, source);
        m.write32(entry + 0xe, dest);
        m.write16(entry + 0x12, step);
        m.write16(entry + 0x14, blitSize(size));
        return entry + ANIM_ENTRY;
    }

    /** The blitter size word of an animation of {@code size} bytes: (size / 2) lines << 6, 1 word wide. */
    private static int blitSize(int size) {
        return ((((size & 0xffff) >>> 1) << 6) + 1) & 0xffff;
    }

    /**
     * Start of the block animation of the callback {@code routine} (frames $10B1A, source =
     * -routine, size 0, step 0), its first call after {@code delay} frames.
     */
    private static void startCallback(GameMemory m, int routine, int dest, int delay) {
        int end = startAnim(m, 0x10b1a, 0, -routine, dest, 0);
        m.write16(end - ANIM_ENTRY, delay);
    }

    // ------------------------------------------------------------------ copy protection

    /** The xor of the 5 longs of code at {@code addr}. */
    private static int codeChecksum(GameMemory m, int addr) {
        int x = 0;
        for (int k = 0; k < 5; k++) {
            x ^= m.read32(addr + 4 * k);
        }
        return x;
    }

    /**
     * Copy protection of the set code: the 5 longs at addr must xor to {@code expected}, else the
     * original shifts its return address by -1 and crashes. (The movem.l source is PC-relative:
     * the disassembly shows it 2 bytes too low.)
     */
    private static void checkCode(GameMemory m, int addr, int expected) {
        if (codeChecksum(m, addr) != expected) {
            throw new IllegalStateException(String.format("level code changed at $%X: the original crashes", addr));
        }
    }

    /** Stages 2 and 3 natives ($15F40 / $15836): the script a4 - 1 unless the checksum matches. */
    private static int scriptAfterCheck(NativeContext c, Actor o, int next) {
        GameMemory m = c.ram;
        return m.read32(m.read32(0x1113a) + 0x4098) == 0x38891291 ? next : next - 1;
    }

    // ------------------------------------------------------------------ stage 1

    /** One step of the game's generator at $10894 as four words (movem.w / eor / ror / add). */
    private static void randomWords(GameMemory m) {
        int d2 = m.read16(RND), d3 = m.read16(RND + 2), d4 = m.read16(RND + 4), d5 = m.read16(RND + 6);
        d3 ^= d2;
        d4 ^= d3;
        d5 ^= d4;
        d5 = ((d5 >>> 1) | (d5 << 15)) & 0xffff;
        d2 ^= d5;
        d4 = (d4 + d2) & 0xffff;
        m.write16(RND, d2);
        m.write16(RND + 2, d3);
        m.write16(RND + 4, d4);
        m.write16(RND + 6, d5);
    }

    /** Stage 1: the frame lists of the lights, and the size of each when there are 16. */
    private static final int LIGHT_FRAMES = 0x13a4e, LIGHT_LIST = 0x40;
    /** Stage 1: the 16 lights' blocks (offsets in the graphics). */
    private static final int LIGHT_BLOCKS = 0x12362;

    /**
     * Stage 1, $11CE0: callback of a block animation ({@code entryEnd} = end of its queue
     * entry). Every other call it builds new frame lists (a random pattern, or 16 shifted ones)
     * and starts 16 one-block animations (frames from slot 512+).
     */
    static void stage1Lights(GameMemory m, int entryEnd) {
        m.write16(entryEnd - 0x10, 0);
        int flip = ~m.read8(0x11e3a) & 0xff;
        m.write8(0x11e3a, flip);
        boolean together = (flip & 0x80) == 0;
        if (together) {
            m.write16(entryEnd - 0x16, lightsTogether(m));
            ObjectLoop.effect(m, m.bubba, 0x8c);
        } else {
            int first = m.read8(RND) + 0x100;
            m.write16(entryEnd - 0x16, first);
            lightsApart(m, (short) (first - 8));
        }
        // $11DEE: the 16 animations
        int graphics = m.read32(0x1088c);
        for (int i = 0; i < 16; i++) {
            int source = graphics + 0x10000 + i * 0x180;
            int dest = graphics + m.read16(LIGHT_BLOCKS + 2 * i);
            int end = startAnim(m, LIGHT_FRAMES + (together ? 0 : i * LIGHT_LIST), 0x80, source, dest, 0);
            if (together) {
                m.write16(end - ANIM_ENTRY, (i >>> 2) + 1);
            }
        }
    }

    /**
     * One random frame list for the 16 lights: rows of the frames 0, 1, 2 shorter and shorter,
     * then the same backwards. Returns its length (frames).
     */
    private static int lightsTogether(GameMemory m) {
        randomWords(m);
        int rnd = RND;
        int row = 3 - (m.read8(rnd++) & 1); // rows left
        int perRow = (m.read8(rnd++) & 1) + 1; // repetitions of the 3 frames, less 1
        int total = 0;
        int duration = 4;
        int out = LIGHT_FRAMES;
        int lastRow = 0;
        for (; row >= 0; row--) {
            int count = perRow;
            if (row == 0) {
                perRow = m.read8(rnd++) & 3;
                count += perRow;
                lastRow = out;
            }
            int rowLength = 0;
            for (int i = 0; i <= count; i++) {
                for (int frame = 0; frame < 3; frame++) {
                    m.write8(out++, frame);
                    m.write8(out++, duration);
                }
                rowLength += 3 * duration;
            }
            total += row != 0 ? 2 * rowLength : rowLength;
            duration--;
            perRow++;
        }
        for (int from = lastRow - 6; from >= LIGHT_FRAMES; from -= 6) {
            m.write16(out, m.read16(from));
            m.write32(out + 2, m.read32(from + 2));
            out += 6;
        }
        m.write16(out, 0);
        return total + 4;
    }

    /** 16 frame lists, each a random series of the frames 0, 1, 2, 3 and 0 in {@code length} frames. */
    private static void lightsApart(GameMemory m, int length) {
        for (int block = 0; block < 16; block++) {
            randomWords(m);
            int rnd = RND;
            int left = length;
            int out = LIGHT_FRAMES + block * LIGHT_LIST;
            m.write8(out++, 0);
            for (int i = 0; i < 7; i++) {
                int duration = (m.read8(rnd++) & 0x7f) + 8;
                left -= duration + 0xc;
                if (left < 0) {
                    break;
                }
                m.write8(out++, duration);
                m.write32(out, 0x01030203);
                m.write16(out + 4, 0x103);
                m.write8(out + 6, 0);
                out += 7;
            }
            m.write8(out, 0);
        }
    }

    /** Stage 1, $11CAA: level start; the lights callback ($11CE0) started, first delay $32. */
    static void stage1Start(GameMemory m) {
        if (m.read8(0x10a42) != 0) {
            stage1SecondPart(m);
        }
        m.write16(0x10ac4, 0x19);
        m.write8(0x11e3a, 0);
        startCallback(m, 0x11ce0, 0, 0x32);
    }

    /** Stage 1, $13636: second part of the map: 10 block graphics copied, 2 blocks solid. */
    static void stage1SecondPart(GameMemory m) {
        blockCopy(m, 0x11800, 0x1d80, 0x100a);
        setSolid(m, m.read16(0x10f18));
        setSolid(m, m.read16(0x10f1a));
    }

    /** Attribute bit 1 (solid) of the block at {@code offset} in the block table $10890. */
    private static void setSolid(GameMemory m, int offset) {
        int table = m.read32(0x10890);
        m.write16(table + offset, m.read16(table + offset) | 2);
    }

    // ------------------------------------------------------------------ stage 2

    /**
     * Stage 2, $12C18: callback. When $10AD9 is set: the other half of the map ($10A42
     * inverted, $1258C), the byte $12C57 (cleared by $1258C) kept, the objects reloaded.
     */
    static void stage2Callback(M68k c, int entryEnd) {
        GameMemory m = c.mem;
        m.write16(entryEnd - 0x10, 0);
        if (m.read8(0x10ad9) == 0) {
            return;
        }
        m.write8(0x10ad9, 0);
        m.write8(0x10ad8, 0);
        m.write16(0x10a42, ~m.read16(0x10a42));
        int kept = m.read8(0x12c57);
        stage2MapHalf(m);
        m.write8(0x12c57, kept);
        m.write8(0x11139, 0);
        Respawn.loadObjects(c);
    }

    /**
     * Stage 2, $1258C: the map half chosen by $10A42 ($10888 = $10B0C or $10B10), the sound
     * filter (when the driver's flag +$6AE is set), then the copy protection check.
     */
    static void stage2MapHalf(GameMemory m) {
        int a = 0x12c55;
        for (int i = 0; i < 7; i++) {
            m.write8(a++, 0);
        }
        m.write8(a++, m.read8(0x12c51));
        for (int i = 0; i < 9; i++) {
            m.write8(a++, 0);
        }
        m.write8(0x108e2, 0);
        boolean second = (short) m.read16(0x10a42) >= 0;
        int filter = second ? 2 : 0;
        int period = second ? 0x100 : 0x80;
        if ((m.read8(m.read32(0x108ea) + 0x6ae) & 0x80) != 0) {
            m.write16(0x108e2 + 2, period);
            m.write8(0xbfe001, m.read8(0xbfe001) & 0xfd); // CIA: audio filter
            m.write8(0xbfe001, m.read8(0xbfe001) | filter);
        }
        m.write32(0x10888, m.read32(second ? 0x10b10 : 0x10b0c));
        checkCode(m, 0x15f40, 0xb043cf1c);
    }

    /** Stage 2, $12612: level start; callback $12C12 started (destination the map + $2148). */
    static void stage2Start(GameMemory m) {
        if (m.read8(0x108e8) == 0) {
            m.write32(0x12c4a, 0xffffffff);
            for (int i = 0; i < 6; i++) {
                m.write8(0x12c4e + i, 0);
            }
        }
        m.cameraLimits.maxY(m.cameraLimits.maxY() - 0x1e00000);
        m.camera.bubbaMaxY(m.camera.bubbaMaxY() - 0x1e00000);
        int map = m.read32(0x10888);
        m.write32(0x10b0c, map);
        m.write32(0x10b10, map + 0x2148);
        startCallback(m, 0x12c12, map + 0x2148, 1);
    }

    /** $1302E: object native: bouncing, speed kept in +$44. */
    static void stage2Bounce(GameMemory m, Actor obj) {
        if (obj.vx() == 0) {
            int v = ~obj.facing() & 0xff;
            obj.facing(v);
            boolean left = (v & 0x80) != 0;
            obj.animation(left ? 0x12fca : 0x12fac);
            obj.animationTimer(0);
            obj.pvx(left ? -6 : 6);
            obj.vy(0xfffc0000);
        }
        if (obj.landed() != 0) {
            int speed = obj.varLong();
            if (speed > 0x10000) {
                int up = -speed;
                obj.vy(up - (up >> 2));
            }
        }
        obj.varLong(obj.vy());
    }

    /**
     * Stage 2, $144E6: a new random direction (0 to 10, 12 and 14 folded to 4 and 6) other than
     * the last one (+$46); +$46 = it, +$44 = its speed word from the table $14514.
     */
    static void stage2NewDirection(GameMemory m, Actor obj) {
        int bits = random(m) & 0xffff;
        int direction;
        do {
            direction = bits & 0xe;
            if (direction >= 0xc) {
                direction -= 8;
            }
            bits = (((bits >>> 5) | (bits << 11)) ^ 0xff) & 0xffff;
        } while (direction == obj.var2());
        obj.var2(direction);
        obj.var(m.read16(0x14514 + direction));
    }

    // ------------------------------------------------------------------ stage 3

    /**
     * $12CF0: clears the level's work bytes, then the copy-protection check.
     */
    static void stage3Start(GameMemory m) {
        m.write32(0x12e90, 0);
        m.write8(0x12e94, 0);
        for (int i = 0; i < 6; i++) {
            m.write8(0x12e9e + i, 0);
        }
        checkCode(m, 0x15836, 0xb043c7e6);
    }

    /** Stage 1, $12F86: a particle of the effect $8E at the end of its motion: other animation, stopped. */
    private static void particleEnd(GameMemory m, int particle) {
        if (m.read16(particle + 0x40) == 1) {
            m.write16(particle + 0x0c, m.read16(0x12fb4));
            m.write32(particle + 6, 0x12fb6);
            m.write16(particle + 0x0a, 1);
            m.write16(particle + 0x40, 0xfff8);
            m.write32(particle + 0x14, 0x13e58);
            m.write32(particle + 2, 0);
        }
    }

    /** Stage 3, $11376: level start; callback $12D26 started. */
    static void stage3LevelStart(GameMemory m) {
        m.write16(0x10ac4, 0x19);
        m.cameraLimits.minPx(0x10);
        startCallback(m, 0x12d26, 0, 1);
    }

    /** Stage 3: the shaking's table ($28 bytes, offsets and sound ramps), and its position (2 words). */
    private static final int SHAKES = 0x12e48, SHAKE_STEP = 0x12e90;
    /** Stage 3: the shaking (byte, 0 = none, else its number) and its sound's period (word, 0 = none). */
    private static final int SHAKING = 0x12e94, RUMBLE = 0x12ea6;

    /**
     * $12D26: callback (every frame): the graphics of the 3 lava blocks follow the object
     * $10AEA's y; while $12E94 is set, the screen shakes and the rumble's period and volume
     * go up or down by the tables.
     */
    private static void stage3Lava(GameMemory m, int entryEnd) {
        m.write16(entryEnd - 0x16, 1);
        m.write16(entryEnd - 0x10, 0);
        int level = m.read32(0x10aea);
        if (level != 0) {
            lavaBlocks(m, m.actor(level).py() & 7);
        }
        int shaking = (byte) m.read8(SHAKING);
        if (shaking != 0) {
            shakeScreen(m, shaking - 1);
        }
        if (m.read16(RUMBLE) != 0) {
            rumble(m, shaking);
        }
    }

    /** The graphics of the 3 lava blocks $10DD0, {@code line} lines down. */
    private static void lavaBlocks(GameMemory m, int line) {
        int graphics = m.read32(0x1088c) + 0xdd80 + (line << 7);
        int table = m.read32(0x10890) + 2 + (short) (m.read16(0x10a64) & 0xfffc);
        m.write32(table + m.read16(0x10dd2), graphics);
        m.write32(table + m.read16(0x10dd0), graphics + 0x400);
        m.write32(table + m.read16(0x10dd4), graphics + 0x800);
    }

    /** The next offset of the shaking n: x by its table, y one line every other frame. */
    private static void shakeScreen(GameMemory m, int n) {
        int first = m.read16(SHAKES + 2 * n), length = m.read16(SHAKES + 2 * n + 2) - first;
        int step = m.read16(SHAKE_STEP);
        m.cameraLimits.shakeX(m.read8(SHAKES + (short) first + (short) step));
        m.write16(SHAKE_STEP, (short) (step + 1) >= (short) length ? 0 : step + 1);
        int side = ~m.read16(SHAKE_STEP + 2) & 0xffff;
        m.write16(SHAKE_STEP + 2, side);
        int y = (side & 0x8000) != 0 ? 1 : 0;
        m.cameraLimits.shakeY(y);
        m.write16(0x1090e, -y);
        m.write8(0x108c2, 0xff);
    }

    /**
     * The sound channel of the driver playing the rumble (records of $E bytes at $108EA + $7C8,
     * mark $FFFE): its period and volume towards the limits of the shaking; without shaking
     * the volume goes down, then the sound ends.
     */
    private static void rumble(GameMemory m, int shaking) {
        int channel = m.read32(0x108ea) + 0x7ba, chip = 0xdff096; // period $DFF0A6, volume $DFF0A8
        int left = 4;
        do {
            if (left-- == 0) {
                return;
            }
            channel += 0xe;
            chip += 0x10;
        } while (m.read16(channel) != 0xfffe);
        int volume = channel + 0xa;
        if (shaking == 0) {
            int v = (short) (m.read16(volume) - 1);
            m.write16(volume, v);
            if (v >= 0) {
                m.write16(chip + 2, v);
            }
            if (v == 0) {
                m.write16(channel, 0);
                m.write16(RUMBLE, 0);
            }
            return;
        }
        int ramps = SHAKES + 0x28 + 8 * (shaking - 1); // limit and step of the period, then the volume
        int period = ramp(m.read16(RUMBLE), m.read16(ramps), m.read16(ramps + 2));
        m.write16(RUMBLE, period);
        m.write16(chip, period);
        int v = ramp(m.read16(volume), m.read16(ramps + 4), m.read16(ramps + 6));
        m.write16(volume, v);
        m.write16(chip + 2, v);
    }

    /** value + step, not beyond the limit (words). */
    private static int ramp(int value, int limit, int step) {
        int v = (short) (value + step);
        return (short) step < 0 ? Math.max(v, (short) limit) : Math.min(v, (short) limit);
    }

    /** |x of a - x of b| as a word (neg.w keeps -$8000). */
    private static int distanceX(Actor a, Actor b) {
        int dx = (short) (a.px() - b.px());
        return dx < 0 ? (short) -dx : dx;
    }

    /**
     * $1430E: +$44 set when an object of type $B7 (list $10AAC) is within 2 pixels in x; that
     * object's script +$C becomes $14348. Only the first $B7 object is looked at (the original
     * clears its loop counter).
     */
    static void stage3NearB7(GameMemory m, Actor obj) {
        obj.varByte(0);
        int list = m.read32(0x10aac);
        int n = m.read16(list);
        for (int i = 0; i < n; i++) {
            Actor other = m.actor(m.read32(list + 2 + 4 * i));
            if (other.type() != 0xb7) {
                continue;
            }
            if (distanceX(other, obj) - 2 <= 0) {
                obj.varByte(0xff);
                other.animation(0x14348);
            }
            return;
        }
    }

    /**
     * $1457E: timer +$45 (random $10-$1F when it runs out); while +$46 is not set, +$44 counts
     * down and at 0 +$47 = +$30 and +$46 is set; otherwise +$46 cleared.
     */
    static void stage3Timer(GameMemory m, Actor obj) {
        if ((byte) obj.var2Byte() <= 0) {
            int t = (byte) obj.var1Byte() - 1;
            obj.var1Byte(t);
            if (t > 0) {
                obj.var2Byte(0);
                return;
            }
        }
        random(m);
        obj.var1Byte((m.read32(RND) & 0xf) + 0x10);
        if ((byte) obj.var2Byte() > 0) {
            obj.var2Byte(0);
            return;
        }
        int n = (byte) (obj.varByte() - 1);
        obj.varByte(n);
        if (n < 0) {
            obj.var2Byte(0);
            return;
        }
        obj.var3Byte(obj.facing());
        obj.var2Byte(0xff);
    }

    /**
     * $13616: random jump: vx = ±(random & +$44), vy = -($90 + random & $1F), +$98 / +$94 =
     * ±(the random's upper word * 4 + $C0000).
     */
    static void stage3RandomJump(GameMemory m, Actor obj) {
        int r0 = random(m);
        int r1 = m.read32(RND);
        int vx = r1 & obj.var();
        if ((short) r0 < 0) {
            vx = -vx;
        }
        obj.pvx(vx);
        obj.pvy(-((r0 & 0x1f) + 0x90));
        int reach = ((r1 >>> 16) << 2) + 0xc0000; // clr.w, swap, lsl.l #2, addi.l
        obj.maxVy(reach);
        obj.minVy(-reach);
    }

    /** $15816: +$63 cleared on every object of the lists $10AA8 and $10AAC. */
    static void stage3ClearHits(GameMemory m) {
        for (int head : new int[]{0x10aa8, 0x10aac}) {
            int list = m.read32(head);
            int n = m.read16(list);
            for (int i = 0; i < n; i++) {
                m.actor(m.read32(list + 2 + 4 * i)).kept(0);
            }
        }
    }

    /** $156DE: random speed: vx = (random & $1F) - $10, vy = random & $F. */
    static void stage3RandomSpeed(GameMemory m, Actor obj) {
        int r0 = random(m);
        int r1 = m.read32(RND);
        obj.pvx((byte) ((r1 & 0x1f) - 0x10));
        obj.pvy(r0 & 0xf);
    }

    /** $14218: the table of the quarter where Bubba is, seen from the object. */
    static int stage3Aim(GameMemory m, Actor obj) {
        boolean left = (short) (m.bubba.px() - 0x22 - obj.px()) < 0;
        boolean up = (short) (m.bubba.py() - 0x34 - obj.py()) < 0;
        if (left) {
            return up ? 0x141e8 : 0x141f4;
        }
        return up ? 0x14200 : 0x1420c;
    }

    /**
     * Stage 3 $142AA / stage 5 $1316C: Stix ($10988) put on the object (its position, and in
     * stage 3 its speed; stage 5: speed 0), the object's image cleared.
     */
    static void stixOn(GameMemory m, Actor obj, boolean keepSpeed) {
        m.stix.direction((short) obj.sprite() >> 1);
        m.stix.x(obj.x());
        m.stix.y(obj.y());
        m.stix.vx(keepSpeed ? obj.vx() : 0);
        m.stix.vy(keepSpeed ? obj.vy() : 0);
        m.stix.phaseState(4);
        m.stix.solidity(m.stix.solidity() & ~2);
        m.stix.phaseStateHigh(0);
        m.stix.target(0);
        obj.sprite(0xffff);
    }

    // ------------------------------------------------------------------ stage 4

    /** Stage 4, $12566: level start; callback $12586 started. */
    static void stage4Start(GameMemory m) {
        m.write8(0x12586 + 0x71, 0);
        m.cameraLimits.minPx(0x10);
        startCallback(m, 0x12586, 0, 1);
    }

    /**
     * $131C6: a particle near the water line $10A5E. Above it (+$3C more than 8 lines over):
     * once (+$42), sound $51. Within 4 lines: a splash (frames $1328A, +$40 = -4, speeds
     * cleared, sound $43); otherwise +$40 = 0. Then the motion $146E2, no callback.
     */
    static void stage4Surface(GameMemory m, int particle) {
        int depth = (short) (m.read16(0x10a5e) - m.read16(particle + 0x3c) + 8);
        if (depth < 0) {
            if (m.read8(particle + 0x42) == 0) {
                m.write8(particle + 0x42, 0xff);
                playSoundAt(m, particle, 0x51, 0x64, 0);
            }
            return;
        }
        if ((short) (depth - 4) > 0) {
            m.write16(particle + 0x40, 0);
        } else {
            m.write16(particle + 0xc, m.read16(0x1328a));
            m.write32(particle + 6, 0x1328c);
            m.write16(particle + 0xa, 1);
            m.write16(particle + 0x40, 0xfffc);
            for (int f = 0x18; f <= 0x24; f += 4) {
                m.write32(particle + f, 0);
            }
            playSoundAt(m, particle, 0x43, 0, 0);
        }
        m.write32(particle + 0x14, 0x146e2);
        m.write32(particle + 2, 0);
    }

    /** $14F7E / $14F80: a sound at the particle's position (+$38 / +$3C). */
    private static void playSoundAt(GameMemory m, int particle, int sound, int period, int volume) {
        Sound.at(m, sound, period, volume, true, m.read16(particle + 0x38), m.read16(particle + 0x3c));
    }

    /** $1258C: the current's sound ($44 up / $47 down, by $10A5C), at most every 3 calls. */
    private static void stage4Current(GameMemory m, int entryEnd) {
        int wait = 0x125f7;
        m.write16(entryEnd - 0x10, 0);
        if ((byte) m.read8(wait) > 0) {
            m.write8(wait, m.read8(wait) - 1);
        }
        int current = (byte) m.read8(0x10a5c);
        // the driver's channel already playing one of them: mark -2 = up, below = down
        int channel = m.read32(0x108ea) + 0x7ba, chip = 0xdff098;
        for (int i = 0; i < 4; i++) {
            channel += 0xe;
            chip += 0x10;
            int mark = (short) m.read16(channel);
            if (mark <= -2) {
                if (current != 0 && current < 0 == (mark == -2)) {
                    return;
                }
                m.write16(channel + 0xa, 0);
                m.write16(channel, 0);
                m.write16(chip, 0);
                break;
            }
        }
        if (current != 0 && (byte) m.read8(wait) <= 0) {
            m.write8(wait, 3);
            Sound.play(m, current > 0 ? 0x47 : 0x44, 0, m.bubba);
        }
    }

    /** The offset in the map $10888 of the cell under the object (as the original computes it: mulu, then a word add). */
    private static int cellOffset(GameMemory m, Actor obj) {
        int row = ((short) obj.py() >> 4) & 0xffff;
        int product = row * m.read16(0x10a48); // mulu.w
        int column = (((short) obj.px() >> 4) * 2) & 0xffff;
        return sw(product, product + column);
    }

    /**
     * $12614: unless already set, +$6C of the object = $FF when the map cell under its
     * position has one of the attribute bits $31 (tables $10888 / $10890, as the game reads them).
     */
    static void stage4UnderBlock(GameMemory m, Actor obj) {
        if (obj.mark6c() != 0) {
            return;
        }
        int cell = cellOffset(m, obj);
        int block = m.read16(m.read32(0x10888) + cell);
        int attributes = 0x31 & m.read16(m.read32(0x10890) + sw(cell, block));
        obj.mark6c(attributes != 0 ? 0xff : 0);
    }

    // ------------------------------------------------------------------ stage 5

    /** $129EE: callback (every frame): the special sequences ($12D52 set), or the blocks restored ($12D57). */
    private static void stage5Callback(GameMemory m, int entryEnd) {
        m.write16(entryEnd - 0x16, 1);
        m.write16(entryEnd - 0x10, 0);
        if (m.read8(0x12d52) != 0) {
            stage5Sequence(m);
        } else if (m.read8(0x12d57) != 0) {
            m.write8(0x12d57, 0);
            stage5Blocks(m);
        }
    }

    /** Stage 5, $12386: level start; callback $129EE started. */
    static void stage5Start(GameMemory m) {
        if (m.read8(0x10a43) != 0) {
            stage5SecondPart(m);
        }
        stage5Water(m);
        startCallback(m, 0x129ee, 0, 1);
    }

    /** Stage 5, $16D2E: 14 block graphics copied, 2 blocks solid. */
    static void stage5SecondPart(GameMemory m) {
        blockCopy(m, 0x13380, 0x3300, 0x100e);
        setSolid(m, m.read16(0x10f2a));
        setSolid(m, m.read16(0x10f2a + 0xe));
    }

    /** Stage 5, $137F8: the water level ($10A62) saved and cleared. */
    static void stage5Water(GameMemory m) {
        int level = 0x10a62;
        m.write16(level + 0x22f6, m.read16(level));
        m.write16(level, 0);
        m.write32(level + 0x22f8, m.read32(0x1089c));
        m.write32(level - 0x1c6, 0);
    }

    /** Stage 5, $129A2: graphics pointers of 16 + 4 * 8 blocks from the list $1290C. */
    static void stage5Blocks(GameMemory m) {
        int table = m.read32(0x10890);
        int graphics = m.read32(0x1088c);
        int list = 0x1290c;
        int dst = table + 2 + m.read16(0x10e4c);
        for (int i = 0; i < 16; i++) {
            m.write32(dst, graphics + (m.read16(list) << 7));
            list += 2;
            dst += 4;
        }
        for (int k = 0; k < 4; k++) {
            dst = table + 2 + m.read16(0x10e4e + 2 * k);
            for (int i = 0; i < 8; i++) {
                int gfx = graphics + (m.read16(list) << 7);
                list += 2;
                m.write32(dst, gfx);
                m.write32(dst + 4, gfx);
                dst += 8;
            }
        }
    }

    /** Stage 5, $123AA: respawn: the work bytes, the block pointers, the palette, the check. */
    static void stage5Respawn(GameMemory m) {
        m.cameraLimits.minX(m.read32(0x1114a));
        m.cameraLimits.maxX(m.read32(0x1114e));
        int base = 0x10a66;
        m.write8(base, 0);
        m.write8(base + 0x22ec, 0);
        m.write8(base + 0x22ef, 0);
        m.write8(base + 0x22ee, 0);
        m.write8(base + 0x22ed, 0);
        m.write8(base + 0x22f1, 0);
        m.write32(base + 0x22f8, 0);
        stage5Blocks(m);
        int colours = m.read32(0x1113e);
        m.write16(colours + 8, 0x704);
        m.write16(colours + 0xa, 0x806);
        m.write16(colours + 0x10, 0x900);
        m.write16(colours + 0x16, 0xa60);
        checkCode(m, 0x16df2, 0xb043dda2);
        // 0x1380E
        m.write16(0x10a60, 0x40);
        m.write16(0x10a62, m.read16(0x12d58));
        m.write32(0x10a62 - 0x1c6, m.read32(0x12d5a));
    }

    /**
     * Blitter copy A -> D of block graphics (BLTCON $09F00000, masks $FFFFFFFF, modulos 0):
     * source = graphics + {@code src}, destination {@code back} bytes before. The custom chip
     * writes have no effect in this memory: the copy is kept as slot redirections for the
     * renderer ({@link GameMemory#blockGfx}), like the block animations.
     */
    private static void blockCopy(GameMemory m, int src, int back, int bltsize) {
        int from = m.read32(0x1088c) + src;
        BlockAnims.blit(m, from, from - back, bltsize);
    }

    // ------------------------------------------------------------------ stage 5 sequences

    /** The sequence running (script, 0 = none), its delay (byte), the last one chosen, the wait before it again. */
    private static final int SEQUENCE = 0x12ba0, SEQUENCE_DELAY = 0x12ba4, CHOSEN = 0x12b16, WAIT = 0x12b1a;

    /**
     * Stage 5, $12A0E: scripted block animations: the end sequence ($12D52 &gt; 0), three timed
     * ones ($12D55 / $12D53 / $12D54: frames left, negative = stop once done), else one chosen
     * by Bubba's x ($12B04 limits, $12B0E steps from $12BB0) repeated after a random wait.
     */
    private static void stage5Sequence(GameMemory m) {
        if ((byte) m.read8(0x12d52) > 0) {
            m.write32(0x10a60, 0);
            m.write16(0x10a64, 0);
            m.write8(0x12d52, 0xff);
            m.write32(CHOSEN, 0);
            startSequence(m, 0x12bfe);
            return;
        }
        int first = (byte) m.read8(0x12d55);
        if (first < 0) {
            if (!sequenceRuns(m)) {
                m.write8(0x12d52, 0);
            }
            return;
        }
        if (first > 0 && timedSequence(m, 0x12d55, 0x12cc4)) {
            return;
        }
        int second = (byte) m.read8(0x12d53);
        if (second < 0) {
            if (sequenceRuns(m)) {
                return;
            }
            m.write8(0x12d53, 0);
        } else if (second > 0) {
            if ((byte) m.read8(0x12d54) < 0) {
                if (sequenceRuns(m)) {
                    return;
                }
                m.write8(0x12d54, 0);
            } else if (timedSequence(m, 0x12d53, 0x12c4e)) {
                return;
            }
        }
        int third = (byte) m.read8(0x12d54);
        if (third < 0) {
            if (sequenceRuns(m)) {
                return;
            }
            m.write8(0x12d54, 0);
        } else if (third > 0 && timedSequence(m, 0x12d54, 0x12c32)) {
            return;
        }
        if (sequenceRuns(m)) {
            return;
        }
        int script = 0x12bb0;
        for (int i = 0; (short) m.bubba.px() > (short) m.read16(0x12b04 + 2 * i); i++) {
            script += (short) m.read16(0x12b0e + 2 * i);
        }
        if (script != m.read32(CHOSEN)) {
            m.write32(CHOSEN, script);
            startSequence(m, script);
            return;
        }
        int wait = (short) (m.read16(WAIT) - 1);
        m.write16(WAIT, wait);
        if (wait <= 0) {
            startSequence(m, script - 0xa);
        }
    }

    /** One step of the sequence running; false when there is none. */
    private static boolean sequenceRuns(GameMemory m) {
        if (m.read32(SEQUENCE) == 0) {
            return false;
        }
        runSequence(m);
        return true;
    }

    /** Counts down the byte {@code timer}; at 0 it becomes $FF and the sequence starts (true). */
    private static boolean timedSequence(GameMemory m, int timer, int script) {
        int left = (byte) (m.read8(timer) - 1);
        m.write8(timer, left);
        if (left > 0) {
            return false;
        }
        m.write8(timer, 0xff);
        m.write32(CHOSEN, 0);
        startSequence(m, script);
        return true;
    }

    /** $12B1C: starts the sequence (delay = its second byte), draws the random wait, first step. */
    private static void startSequence(GameMemory m, int script) {
        m.write32(SEQUENCE, script);
        m.write8(SEQUENCE_DELAY, m.read8(script + 1));
        random(m);
        m.write16(WAIT, (m.read32(RND) & 0x3f) + 0x28);
        runSequence(m);
    }

    /** $12B48: one step of the script: (count, delay, then count+1 pairs graphics / block). */
    private static void runSequence(GameMemory m) {
        int p = m.read32(SEQUENCE);
        while (true) {
            int count = (byte) m.read8(p);
            if (count < 0) { // the end
                m.write16(SEQUENCE_DELAY, 0);
                m.write32(SEQUENCE, 0);
                return;
            }
            p += 2;
            for (int i = 0; i <= count; i++) {
                int graphics = m.read32(0x1088c) + 2 * m.read16(p);
                int block = m.read16(0x10b20 + (short) m.read16(p + 2));
                m.write32(m.read32(0x10890) + 2 + block, graphics);
                p += 4;
            }
            int delay = (byte) (m.read8(SEQUENCE_DELAY) - 1);
            m.write8(SEQUENCE_DELAY, delay);
            if (delay > 0) {
                return; // the same step again
            }
            m.write8(SEQUENCE_DELAY, m.read8(p + 1));
            m.write32(SEQUENCE, p);
            if (delay == 0) {
                return;
            }
        }
    }
}
