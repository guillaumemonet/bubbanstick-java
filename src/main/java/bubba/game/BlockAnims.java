package bubba.game;

import bubba.cpu.GameMemory;
import bubba.world.Actors;
import bubba.world.BlockAnimation;

/**
 * Block graphics animation, exact ports:
 * <ul>
 *   <li>0xC6B4: queue $C750 (count, 20 entries of $16 bytes, started by 0xC67A from the level
 *       natives): timer, frame list (byte frame, byte delay; delay 0 = last), index, size, source,
 *       destination, destination step, blit size. Every frame the entries whose timer runs out
 *       blit frame * size + source onto the destination - kept as a graphics slot redirection
 *       ({@link GameMemory#blockGfx}) - or, with a negative source, call the routine at -source
 *       (level native, d1 = frame * size);</li>
 *   <li>0x51D4: the playfield redraw (blitter, every block with its graphics pointer number
 *       $10A64 / 4); its only memory effect is the phase $10A64 += $10A62 modulo $10A60.</li>
 * </ul>
 */
final class BlockAnims {

    private BlockAnims() {
    }

    static void phase(GameMemory m) {
        int max = (short) m.level.blockRange();
        int v = (short) (m.level.blockPhase() + m.level.blockStep());
        if (max <= v) {
            v = (short) (v - max);
        }
        m.level.blockPhase(v);
    }

    static void run(GameMemory m) {
        int i = 0;
        for (int left = m.blockAnimationCount.get(); left > 0; left--) {
            BlockAnimation a = m.blockAnimation(i++);
            while ((short) a.timer() <= 0) { // free
                a = m.blockAnimation(i++);
            }
            int t = (a.timer() - 1) & 0xffff;
            a.timer(t);
            if ((short) t > 0) {
                continue;
            }
            int index = a.index();
            int step = a.frames() + (short) index;
            a.index(index + 2);
            int frame = m.read8(step), delay = m.read8(step + 1);
            if (delay == 0) {
                m.blockAnimationCount.set(m.blockAnimationCount.get() - 1);
            }
            a.timer(delay);
            if (a.source() < 0) {
                m.levelCode.blockAnimation(-a.source(), a);
            } else {
                int target = a.target();
                a.target(target + (short) a.targetStep());
                blit(m, frame * a.pictureSize() + a.source(), target, a.blitSize());
            }
        }
    }

    /** 0xC666: no animation left. */
    static void clear(GameMemory m) {
        m.blockAnimationCount.set(0);
        for (int i = 0; i < Actors.BLOCK_ANIMATION_COUNT; i++) {
            m.blockAnimation(i).timer(0);
        }
    }

    /**
     * 0xC67A: a new animation, in the last free record, that starts in the next frame. When all
     * are used, the place before the first one (the original's callers still write a timer there).
     */
    static BlockAnimation start(GameMemory m, int frames, int size, int source, int target, int targetStep) {
        int count = m.blockAnimationCount.get();
        if ((short) count >= Actors.BLOCK_ANIMATION_COUNT) {
            return m.blockAnimation(-1);
        }
        int i = Actors.BLOCK_ANIMATION_COUNT - 1;
        while ((short) m.blockAnimation(i).timer() > 0) {
            i--;
        }
        m.blockAnimationCount.set(count + 1);
        BlockAnimation a = m.blockAnimation(i);
        a.timer(1);
        a.frames(frames);
        a.index(0);
        a.pictureSize(size);
        a.source(source);
        a.target(target);
        a.targetStep(targetStep);
        a.blitSize((((size & 0xffff) >>> 1) << 6) + 1); // (size / 2) lines, 1 word wide
        return a;
    }

    /** Blit A -> D, one word wide, modulos 0: (size >> 6) words copied. */
    static void blit(GameMemory m, int src, int dst, int bltsize) {
        int h = bltsize >> 6 & 0x3ff, w = bltsize & 0x3f;
        int bytes = (h == 0 ? 1024 : h) * (w == 0 ? 64 : w) * 2;
        int s = src - 0x80000, d = dst - 0x80000;
        if (s < 0 || d < 0 || (s & 0x7f) != 0 || (d & 0x7f) != 0 || (bytes & 0x7f) != 0) {
            throw new IllegalStateException(String.format("block blit $%X -> $%X size $%X", src, dst, bytes));
        }
        for (int k = 0; k < bytes >> 7; k++) {
            int ds = (d >> 7) + k, ss = (s >> 7) + k;
            if (ds < m.blockGfx.length && ss < m.blockGfx.length) {
                m.blockGfx[ds] = m.blockGfx[ss];
            }
        }
    }
}
