package bubba.game;

import bubba.cpu.GameMemory;
import bubba.world.MapMove;
import bubba.world.MapParts;
import bubba.world.MapScroll;
import bubba.world.MapSplits;
import bubba.world.MapSprite;
import bubba.world.MapSpriteAnimation;
import bubba.world.MapTile;
import bubba.world.MapWork;

/**
 * The map before each stage (code 0x532 and its routines) as plain Java methods on the game
 * memory. {@code dev.MapCompare} runs the original code beside it and compares the memory.
 * <p>
 * Its state is in {@link MapWork}; the copper list ($6321C: $6327E, $63296, $632AE, $632EA...),
 * the pictures and the sprite data stay in the chip memory, where the display reads them.
 */
public final class MapPorts {

    private static final int CUSTOM = 0xdff000;

    private MapPorts() {
    }

    // ------------------------------------------------------------------ the map routine 0x532

    /** Joystick byte $8269 >= $40 (fire or second button): the map is left. */
    private static boolean pressed(GameMemory m) {
        return m.screen.joystick() >= 0x40;
    }

    /**
     * One frame of the map's two loops (0x95E, 0x9A4), split at the VBL wait 0x1AE0 like the
     * original: the part after the wait of the current frame, the loop test (joystick byte
     * $8269), then the part before the next wait. Returns false when 0x532 returns.
     * {@code state[0]}: 0 before the start, 1 first loop (no scroll), 2 second loop, 3 over;
     * {@code state[1]}: the loop's frame counter (the word the dbcc / dbra count down).
     */
    public static boolean frame(GameMemory m, int[] state) {
        switch (state[0]) {
            case 0 -> {
                state[1] = start(m);
                state[0] = 1;
                beforeVbl(m);
                return true;
            }
            case 1 -> {
                sprites(m);
                tiles(m);
                if (!pressed(m)) { // dbcc: the counter only runs down while fire is not pressed
                    int counter = (state[1] - 1) & 0xffff;
                    if (counter != 0xffff) {
                        state[1] = counter;
                        beforeVbl(m);
                        return true;
                    }
                }
                m.mapWork.bubba.timer(0);
                scrollTo(m, m.mapWork.scroll.stageTarget());
                m.mapWork.pictures.still(0);
                state[0] = 2;
                return secondLoop(m, state, m.screen.mapShort() == 0 ? 0x5dc : 0x64);
            }
            case 2 -> {
                scrollStep(m);
                sprites(m);
                tiles(m);
                int counter = (state[1] - 1) & 0xffff; // dbra
                if (counter == 0xffff) {
                    return end(m, state);
                }
                return secondLoop(m, state, counter);
            }
            default -> {
                return false;
            }
        }
    }

    /** 0x9A4: the loop test, then the part before the wait. */
    private static boolean secondLoop(GameMemory m, int[] state, int counter) {
        if (pressed(m)) {
            return end(m, state);
        }
        state[1] = counter;
        beforeVbl(m);
        return true;
    }

    private static void beforeVbl(GameMemory m) {
        objects(m);
        anims(m);
    }

    /** 0x9D0: sprite and bitplane DMA off, the interrupt off; 0x532 returns. */
    private static boolean end(GameMemory m, int[] state) {
        m.write16(CUSTOM + 0x96, 0x1a0);
        m.write16(CUSTOM + 0x9a, 0x10);
        state[0] = 3;
        return false;
    }

    /**
     * 0x532 up to its first frame (0x95E): copper list and screens, the three pictures unpacked,
     * the pointer table $4F2, the stage's entry of $2284 (scroll target $4F0, Bubba's start,
     * flipped arrow), the colour splits, the 69 lines of the lower part's copper list, the
     * sprites, the animated parts of the picture, the scroll start, the music flags. Returns
     * the first loop's frame count ($AD, $41 before stage 1).
     */
    static int start(GameMemory m) {
        m.write16(CUSTOM + 0x96, 0x1e0);
        m.write16(CUSTOM + 0x9a, 0xc010);
        setCopperList(m, 0x61f3c);
        setScreens(m, m.screen.screen2() + 0xb200);
        if (m.levelEnd.mapMusic() != 0 && m.screen.mapShort() == 0) {
            m.levelEnd.musicFade(0xff);
            m.levelEnd.musicStep(0xfc);
        }
        clearScreens(m);
        m.write16(0xdff180, 0);
        m.screen.mapMark(0);
        unpack(m, 0x46b7c, m.screen.screen1());
        unpack(m, 0x4891a, m.screen.screen2());
        unpack(m, 0x4b810, m.map.graphics());
        MapWork w = m.mapWork;
        int data = m.map.graphics();
        for (int i = 0; i < 16; i++) { // offsets -> pointers
            w.parts.part(i, m.read32(data + 4 * i) + data);
        }
        w.tileCount.set(0);
        w.spriteCount.set(0);
        for (int i = 0; i < 8; i++) { // sprite channel offsets in the sprite buffers
            w.channels.channel(i, i * 0x400);
        }
        int spriteBuffers = w.parts.part(MapParts.SPRITE_BUFFERS);
        for (int i = 0; i < 0x800; i++) {
            m.write32(spriteBuffers + 4 * i, 0);
        }
        w.lastPart.coloursSet(0);
        int stage = m.stage.get();
        int n = stage == 0 ? 5 : 8;
        m.write16(0x1682, n); // the height of 2 sprites of the table $1610
        m.write16(0x1682 + 0x14, n);
        int entry = 0x2284 + (short) (stage << 3);
        w.scroll.stageTarget(m.read16(entry));
        w.bubba.flags(0);
        w.bubba.x(m.read16(entry + 2));
        w.bubba.y(m.read16(entry + 4));
        if (m.read16(entry + 6) != 0) { // Bubba comes from the right: the arrow frames are mirrored
            w.bubba.left(0xff);
            int p = w.parts.part(MapParts.ARROW);
            for (int i = 0; i < 0xc00; i++, p += 2) { // bit-reversed bytes ($573A), swapped
                int left = m.read8(p), right = m.read8(p + 1);
                m.write8(p, m.read8(0x573a + right));
                m.write8(p + 1, m.read8(0x573a + left));
            }
        }
        w.pictures.lowerList(copperSplits(m));
        lowerCopper(m, w.pictures.lowerList());
        buildSprites(m);
        int list = w.splits.split(MapSplits.LIST);
        writePointer(m, list + 2, list + 0x70);
        list += 0x12;
        writePointer(m, list, w.sprite(LAST_SPRITE).control1() + 4);
        writePointer(m, list + 8, w.sprite(LAST_SPRITE).control2() + 4);
        list += 0x10;
        w.lastPart.copper(list);
        list += 0x10;
        for (int i = 0; i < 15; i++) { // sprite colours
            m.write16(list + 4 * i, m.read16(0x22ac + 2 * i));
        }
        for (int k = 0; k < 3; k++) {
            addTile(m, 0x1239 + k, k, 0x213c);
        }
        // two lists of 6-byte entries: script offset from a base, destination, first image
        addTiles(m, 0x207a, 0x1f9c, 0x16);
        addTiles(m, 0x218c, 0x2020, 0xf);
        int script = w.parts.part(MapParts.SCRIPTS);
        for (int i = 0; i < 12; i++, script += 0x67) {
            addTile(m, m.read16(0x222a + 2 * i), 0x54, script);
        }
        w.nextTile.set(w.tile(w.tileCount.get()).address);
        int image = divu(w.parts.part(MapParts.IMAGES_END) - w.parts.part(MapParts.IMAGES), 0x18);
        for (int i = 0; i < 15; i++, image += 2) { // in picture 1
            addTile(m, -(m.screen.screen1() + 0x8000 - w.pictures.picture1()), image, 0x2187);
        }
        scrollTo(m, 0);
        w.pictures.still(0xff);
        scrollStep(m);
        sprites(m);
        MapSprite sprite = w.sprite(SHOWN_SPRITE);
        int sprite1 = sprite.control1(), sprite2 = sprite.control2();
        int copper = w.splits.split(MapSplits.SPRITES);
        writePointer(m, copper + 2, sprite1 + 4);
        writePointer(m, copper + 0xa, sprite2 + 4);
        w.copperSprites.sprite1(sprite1);
        w.copperSprites.sprite2(sprite2);
        w.copperSprites.copper(copper + 0x12);
        w.bubba.timer(0x7fff);
        for (int k : new int[]{5, 6, 11, 12}) {
            w.spriteAnimation(k).running(0xff);
        }
        if (m.screen.mapShort() == 0) {
            // 0x90A: waits for $108E4 <= 0, loads map.np (0x6EF8) and starts it (0x1BADE, d0 = 5):
            // the music is played by the scene
            m.levelEnd.musicPeriod(0x100);
            m.levelEnd.mapMusic(0xff);
        }
        setCopperList(m, 0x6321c);
        m.write32(0x5a9e, 0x1aec); // the map's VBL interrupt: clears $826C
        m.write16(CUSTOM + 0x9a, 0xc010);
        m.write16(CUSTOM + 0x96, 0x83e0);
        return m.stage.get() == 0 ? 0x41 : 0xad;
    }

    /** The sprite shown through the copper list ($1934), and the last one ($1A30). */
    private static final int SHOWN_SPRITE = 5, LAST_SPRITE = 19;

    /** The animated parts of a list of {@code count} 6-byte entries at {@code entries}. */
    private static void addTiles(GameMemory m, int scriptBase, int entries, int count) {
        for (int i = 0; i < count; i++, entries += 6) {
            addTile(m, m.read16(entries + 2), m.read16(entries + 4), scriptBase + (short) m.read16(entries));
        }
    }

    /** A pointer written as two copper moves: low word at p, high word at p + 4. */
    private static void writePointer(GameMemory m, int p, int pointer) {
        m.write16(p, pointer);
        m.write16(p + 4, pointer >>> 16);
    }

    /** divu.w: quotient in the low word, remainder in the high word; unchanged on overflow. */
    private static int divu(int dividend, int divisor) {
        long q = Integer.toUnsignedLong(dividend) / divisor;
        if (q > 0xffff) {
            return dividend;
        }
        return (int) (Integer.toUnsignedLong(dividend) % divisor << 16 | q);
    }

    /**
     * 0x66E-0x768: the copper list of the lower part, from {@code list}: 69 lines from $93,
     * each a WAIT ($C1) and the moves $194-$196 / $408 / $62C, the extra moves of $2274 on lines
     * $9E-$B5, the colour changes of the list $17DE (targets saved in $1808), the colours of the
     * second picture's line ($8286 + $26); then the end (line $D8: BPLCON2, sprite colours $22AC,
     * line $10C: INTREQ) and the first picture's 7 colours into ($E66).
     */
    private static void lowerCopper(GameMemory m, int list) {
        int ptr = list;
        int target = 0, changes = 0x17de;
        int line = 0x93;
        for (int i = 0; i < 69; i++) {
            m.mapWork.lines.line(i, ptr - list); // offsets of the lines, for the scroll
            m.write8(ptr, line);
            m.write8(ptr + 1, 0xc1);
            m.write16(ptr + 2, 0xfffe);
            m.write16(ptr + 4, 0x194);
            m.write16(ptr + 6, 0x408);
            m.write16(ptr + 8, 0x196);
            m.write16(ptr + 10, 0x62c);
            ptr += 12;
            int colours = 2;
            if (line >= 0x9e && line < 0xb6) {
                colours = 6;
                m.write8(ptr, line);
                m.write8(ptr + 1, 0xfd);
                m.write16(ptr + 2, 0xfffe);
                ptr += 4;
                for (int k = 0; k < 4; k++) {
                    m.write32(ptr, m.read32(0x2274 + 4 * k));
                    ptr += 4;
                }
            }
            line = (line + 1) & 0xff;
            m.write8(ptr, line);
            m.write8(ptr + 1, 1);
            m.write16(ptr + 2, 0xfffe);
            ptr += 4;
            while (line == m.read16(changes)) { // entries: line, count, first register, values
                m.mapWork.colourTargets.target(target++, ptr);
                int count = m.read16(changes + 2);
                int reg = m.read16(changes + 4);
                changes += 6;
                for (int k = ((count - 1) & 0xffff) + 1; k > 0; k--) {
                    m.write16(ptr, reg);
                    m.write16(ptr + 2, m.read16(changes));
                    ptr += 4;
                    changes += 2;
                    reg = (reg + 2) & 0xffff;
                }
            }
            int src = m.screen.screen2() + 0x26;
            for (int k = 0; k < colours; k++) {
                m.write16(ptr, 0x194 + 2 * k);
                m.write16(ptr + 2, m.read16(src + 2 * k));
                ptr += 4;
            }
        }
        m.write16(ptr, 0xd801);
        m.write16(ptr + 2, 0xfffe);
        m.write32(ptr + 4, 0x01040024);
        ptr += 8;
        for (int k = 0; k < 15; k++) {
            m.write16(ptr, 0x1a2 + 2 * k);
            m.write16(ptr + 2, m.read16(0x22ac + 2 * k));
            ptr += 4;
        }
        m.write16(ptr, 0xffe1);
        m.write16(ptr + 2, 0xfffe);
        m.write16(ptr + 4, 0x0c01);
        m.write16(ptr + 6, 0xfffe);
        m.write16(ptr + 8, 0x9c);
        m.write16(ptr + 10, 0x8010);
        m.write32(ptr + 12, 0xfffffffe);
        int src = m.screen.screen1() + 0x14, dst = m.mapWork.splits.split(MapSplits.LOWER) + 0x1e;
        for (int k = 0; k < 7; k++) {
            m.write16(dst + 4 * k, m.read16(src + 2 * k));
        }
    }

    // ------------------------------------------------------------------ common routines

    /** $5D40: the two screen pointers $8456 / $845A (base, base + $1400). */
    static void setScreens(GameMemory m, int base) {
        m.write32(0x8456, base);
        m.write32(0x845a, base + 0x1400);
    }

    /** $7D40: COP1LC, kept in $7D4E. */
    static void setCopperList(GameMemory m, int list) {
        m.write32(0xdff080, list);
        m.write32(0x7d4e, list);
    }

    /** $796C: both screens cleared ($3480 longs each; pointers at $8282 / $8286). */
    static void clearScreens(GameMemory m) {
        int screen1 = m.screen.screen1(); // movem.l L_08282(pc): shown 2 bytes too low by the disassembler
        int screen2 = m.screen.screen2();
        for (int i = 0; i < 0x3480; i++) {
            m.write32(screen1 + 4 * i, 0);
            m.write32(screen2 + 4 * i, 0);
        }
    }

    /**
     * $368C: the generic unpacker, for RNC method 1 with the destination after the packed data
     * (the map's pictures), decoded by {@link bubba.extract.Rnc}. The original also keeps its
     * stack pointer in $3688.
     */
    private static void unpack(GameMemory m, int src, int dst) {
        int length = m.read32(src + 8);
        if (m.read32(src) != 0x524e4301 || length < 0 || Integer.compareUnsigned(dst, src + 18 + length) < 0) {
            throw new IllegalStateException(String.format("unpacker $368C: format %08X at $%X", m.read32(src), src));
        }
        byte[] packed = new byte[18 + length];
        for (int i = 0; i < packed.length; i++) {
            packed[i] = (byte) m.read8(src + i);
        }
        byte[] out = bubba.extract.Rnc.unpack1(packed, 0).data();
        for (int i = 0; i < out.length; i++) {
            m.write8(dst + i, out[i]);
        }
    }

    // ------------------------------------------------------------------ the map's routines

    /**
     * $C8E: the colour splits of the copper list from $632C8: the two pictures' headers
     * ($8282 / $8286: count, first line, then per split a line and 7 colours) and the fixed
     * splits of $D40 are merged by line; each split is a WAIT (line + $2B) and 7 colour moves
     * ($182 picture 1, $192 picture 2; a WAIT only once when both split on the same line).
     * Ends with the two bitmap pointers (after the headers) in $1B82 / $1B86 and returns the end
     * of the list.
     */
    static int copperSplits(GameMemory m) {
        int ptr = 0x632c8;
        int src1 = m.screen.screen1(), src2 = m.screen.screen2();
        int count1 = m.read16(src1), line1 = m.read16(src1 + 2);
        src1 += 4;
        int count2 = m.read16(src2), line2 = m.read16(src2 + 2);
        src2 += 4;
        int fixed = 0xd40, saved = 0;
        int lastLine = -1;                         // d7: the line of the last split
        while (true) {
            int fixedLine = (short) m.read16(fixed);
            if ((short) line1 > fixedLine && (short) line2 > fixedLine) { // a fixed split first
                m.write8(ptr, fixedLine + 0x2b);
                m.write8(ptr + 1, 1);
                m.write16(ptr + 2, 0xfffe);
                ptr += 4;
                m.mapWork.splits.split(saved++, ptr);
                int longs = m.read16(fixed + 2);
                fixed += 4;
                for (int k = 0; k < longs; k++) {
                    m.write32(ptr, m.read32(fixed));
                    ptr += 4;
                    fixed += 4;
                }
                continue;
            }
            if ((short) line1 > (short) line2) { // picture 2's split first
                lastLine = line2;
                ptr = splitWait(m, ptr, line2);
                ptr = splitColours(m, ptr, 0x192, src2);
                src2 += 14;
                count2 = (count2 - 1) & 0xffff;
                line2 = 0x3e8;
                if (count2 != 0) {
                    line2 = m.read16(src2);
                    src2 += 2;
                }
                continue;
            }
            if (line1 == line2 && (short) line1 >= 0x3e8) { // both lists over ($D04)
                m.mapWork.pictures.picture1(src1);
                m.mapWork.pictures.picture2(src2);
                return ptr;
            }
            lastLine = line1;
            ptr = splitWait(m, ptr, line1);
            ptr = splitColours(m, ptr, 0x182, src1);
            src1 += 14;
            count1 = (count1 - 1) & 0xffff;
            line1 = 0x3e8;
            if (count1 != 0) {
                line1 = m.read16(src1);
                src1 += 2;
            }
            if (line2 == lastLine) { // picture 2 splits on the same line: its colours too
                ptr = splitColours(m, ptr, 0x192, src2);
                src2 += 14;
                count2 = (count2 - 1) & 0xffff;
                line2 = 0x3e8;
                if (count2 != 0) {
                    line2 = m.read16(src2);
                    src2 += 2;
                }
            }
        }
    }

    /** $D04: a WAIT on the split's line + $2B. */
    private static int splitWait(GameMemory m, int ptr, int line) {
        m.write8(ptr, line + 0x2b);
        m.write8(ptr + 1, 0xdf);
        m.write16(ptr + 2, 0xfffe);
        return ptr + 4;
    }

    /** $D1C: 7 colour moves from register {@code reg} with the words of {@code src}. */
    private static int splitColours(GameMemory m, int ptr, int reg, int src) {
        for (int k = 0; k < 7; k++) {
            m.write16(ptr, reg + 2 * k);
            m.write16(ptr + 2, m.read16(src + 2 * k));
            ptr += 4;
        }
        return ptr;
    }

    /**
     * $13B8: the map's sprites (records $1610, or $176C from the 18th on except before stage
     * 4, which then has one sprite more): their place in the sprite buffers ($52E, per channel
     * offsets $14A0), the list $18CE and, for the animated ones, the records of $1818 (frames
     * from $50E); the still ones get their image copied. Then the 8 sprite pointers of the
     * copper list ($6323E).
     */
    static void buildSprites(GameMemory m) {
        MapWork w = m.mapWork;
        int animation = 0;
        int frames = w.parts.part(MapParts.SPRITE_FRAMES);
        int buffers = w.parts.part(MapParts.SPRITE_BUFFERS);
        int rec = 0x1610;
        int index = 0;
        w.spriteCount.set(0xffff);
        int counter = 0x17;
        do {
            if (counter == 6) {
                counter = 3;
                if (m.stage.get() != 3) {
                    counter = 2;
                    rec = 0x176c;
                    frames += 0x850;
                }
            }
            w.spriteCount.set(w.spriteCount.get() + 1);
            int channel = (short) m.read16(rec); // the channel's place in the buffers
            MapSprite sprite = w.sprite(index++);
            sprite.x(m.read16(rec + 2));
            sprite.y(m.read16(rec + 4));
            int height = m.read16(rec + 6);
            sprite.height(height);
            int flags = m.read32(rec + 8);
            sprite.flags(flags);
            rec += 12;
            boolean pair = (short) flags < 0;
            int start = buffers + (short) w.channels.channel(channel);
            sprite.control1(start);
            m.write32(start, 0);
            int data = start + 4;
            if (flags < 0) { // animated: a record of $1818, frames blitted later
                MapSpriteAnimation a = w.spriteAnimation(animation++);
                a.frames(frames);
                int frameSize = (pair ? height << 3 : height << 2) & 0xffff;
                a.frameSize(frameSize);
                int frameCount = m.read16(rec);
                a.running(0);
                a.steps(m.read16(rec + 2)); // steps of the script
                a.step(0);
                a.delay(1);
                a.script(m.read32(rec + 4));
                rec += 8;
                frames += (short) (frameSize * frameCount);
                data += (short) (height << 2);
            } else { // still: its image copied now
                data = copyLines(m, frames, data, height);
                frames += data - start - 4;
            }
            int size = data - start;
            w.channels.channel(channel, w.channels.channel(channel) + size);
            if (pair) { // the second sprite of the channel pair
                int second = buffers + (short) w.channels.channel(channel + 1);
                sprite.control2(second);
                m.write32(second, 0);
                w.channels.channel(channel + 1, w.channels.channel(channel + 1) + size);
                if (flags >= 0) {
                    frames += copyLines(m, frames, second + 4, height) - second - 4;
                }
            }
        } while (--counter >= 0);
        for (int i = 0; i < 8; i++) {
            writePointer(m, 0x6323e + 8 * i, buffers + 0x400 * i);
        }
    }

    /** {@code height} sprite lines (4 bytes each) copied; returns the end of the copy. */
    private static int copyLines(GameMemory m, int src, int dst, int height) {
        int lines = ((height - 1) & 0xffff) + 1;
        for (int k = 0; k < lines; k++) {
            m.write32(dst + 4 * k, m.read32(src + 4 * k));
        }
        return dst + 4 * lines;
    }

    /**
     * $14B0: a new animated part of the picture in the list $1B8E (at most $4A): destination
     * {@code dest} in picture 2 (dest < 0: -dest in picture 1, rows of $2A bytes), first image
     * {@code image}, script {@code script} (frame count, then frames). Returns it, null
     * when the list is full.
     */
    static MapTile addTile(GameMemory m, int dest, int image, int script) {
        MapWork w = m.mapWork;
        int count = w.tileCount.get();
        if ((short) count >= MapWork.TILES) {
            return null;
        }
        w.tileCount.set(count + 1);
        MapTile tile = w.tile(count);
        tile.image(image);
        boolean picture1 = dest < 0;
        tile.inPicture1(picture1 ? 0xff : 0);
        tile.target((picture1 ? -dest : dest) + (picture1 ? w.pictures.picture1() : w.pictures.picture2()));
        tile.frames(m.read8(script));
        tile.frame(0);
        tile.script(script + 1);
        tile.delay(1);
        return tile;
    }

    /**
     * $1282: the map's sprites (list $18CE: x, y, height, flags, control word pointers): for
     * the animated ones (flags < 0, records of 14 bytes at $1818), when the delay runs out, the
     * next frame is blitted into the sprite data (twice for a pair); then the control words
     * (VSTART/HSTART, VSTOP and the high bits) from the position relative to the scroll.
     */
    static void sprites(GameMemory m) {
        MapWork w = m.mapWork;
        int count = w.spriteCount.get();
        int animation = 0;
        int scroll = w.scroll.position();
        int originPicture2 = (short) ((scroll >>> 16) - 0x90);
        int originPicture1 = (short) (w.scroll.nearScroll() - 0x90);
        m.write32(CUSTOM + 0x40, 0x09f00000);
        m.write32(CUSTOM + 0x44, -1);
        m.write32(CUSTOM + 0x64, 0);
        for (int n = 0; n <= count; n++) {
            MapSprite sprite = w.sprite(n);
            int x = (short) sprite.x();
            int y = (short) sprite.y();
            int height = (short) sprite.height();
            int flags = sprite.flags();
            if (flags < 0) {
                MapSpriteAnimation a = w.spriteAnimation(animation++);
                if (a.running() != 0) {
                    int delay = (a.delay() - 1) & 0xff;
                    a.delay(delay);
                    if (delay == 0) { // next frame: (frame, delay) pairs of the script
                        int script = a.script();
                        int frameOffset = (short) (a.step() * 2);
                        a.delay(m.read8(script + frameOffset + 1));
                        int src = m.read8(script + frameOffset) * a.frameSize() + a.frames();
                        m.write32(CUSTOM + 0x50, src);
                        m.write32(CUSTOM + 0x54, sprite.control1() + 4);
                        int blitSize = (height << 7) + 1;
                        m.write16(CUSTOM + 0x58, blitSize);
                        if ((short) flags < 0) { // the pair's second sprite: A goes on
                            m.write32(CUSTOM + 0x54, sprite.control2() + 4);
                            m.write16(CUSTOM + 0x58, blitSize);
                        }
                        a.step(a.step() + 1);
                        if ((byte) a.steps() <= (byte) a.step()) {
                            if ((flags >>> 16 & 0xff) == 0) { // played once
                                a.running(0);
                            } else {
                                a.step(0);
                            }
                        }
                    }
                }
            }
            int origin = (byte) flags < 0 ? originPicture1 : originPicture2;
            x = Math.max(0, Math.min(0x1c0, (short) (x - origin)));
            y = Math.max(0, (short) (y + 0x2c));
            int end = y + height;
            int word1 = (y & 0xff) << 8 | (x >> 1 & 0xff);
            // VSTOP, then attach (flags bit 15), VSTART bit 8, VSTOP bit 8, HSTART bit 0
            int word2 = (end & 0xff) << 8 | (flags >> 15 & 1) << 7 | (y >> 8 & 1) << 2 | (end >> 8 & 1) << 1 | x & 1;
            writeControl(m, sprite.control1(), word1, word2);
            if ((flags << 1 & 0x8000) != 0) {
                writeControl(m, sprite.control2(), word1, word2);
            }
        }
    }

    private static void writeControl(GameMemory m, int sprite, int word1, int word2) {
        m.write16(sprite, word1);
        m.write16(sprite + 2, word2);
    }

    /**
     * $14F2: the animated parts of the picture (list $1B8E, 14 bytes each: delay, frames,
     * frame, playfield, first image, destination, script): at the end of the delay, the next
     * image (24 bytes of $4FA) is written one byte per line into its playfield (rows of $40 or
     * $2A bytes).
     */
    static void tiles(GameMemory m) {
        int count = m.mapWork.tileCount.get();
        for (int n = 0; n < count; n++) {
            MapTile tile = m.mapWork.tile(n);
            int delay = (tile.delay() - 1) & 0xff;
            tile.delay(delay);
            if (delay != 0) {
                continue;
            }
            int frame = tile.frame();
            tile.frame(frame + 1);
            if (tile.frames() == tile.frame()) {
                tile.frame(0);
            }
            int script = tile.script(); // (image, delay) pairs
            tile.delay(m.read8(script + 2 * frame + 1));
            int image = (m.read8(script + 2 * frame) + tile.image()) & 0xffff;
            int dest = tile.target();
            int imageData = m.mapWork.parts.part(MapParts.IMAGES) + (short) (image * 24);
            int row = tile.inPicture1() == 0 ? 0x40 : 0x2a;
            for (int k = 0; k < 24; k++) {
                m.write8(dest + k * row, m.read8(imageData + k));
            }
        }
    }

    /** $E76: the map's objects ($18D0): $E8A, $103A, $105C, then $1176. */
    static void objects(GameMemory m) {
        cycle(m);
        copperSprites(m);
        bubba(m);
        lastStage(m);
    }

    /**
     * $E8A: every $50 frames ($F42), the two groups of objects swap ($F44 rotated): their
     * columns are restarted through {@link #newAnim}, their animation records ($1818 / $1826)
     * re-armed, and 6 longs of sprite pointers ($100A / $1022) copied to the first split. While the
     * current group's record is idle, its 1 or 4 columns are cleared.
     */
    static void cycle(GameMemory m) {
        MapWork w = m.mapWork;
        int timer = (short) w.cycle.timer() - 1;
        w.cycle.timer(timer);
        if (timer <= 0) {
            w.cycle.timer(0x50);
            int groups = w.cycle.groups();
            groups = ((groups << 1) | (groups >>> 15)) & 0xffff; // rol.w
            w.cycle.groups(groups);
            int group, records, table, pointers, columns;
            if ((short) groups < 0) {
                w.cycle.timer(0xdc);
                w.sprite(1).position(0xfffffff0); // 4 times in the original, the same sprite
                group = 0;
                records = 0;
                table = 0xf4e;
                pointers = 0x100a;
                columns = 1;
            } else {
                w.sprite(0).position(0xfffffff0);
                group = 1;
                records = 1;
                table = 0xfe8;
                pointers = 0x1022;
                columns = 4;
            }
            w.cycle.group(w.sprite(group).address);
            w.cycle.records(w.spriteAnimation(records).address);
            int x = m.read16(table);
            int y = m.read16(table + 2);
            int script = table + 4;
            for (int k = 0; k < columns; k++) {
                newAnim(m, x + 0x10 * k, y, w.sprite(group + k), script);
            }
            for (int k = 0; k < columns; k++) {
                MapSpriteAnimation a = w.spriteAnimation(records + k);
                a.running(0xff);
                a.step(0);
                a.delay(1);
            }
            int dst = w.splits.split(0);
            for (int k = 0; k < 6; k++) {
                m.write32(dst + 4 * k, m.read32(pointers + 4 * k));
            }
        }
        if (w.spriteAnimationAt(w.cycle.records()).running() == 0) {
            int column = w.cycle.group();
            int clearCount = (short) w.cycle.groups() < 0 ? 1 : 4;
            for (int k = 0; k < clearCount; k++) {
                w.spriteAt(column + MapSprite.SIZE * k).position(0);
            }
        }
    }

    /** $103A: two sprite control words copied into the copper list (pointers at $1050). */
    static void copperSprites(GameMemory m) {
        int sprite1 = m.mapWork.copperSprites.sprite1();
        int sprite2 = m.mapWork.copperSprites.sprite2();
        int copper = m.mapWork.copperSprites.copper();
        m.write16(copper, m.read16(sprite1));
        m.write16(copper + 4, m.read16(sprite1 + 2));
        m.write16(copper + 8, m.read16(sprite2));
        m.write16(copper + 0xc, m.read16(sprite2 + 2));
    }

    /**
     * $105C: Bubba on the map (sprites 13-16). Once the scroll has stopped, his 4
     * sprite animations (7-10) start (table $10DC, $24 frames), then he keeps walking
     * (table $10E2, or $112C when he comes from the right: columns from x + $30 going left).
     */
    static void bubba(GameMemory m) {
        MapWork w = m.mapWork;
        int timer = (short) w.bubba.timer() - 1;
        w.bubba.timer(timer);
        if (timer > 0) {
            return;
        }
        int script, frames;
        if ((short) w.bubba.flags() >= 0) { // not started yet
            if (w.scroll.acceleration() != 0) { // the scroll still moves
                return;
            }
            w.bubba.walking(0xff);
            for (int k = 0; k < 4; k++) {
                MapSpriteAnimation a = w.spriteAnimation(7 + k);
                a.running(0xff);
                a.step(0);
                a.delay(1);
            }
            script = 0x10dc;
            frames = 0x24;
        } else {
            script = w.bubba.left() != 0 ? 0x112c : 0x10e2;
            frames = 0x18;
        }
        boolean left = w.bubba.left() != 0;
        w.bubba.timer(frames);
        int x = w.bubba.x(), y = w.bubba.y();
        int step = 0x10;
        if (left) {
            x += 0x30;
            step = 0xfff0;
        }
        for (int k = 0; k < 4; k++) {
            newAnim(m, x + step * k, y, w.sprite(13 + k), script);
        }
    }

    /**
     * $1176: on the maps after stage 4 ($7EF8 > 3), once the scroll is past $C7: the colours of
     * the last part (tables $22BA, $17DE) are set once, and the two sprites of the last
     * sprite are moved into the copper list then cleared.
     */
    static void lastStage(GameMemory m) {
        int stage = m.stage.get();
        if ((short) stage - 3 <= 0) {
            return;
        }
        MapWork w = m.mapWork;
        int copper = w.lastPart.copper();
        boolean before = (short) (w.scroll.position() >>> 16) < 0xc7;
        m.write8(copper - 0x1a, before ? 0xff : 0);
        if (before) {
            return;
        }
        if ((byte) w.lastPart.coloursSet() >= 0) {
            w.lastPart.coloursSet(0xff);
            for (int k = 0; k < 3; k++) {
                w.sprite(17 + k).y(0x8c);
            }
            int colours = w.splits.split(MapSplits.LAST_COLOURS);
            for (int k = 0; k < 8; k++) {
                m.write16(colours + 2 + 4 * k, m.read16(0x22ba + 2 * k));
            }
            int changes = 0x17de, target = 0;
            while (true) { // entries of $17DE (line, count, register, values): the sprite colours
                int line = m.read16(changes);
                changes += 2;
                if ((short) line < 0) {
                    break;
                }
                int count = m.read16(changes);
                int reg = m.read16(changes + 2);
                changes += 4 + 2 * (short) count;
                int src = 0x22ac + (short) (reg - 0x1a2);
                int dst = w.colourTargets.target(target++);
                for (int k = ((count - 1) & 0xffff) + 1; k > 0; k--) {
                    m.write16(dst + 2, m.read16(src));
                    src += 2;
                    dst += 4;
                }
            }
        }
        int sprite1 = w.sprite(LAST_SPRITE).control1(), sprite2 = w.sprite(LAST_SPRITE).control2();
        m.write16(copper, m.read16(sprite1));
        m.write16(sprite1, 0);
        m.write16(copper + 4, m.read16(sprite1 + 2));
        m.write16(sprite1 + 2, 0);
        m.write16(copper + 8, m.read16(sprite2));
        m.write16(sprite2, 0);
        m.write16(copper + 0xc, m.read16(sprite2 + 2));
        m.write16(sprite2 + 2, 0);
    }

    /**
     * $1218: a new move in the first free one of the 8 ({@code x} / {@code y} given to the
     * sprite {@code target}, then frame count from {@code script}, target, script). Returns it,
     * null when none is free.
     */
    static MapMove newAnim(GameMemory m, int x, int y, MapSprite target, int script) {
        for (int i = 0; i < MapWork.MOVES; i++) {
            MapMove move = m.mapWork.move(i);
            if ((short) move.frames() <= 0) {
                target.x(x);
                target.y(y);
                move.frames(m.read16(script));
                move.target(target.address);
                move.script(script + 2);
                move.step(0);
                move.delay(1);
                return move;
            }
        }
        return null;
    }

    /**
     * $123C: the 8 moves (frames left, target, script, step, delay):
     * when the delay runs out, the next step (dx, dy, delay) moves the target.
     */
    static void anims(GameMemory m) {
        for (int i = 0; i < MapWork.MOVES; i++) {
            MapMove move = m.mapWork.move(i);
            if ((short) move.frames() <= 0) {
                continue;
            }
            int delay = (move.delay() - 1) & 0xff;
            move.delay(delay);
            if (delay != 0) {
                continue;
            }
            move.frames(move.frames() - 1);
            int stepAddr = 3 * move.step() + move.script();
            int dx = (byte) m.read8(stepAddr), dy = (byte) m.read8(stepAddr + 1);
            move.delay(m.read8(stepAddr + 2));
            MapSprite target = m.mapWork.spriteAt(move.target());
            target.x(target.x() + dx);
            target.y(target.y() + dy);
            move.step(move.step() + 1);
        }
    }

    /**
     * $9E2: scroll towards {@code target} (word; the target is in the high word of the
     * position): the slowing point is a quarter of the way before it, the step = max speed /
     * (distance / 4) (divu.w, kept on overflow).
     */
    static void scrollTo(GameMemory m, int target) {
        int goal = (target & 0xffff) << 16;
        MapScroll s = m.mapWork.scroll;
        int pos = s.position();
        int maxSpeed = s.maxSpeed();
        int quarter = (goal - pos) >> 2;
        int divisor = quarter >>> 16; // the high word, after a swap
        int step = divisor == 0 ? 0 : (short) divu(maxSpeed, divisor); // ext.l
        s.speed(0);
        s.acceleration(step);
        s.target(goal);
        s.slowAt(goal - quarter);
    }

    /**
     * $A14: one step of the scroll ($4D4: speed up to the max, slow down after the slowing
     * point, stop on the target), then the bitplane pointers of both playfields and of the
     * lower part in the copper list, the scroll delays, new colours when a 16-pixel column is
     * crossed, the sprite x of the map's objects, and two blits (a new column of the picture,
     * the matching column of the lower part).
     */
    static void scrollStep(GameMemory m) {
        MapWork w = m.mapWork;
        MapScroll s = w.scroll;
        int pos = s.position(), speed = s.speed(), accel = s.acceleration(), maxSpeed = s.maxSpeed();
        int goal = s.target(), slowAt = s.slowAt();
        if (goal > pos) {
            if (pos < slowAt) {
                speed += accel;
                if (speed > maxSpeed) {
                    speed = maxSpeed;
                }
            } else {
                speed -= accel;
            }
            pos += speed;
        } else {
            pos = goal;
            speed = 0;
            accel = 0;
        }
        s.position(pos);
        s.speed(speed);
        s.acceleration(accel);

        // picture 1 scrolls 6 times as fast as picture 2 (the high word of the position)
        int scroll1 = (pos * 6) >>> 16;
        s.nearScroll(scroll1);
        int column1 = w.pictures.picture1() + ((short) (scroll1 & 0xfff0) >> 3);
        int delay1 = -scroll1 & 0xf;
        int plane1 = delay1 == 0 ? column1 - 2 : column1;
        int scroll2 = pos >>> 16;
        int delay2 = -scroll2 & 0xf;
        int plane2 = w.pictures.picture2() + ((short) (scroll2 & 0xfff0) >> 3) - (delay2 == 0 ? 2 : 0);
        int bplcon1 = (delay2 << 4) | delay1;
        int lowerColumn = column1 + 0x2f40; // pushed: the source of the lower part's blit
        int lowerPlane = plane1 + 0x2f40;
        int copper = w.splits.split(MapSplits.LOWER);
        m.write16(copper + 2, bplcon1);

        // past $28, picture 1 is replaced by the scrolling column window of picture 2's speed
        int newColumn = 0;                  // pushed: the source of the new column (< 0: none)
        if ((short) (scroll2 - 0x28) >= 0) {
            int col = (scroll2 - 0x20) & 0xffff;
            newColumn = 0xffff8000; // lea $8000.w: sign-extended (no blit of the lower part)
            int old = s.lastColumn();
            boolean partsFollow = false;
            if (scroll2 >>> 4 != old >>> 4) { // a 16-pixel column crossed: new colours
                partsFollow = (short) col < 0x40;
                s.lastColumn(s.position() >>> 16);
                int colours = w.parts.part(MapParts.COLOURS);
                int dst = w.splits.split(MapSplits.LOWER) - 0x1e;
                for (int k = 0; k < 7; k++) {
                    m.write16(0x632ea + 4 * k, m.read16(colours + 2 * k));
                    m.write16(dst + 4 * k, m.read16(colours + 2 * k));
                }
                newColumn = colours + 14;
            }
            int colIndex = col >>> 4;
            newColumn += (short) (colIndex * 0x240);
            int word = ((colIndex + 0xf) * 2) & 0xffff;
            plane1 = w.pictures.picture1() + (short) word;
            column1 = plane1;
            int high = bplcon1 & 0xf0;
            if (high == 0) {
                plane1 -= 2;
            }
            bplcon1 = high | high >>> 4;
            if (partsFollow) { // the animated parts of the lower part follow the column
                int index = (((word - 0x1e) & 0xffff) * 2) & 0xffff;
                int parts = m.read16(0x2260 + (short) index);
                int tile = w.nextTile.get();
                int offsets = 0x2242 + (short) m.read16(0x2260 + (short) index + 2);
                for (int k = parts; k > 0; k--) {
                    w.tileAt(tile).target(column1 + 0x28 + (short) m.read16(offsets));
                    offsets += 2;
                    tile += MapTile.SIZE;
                }
                w.nextTile.set(tile);
            }
        }
        m.write16(0x632ae, bplcon1);
        for (int k = 0; k < 3; k++) {
            writePointer(m, 0x6327e + 8 * k, plane1 + 0x2a * k);
            writePointer(m, 0x63296 + 8 * k, plane2 + 0x40 * k);
            writePointer(m, copper + 6 + 8 * k, lowerPlane + 0x2a * k);
        }

        // the sprites' x of the lower part's lines and of the objects follow picture 2
        int negScroll = -(s.position() >>> 16 & 0xfffc) & 0xffff;
        int hstart1 = (((negScroll + 0x180) & 0xffff) >>> 1) | 1;
        int spriteList = w.pictures.lowerList();
        for (int k = 0; k < 69; k++) {
            m.write8(spriteList + (short) w.lines.line(k) + 1, hstart1);
        }
        int hstart2 = (negScroll + 0x210) & 0xffff;
        if ((short) hstart2 > 0x1fc) {
            hstart2 = 0x1fc;
        }
        hstart2 = (hstart2 >>> 1) | 1;
        for (int k = 0; k < 24; k++) {
            m.write8(spriteList + (short) w.lines.line(11 + k) + 0xd, hstart2);
        }
        if (w.pictures.still() == 0) {
            m.write32(CUSTOM + 0x44, -1);
            m.write16(CUSTOM + 0x66, 0x28);
            m.write32(CUSTOM + 0x40, 0x09000000);
            if (newColumn >= 0) { // a new column of the picture (none: cleared)
                if (newColumn != 0) {
                    m.write16(CUSTOM + 0x40, 0x9f0);
                }
                m.write16(CUSTOM + 0x64, 0);
                m.write32(CUSTOM + 0x50, newColumn);
                m.write32(CUSTOM + 0x54, column1 + 0x28);
                m.write16(CUSTOM + 0x58, 0x4801);
            }
            int lower = 0, lowerMode = 0x900; // the lower part: cleared
            int scroll = s.nearScroll();
            if ((short) scroll >= 0x430) { // the lower part's own picture from $430 on
                lower = w.parts.part(MapParts.LOWER) + (short) (((scroll - 0x430) >>> 4) * 0x300);
                lowerMode = 0x9f0;
            }
            m.write16(CUSTOM + 0x40, lowerMode);
            m.write16(CUSTOM + 0x64, 0);
            m.write32(CUSTOM + 0x50, lower);
            m.write32(CUSTOM + 0x54, lowerColumn + 0x28);
            m.write16(CUSTOM + 0x58, 0x6001);
        }
    }
}
