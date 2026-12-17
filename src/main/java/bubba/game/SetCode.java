package bubba.game;

import bubba.world.Actor;
import bubba.world.BlockAnimation;
import bubba.world.ObjectList;
import bubba.world.Particle;
import bubba.world.Stage5;

import static bubba.game.Regs.*;

import bubba.cpu.GameMemory;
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
                r.block(0x11ce0, (m, a) -> stage1Lights(m, a));
                r.particle(0x12f86, SetCode::particleEnd);
            }
            case "5" -> {
                r.start(0x12612, SetCode::stage2Start);
                r.start(0x1258c, SetCode::stage2MapHalf);
                r.block(0x12c18, SetCode::stage2Callback);
                r.block(0x12c12, (m, a) -> {
                    a.timer(1);
                    stage2Callback(m, a);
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
                r.block(0x12d26, (m, a) -> stage3Lava(m, a));
                r.script(0x15836, SetCode::scriptAfterCheck);
                r.action(0x1430e, SetCode::stage3NearB7);
                r.action(0x144ae, (m, o) -> o.varLong(o.vy()));
                r.action(0x1457e, SetCode::stage3Timer);
                r.action(0x137d0, (m, o) -> { // at the point $11142 / $11146 (y: top of the screen)
                    o.px(m.contacts.cameraPx() + 0x90);
                    o.py(m.contacts.cameraPy());
                });
                r.action(0x13616, SetCode::stage3RandomJump);
                r.action(0x13a7a, (m, o) -> m.stage3.flip(~m.stage3.flip()));
                r.action(0x15816, (m, o) -> stage3ClearHits(m));
                r.action(0x156de, SetCode::stage3RandomSpeed);
                r.action(0x15454, (m, o) -> m.script.object(2, o.address));
                r.action(0x12ea8, (m, o) -> { // Bubba held by the demo joystick for a frame
                    m.heroState.scriptJoystick(0);
                    m.heroState.scriptTime(1);
                });
                r.script(0x14218, (c, o, next) -> stage3Aim(c.ram, o));
                r.action(0x142aa, (m, o) -> stixOn(m, o, true));
            }
            case "4" -> {
                r.start(0x12566, SetCode::stage4Start);
                r.start(0x12540, m -> {
                    m.script.clock(0x03060700);
                    checkCode(m, 0x14720, 0xb043b4fc);
                });
                r.block(0x12586, (m, a) -> {
                    a.timer(1);
                    stage4Current(m, a);
                });
                r.particle(0x1323a, (m, p) -> {
                    p.callback(0);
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
                r.block(0x129ee, (m, a) -> stage5Callback(m, a));
                r.particle(0x12622, (m, p) -> m.stage5.spark(0));
                r.action(0x12fcc, (m, o) -> {
                    m.contacts.guard(o.address);
                    m.contacts.guardActive(0xff);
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

    // ------------------------------------------------------------------ callbacks

    /**
     * Start of the block animation of the callback {@code routine} (frames $10B1A, source =
     * -routine, size 0, step 0), its first call after {@code delay} frames.
     */
    private static void startCallback(GameMemory m, int routine, int dest, int delay) {
        BlockAnims.start(m, 0x10b1a, 0, -routine, dest, 0).timer(delay);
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
        return m.read32(m.contacts.protection() + 0x4098) == 0x38891291 ? next : next - 1;
    }

    // ------------------------------------------------------------------ stage 1

    /** One step of the game's generator at $10894 as four words (movem.w / eor / ror / add). */
    private static void randomWords(GameMemory m) {
        int d2 = m.random.word(0), d3 = m.random.word(1), d4 = m.random.word(2), d5 = m.random.word(3);
        d3 ^= d2;
        d4 ^= d3;
        d5 ^= d4;
        d5 = ((d5 >>> 1) | (d5 << 15)) & 0xffff;
        d2 ^= d5;
        d4 = (d4 + d2) & 0xffff;
        m.random.word(0, d2);
        m.random.word(1, d3);
        m.random.word(2, d4);
        m.random.word(3, d5);
    }

    /** Stage 1: the frame lists of the lights, and the size of each when there are 16. */
    private static final int LIGHT_FRAMES = 0x13a4e, LIGHT_LIST = 0x40;
    /** Stage 1: the 16 lights' blocks (offsets in the graphics). */
    private static final int LIGHT_BLOCKS = 0x12362;

    /**
     * Stage 1, $11CE0: callback of the block animation a. Each call builds new frame lists, in
     * turn one random pattern for all or 16 different ones, and starts 16 one-block animations
     * (frames from slot 512+).
     */
    static void stage1Lights(GameMemory m, BlockAnimation a) {
        a.restart();
        int flip = ~m.stage1.lightsApart() & 0xff;
        m.stage1.lightsApart(flip);
        boolean together = (flip & 0x80) == 0;
        if (together) {
            a.timer(lightsTogether(m));
            ObjectLoop.effect(m, m.bubba, 0x8c);
        } else {
            int first = m.random.byteAt(0) + 0x100;
            a.timer(first);
            lightsApart(m, (short) (first - 8));
        }
        // $11DEE: the 16 animations
        int graphics = m.map.graphics();
        for (int i = 0; i < 16; i++) {
            int source = graphics + 0x10000 + i * 0x180;
            int dest = graphics + m.read16(LIGHT_BLOCKS + 2 * i);
            BlockAnimation light = BlockAnims.start(m, LIGHT_FRAMES + (together ? 0 : i * LIGHT_LIST), 0x80,
                    source, dest, 0);
            if (together) {
                light.timer((i >>> 2) + 1);
            }
        }
    }

    /**
     * One random frame list for the 16 lights: rows of the frames 0, 1, 2 shorter and shorter,
     * then the same backwards. Returns its length (frames).
     */
    private static int lightsTogether(GameMemory m) {
        randomWords(m);
        int rnd = 0;
        int row = 3 - (m.random.byteAt(rnd++) & 1); // rows left
        int perRow = (m.random.byteAt(rnd++) & 1) + 1; // repetitions of the 3 frames, less 1
        int total = 0;
        int duration = 4;
        int out = LIGHT_FRAMES;
        int lastRow = 0;
        for (; row >= 0; row--) {
            int count = perRow;
            if (row == 0) {
                perRow = m.random.byteAt(rnd++) & 3;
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
            int rnd = 0;
            int left = length;
            int out = LIGHT_FRAMES + block * LIGHT_LIST;
            m.write8(out++, 0);
            for (int i = 0; i < 7; i++) {
                int duration = (m.random.byteAt(rnd++) & 0x7f) + 8;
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
        if (m.level.sectionHigh() != 0) {
            stage1SecondPart(m);
        }
        m.status.countdown(0x19);
        m.stage1.lightsApart(0);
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
        int table = m.map.blocks();
        m.write16(table + offset, m.read16(table + offset) | 2);
    }

    // ------------------------------------------------------------------ stage 2

    /**
     * Stage 2, $12C18: callback. When $10AD9 is set: the other half of the map ($10A42
     * inverted, $1258C), the byte $12C57 (cleared by $1258C) kept, the objects reloaded.
     */
    static void stage2Callback(GameMemory m, BlockAnimation a) {
        a.restart();
        if (m.script.switched() == 0) {
            return;
        }
        m.script.switched(0);
        m.script.choice(0);
        m.level.section(~m.level.section());
        int kept = m.stage2.chosen();
        stage2MapHalf(m);
        m.stage2.chosen(kept);
        m.contacts.reload(0);
        Respawn.loadObjects(m);
    }

    /**
     * Stage 2, $1258C: the map half chosen by $10A42 ($10888 = $10B0C or $10B10), the sound
     * filter (when the music is on), then the copy protection check.
     */
    static void stage2MapHalf(GameMemory m) {
        m.stage2.clearPart();
        m.levelEnd.musicFade(0);
        boolean second = (short) m.level.section() >= 0;
        int filter = second ? 2 : 0;
        int period = second ? 0x100 : 0x80;
        if ((m.screen.music() & 0x80) != 0) {
            m.levelEnd.musicPeriod(period);
            m.write8(0xbfe001, m.read8(0xbfe001) & 0xfd); // CIA: audio filter
            m.write8(0xbfe001, m.read8(0xbfe001) | filter);
        }
        m.map.cells(second ? m.clock.secondMap() : m.clock.firstMap());
        checkCode(m, 0x15f40, 0xb043cf1c);
    }

    /** Stage 2, $12612: level start; callback $12C12 started (destination the map + $2148). */
    static void stage2Start(GameMemory m) {
        if (m.levelEnd.again() == 0) {
            m.stage2.allDoors(0xffffffff);
            m.stage2.carriedTo(0);
            m.stage2.thrown(0);
            m.stage2.oneInThree(0);
            m.stage2.kept(0);
            m.stage2.arrivals(0);
            m.stage2.vanished(0);
        }
        m.cameraLimits.maxY(m.cameraLimits.maxY() - 0x1e00000);
        m.camera.bubbaMaxY(m.camera.bubbaMaxY() - 0x1e00000);
        int map = m.map.cells();
        m.clock.firstMap(map);
        m.clock.secondMap(map + 0x2148);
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
        m.stage3.shakes(0);
        m.stage3.shaking(0);
        for (int i = 0x0e; i < 0x14; i++) { // the fields from flip to liftReady
            m.stage3.byteAt(i, 0);
        }
        checkCode(m, 0x15836, 0xb043c7e6);
    }

    /** Stage 1, $12F86: a particle of the effect $8E at the end of its motion: other animation, stopped. */
    private static void particleEnd(GameMemory m, Particle particle) {
        if (particle.motionTimer() == 1) {
            particle.animationLoops(m.read16(0x12fb4));
            particle.animation(0x12fb6);
            particle.animationTimer(1);
            particle.motionTimer(0xfff8);
            particle.motion(0x13e58);
            particle.callback(0);
        }
    }

    /** Stage 3, $11376: level start; callback $12D26 started. */
    static void stage3LevelStart(GameMemory m) {
        m.status.countdown(0x19);
        m.cameraLimits.minPx(0x10);
        startCallback(m, 0x12d26, 0, 1);
    }

    /** Stage 3: the shaking's table ($28 bytes, offsets and sound ramps). */
    private static final int SHAKES = 0x12e48;

    /**
     * $12D26: callback (every frame): the graphics of the 3 lava blocks follow the object
     * $10AEA's y; while $12E94 is set, the screen shakes and the rumble's period and volume
     * go up or down by the tables.
     */
    private static void stage3Lava(GameMemory m, BlockAnimation a) {
        a.timer(1);
        a.restart();
        int level = m.script.object(0);
        if (level != 0) {
            lavaBlocks(m, m.actor(level).py() & 7);
        }
        int shaking = (byte) m.stage3.shaking();
        if (shaking != 0) {
            shakeScreen(m, shaking - 1);
        }
        if (m.stage3.rumble() != 0) {
            rumble(m, shaking);
        }
    }

    /** The graphics of the 3 lava blocks $10DD0, {@code line} lines down. */
    private static void lavaBlocks(GameMemory m, int line) {
        int graphics = m.map.graphics() + 0xdd80 + (line << 7);
        int table = m.map.blocks() + 2 + (short) (m.level.blockPhase() & 0xfffc);
        m.write32(table + m.read16(0x10dd2), graphics);
        m.write32(table + m.read16(0x10dd0), graphics + 0x400);
        m.write32(table + m.read16(0x10dd4), graphics + 0x800);
    }

    /** The next offset of the shaking n: x by its table, y one line every other frame. */
    private static void shakeScreen(GameMemory m, int n) {
        int first = m.read16(SHAKES + 2 * n), length = m.read16(SHAKES + 2 * n + 2) - first;
        int step = m.stage3.shakeStep();
        m.cameraLimits.shakeX(m.read8(SHAKES + (short) first + (short) step));
        m.stage3.shakeStep((short) (step + 1) >= (short) length ? 0 : step + 1);
        int side = ~m.stage3.shakeSide() & 0xffff;
        m.stage3.shakeSide(side);
        int y = (side & 0x8000) != 0 ? 1 : 0;
        m.cameraLimits.shakeY(y);
        m.cameraLimits.bubbaY(-y);
        m.heroPicture.frameHigh(0xff);
    }

    /**
     * The sound channel of the driver playing the rumble (records of $E bytes at $108EA + $7C8,
     * mark $FFFE): its period and volume towards the limits of the shaking; without shaking
     * the volume goes down, then the sound ends.
     */
    private static void rumble(GameMemory m, int shaking) {
        int channel = m.levelEnd.soundDriver() + 0x7ba, chip = 0xdff096; // period $DFF0A6, volume $DFF0A8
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
                m.stage3.rumble(0);
            }
            return;
        }
        int ramps = SHAKES + 0x28 + 8 * (shaking - 1); // limit and step of the period, then the volume
        int period = ramp(m.stage3.rumble(), m.read16(ramps), m.read16(ramps + 2));
        m.stage3.rumble(period);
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
        int n = m.objects.count();
        for (int i = 0; i < n; i++) {
            Actor other = m.objects.get(i);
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
        obj.var1Byte((m.random.first() & 0xf) + 0x10);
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
        int r1 = m.random.first();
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
        for (ObjectList list : new ObjectList[]{m.bigObjects, m.objects}) {
            for (int i = 0, n = list.count(); i < n; i++) {
                list.get(i).kept(0);
            }
        }
    }

    /** $156DE: random speed: vx = (random & $1F) - $10, vy = random & $F. */
    static void stage3RandomSpeed(GameMemory m, Actor obj) {
        int r0 = random(m);
        int r1 = m.random.first();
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
        m.stage4.currentWait(0);
        m.cameraLimits.minPx(0x10);
        startCallback(m, 0x12586, 0, 1);
    }

    /**
     * $131C6: a particle near the water line $10A5E. Above it (+$3C more than 8 lines over):
     * once (+$42), sound $51. Within 4 lines: a splash (frames $1328A, +$40 = -4, speeds
     * cleared, sound $43); otherwise +$40 = 0. Then the motion $146E2, no callback.
     */
    static void stage4Surface(GameMemory m, Particle particle) {
        int depth = (short) (m.level.surfacePy() - particle.py() + 8);
        if (depth < 0) {
            if (particle.mark() == 0) {
                particle.mark(0xff);
                playSoundAt(m, particle, 0x51, 0x64, 0);
            }
            return;
        }
        if ((short) (depth - 4) > 0) {
            particle.motionTimer(0);
        } else {
            particle.animationLoops(m.read16(0x1328a));
            particle.animation(0x1328c);
            particle.animationTimer(1);
            particle.motionTimer(0xfffc);
            particle.vx(0);
            particle.vy(0);
            particle.ax(0);
            particle.ay(0);
            playSoundAt(m, particle, 0x43, 0, 0);
        }
        particle.motion(0x146e2);
        particle.callback(0);
    }

    /** $14F7E / $14F80: a sound at the particle's position (+$38 / +$3C). */
    private static void playSoundAt(GameMemory m, Particle particle, int sound, int period, int volume) {
        Sound.at(m, sound, period, volume, true, particle.px(), particle.py());
    }

    /** $1258C: the current's sound ($44 up / $47 down, by $10A5C), at most every 3 calls. */
    private static void stage4Current(GameMemory m, BlockAnimation a) {
        a.restart();
        if ((byte) m.stage4.currentWait() > 0) {
            m.stage4.currentWait(m.stage4.currentWait() - 1);
        }
        int current = (byte) m.level.waterMove();
        // the driver's channel already playing one of them: mark -2 = up, below = down
        int channel = m.levelEnd.soundDriver() + 0x7ba, chip = 0xdff098;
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
        if (current != 0 && (byte) m.stage4.currentWait() <= 0) {
            m.stage4.currentWait(3);
            Sound.play(m, current > 0 ? 0x47 : 0x44, 0, m.bubba);
        }
    }

    /** The offset in the map $10888 of the cell under the object (as the original computes it: mulu, then a word add). */
    private static int cellOffset(GameMemory m, Actor obj) {
        int row = ((short) obj.py() >> 4) & 0xffff;
        int product = row * m.level.rowBytes(); // mulu.w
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
        int block = m.read16(m.map.cells() + cell);
        int attributes = 0x31 & m.read16(m.map.blocks() + sw(cell, block));
        obj.mark6c(attributes != 0 ? 0xff : 0);
    }

    // ------------------------------------------------------------------ stage 5

    /** $129EE: callback (every frame): the special sequences ($12D52 set), or the blocks restored ($12D57). */
    private static void stage5Callback(GameMemory m, BlockAnimation a) {
        a.timer(1);
        a.restart();
        if (m.stage5.special() != 0) {
            stage5Sequence(m);
        } else if (m.stage5.restoreBlocks() != 0) {
            m.stage5.restoreBlocks(0);
            stage5Blocks(m);
        }
    }

    /** Stage 5, $12386: level start; callback $129EE started. */
    static void stage5Start(GameMemory m) {
        if (m.level.sectionLow() != 0) {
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
        m.stage5.keptBlockStep(m.level.blockStep());
        m.level.blockStep(0);
        m.stage5.keptSlideSpeed(m.slideSpeed.get());
        m.slideSpeed.set(0);
    }

    /** Stage 5, $129A2: graphics pointers of 16 + 4 * 8 blocks from the list $1290C. */
    static void stage5Blocks(GameMemory m) {
        int table = m.map.blocks();
        int graphics = m.map.graphics();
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
        m.cameraLimits.minX(m.contacts.minX());
        m.cameraLimits.maxX(m.contacts.maxX());
        m.level.checked(0);
        m.stage5.special(0);
        m.stage5.timer(Stage5.SEQUENCE_3, 0);
        m.stage5.timer(Stage5.SEQUENCE_2, 0);
        m.stage5.timer(Stage5.SEQUENCE_1, 0);
        m.stage5.restoreBlocks(0);
        m.stage5.spark(0);
        stage5Blocks(m);
        int colours = m.contacts.colours();
        m.write16(colours + 8, 0x704);
        m.write16(colours + 0xa, 0x806);
        m.write16(colours + 0x10, 0x900);
        m.write16(colours + 0x16, 0xa60);
        checkCode(m, 0x16df2, 0xb043dda2);
        // 0x1380E
        m.level.blockRange(0x40);
        m.level.blockStep(m.stage5.keptBlockStep());
        m.slideSpeed.set(m.stage5.keptSlideSpeed());
    }

    /**
     * Blitter copy A -> D of block graphics (BLTCON $09F00000, masks $FFFFFFFF, modulos 0):
     * source = graphics + {@code src}, destination {@code back} bytes before. The custom chip
     * writes have no effect in this memory: the copy is kept as slot redirections for the
     * renderer ({@link GameMemory#blockGfx}), like the block animations.
     */
    private static void blockCopy(GameMemory m, int src, int back, int bltsize) {
        int from = m.map.graphics() + src;
        BlockAnims.blit(m, from, from - back, bltsize);
    }

    // ------------------------------------------------------------------ stage 5 sequences

    /**
     * Stage 5, $12A0E: scripted block animations: the end sequence ($12D52 &gt; 0), three timed
     * ones ($12D55 / $12D53 / $12D54: frames left, negative = stop once done), else one chosen
     * by Bubba's x ($12B04 limits, $12B0E steps from $12BB0) repeated after a random wait.
     */
    private static void stage5Sequence(GameMemory m) {
        if ((byte) m.stage5.special() > 0) {
            m.level.blockFrames(0);
            m.level.blockPhase(0);
            m.stage5.special(0xff);
            m.sequenceChoice.chosen(0);
            startSequence(m, 0x12bfe);
            return;
        }
        int first = (byte) m.stage5.timer(Stage5.SEQUENCE_3);
        if (first < 0) {
            if (!sequenceRuns(m)) {
                m.stage5.special(0);
            }
            return;
        }
        if (first > 0 && timedSequence(m, Stage5.SEQUENCE_3, 0x12cc4)) {
            return;
        }
        int second = (byte) m.stage5.timer(Stage5.SEQUENCE_1);
        if (second < 0) {
            if (sequenceRuns(m)) {
                return;
            }
            m.stage5.timer(Stage5.SEQUENCE_1, 0);
        } else if (second > 0) {
            if ((byte) m.stage5.timer(Stage5.SEQUENCE_2) < 0) {
                if (sequenceRuns(m)) {
                    return;
                }
                m.stage5.timer(Stage5.SEQUENCE_2, 0);
            } else if (timedSequence(m, Stage5.SEQUENCE_1, 0x12c4e)) {
                return;
            }
        }
        int third = (byte) m.stage5.timer(Stage5.SEQUENCE_2);
        if (third < 0) {
            if (sequenceRuns(m)) {
                return;
            }
            m.stage5.timer(Stage5.SEQUENCE_2, 0);
        } else if (third > 0 && timedSequence(m, Stage5.SEQUENCE_2, 0x12c32)) {
            return;
        }
        if (sequenceRuns(m)) {
            return;
        }
        int script = 0x12bb0;
        for (int i = 0; (short) m.bubba.px() > (short) m.read16(0x12b04 + 2 * i); i++) {
            script += (short) m.read16(0x12b0e + 2 * i);
        }
        if (script != m.sequenceChoice.chosen()) {
            m.sequenceChoice.chosen(script);
            startSequence(m, script);
            return;
        }
        int wait = (short) (m.sequenceChoice.pause() - 1);
        m.sequenceChoice.pause(wait);
        if (wait <= 0) {
            startSequence(m, script - 0xa);
        }
    }

    /** One step of the sequence running; false when there is none. */
    private static boolean sequenceRuns(GameMemory m) {
        if (m.blockSequence.script() == 0) {
            return false;
        }
        runSequence(m);
        return true;
    }

    /** Counts down the timer of a sequence; at 0 it becomes $FF and the script starts (true). */
    private static boolean timedSequence(GameMemory m, int sequence, int script) {
        int left = (byte) (m.stage5.timer(sequence) - 1);
        m.stage5.timer(sequence, left);
        if (left > 0) {
            return false;
        }
        m.stage5.timer(sequence, 0xff);
        m.sequenceChoice.chosen(0);
        startSequence(m, script);
        return true;
    }

    /** $12B1C: starts the sequence (delay = its second byte), draws the random wait, first step. */
    private static void startSequence(GameMemory m, int script) {
        m.blockSequence.script(script);
        m.blockSequence.delay(m.read8(script + 1));
        random(m);
        m.sequenceChoice.pause((m.random.first() & 0x3f) + 0x28);
        runSequence(m);
    }

    /** $12B48: one step of the script: (count, delay, then count+1 pairs graphics / block). */
    private static void runSequence(GameMemory m) {
        int p = m.blockSequence.script();
        while (true) {
            int count = (byte) m.read8(p);
            if (count < 0) { // the end
                m.blockSequence.delayWord(0);
                m.blockSequence.script(0);
                return;
            }
            p += 2;
            for (int i = 0; i <= count; i++) {
                int graphics = m.map.graphics() + 2 * m.read16(p);
                int block = m.read16(0x10b20 + (short) m.read16(p + 2));
                m.write32(m.map.blocks() + 2 + block, graphics);
                p += 4;
            }
            int delay = (byte) (m.blockSequence.delay() - 1);
            m.blockSequence.delay(delay);
            if (delay > 0) {
                return; // the same step again
            }
            m.blockSequence.delay(m.read8(p + 1));
            m.blockSequence.script(p);
            if (delay == 0) {
                return;
            }
        }
    }
}
