package bubba.game;

import bubba.cpu.GameMemory;

/**
 * Camera and scroll routines of the main loop.
 * <ul>
 *   <li>0x4A3A: camera. y = hero y - $90 (locked); x follows the hero with a velocity ($108D2)
 *       accelerated / braked by a law chosen from the hero's distance to the screen centre and
 *       direction (table 0x4B32 + 0x4BCA), clamped to the level ($108FA..$10902); a hero jump of
 *       more than 16 pixels (x) or 16 lines (y) moves the camera at once. Also the scroll deltas
 *       $8264/$8266 used by the object activation.</li>
 *   <li>0x4BFC: playfield scroll values (block column/row, fine scroll, BOB origin $829A/$829C).</li>
 * </ul>
 */
final class CameraPorts {

    private CameraPorts() {
    }

    private static int w(GameMemory m, int a) {
        return (short) m.read16(a);
    }

    /** 0x4A3A. */
    static void camera(GameMemory m) {
        m.screen.jumped(0);
        int camY = (short) ((short) m.bubba.py() - 0x90);
        int dy = (short) (camY - (short) m.camera.lastPy());
        m.camera.dy(dy);
        m.camera.py(camY);
        int d5 = m.bubba.x() - m.motion.lastX(); // hero x move (16.16)
        int d4 = Math.abs(d5);
        int vel;
        if (d4 > 0x100000 || Math.abs(dy) > 16
                || m.screen.jumping() != 0) {
            // teleport-like move: the camera jumps by the same amount (0x4A32)
            m.screen.jumped(0xff);
            vel = d5;
        } else {
            int d3 = 0, d6 = d5;
            int d7 = (short) ((short) m.bubba.px() - (short) m.camera.px() - 0x90);
            if (d7 < 0) {
                d3 = -1;
                d6 -= 1;
                d7 = -d7;
            }
            int sel = d7 >= 0x30 ? (d7 >= 0x40 ? 8 : 4) : 0;
            if ((d3 ^ d6) < 0) {
                sel += 2;
            }
            int a, max, brake;
            switch (sel) {
                case 0, 2 -> {
                    a = d4 >> 2;
                    max = d4 + (d4 >> 1);
                    brake = 0x8000;
                }
                case 4 -> {
                    a = d4 >> 2;
                    max = d4 + (d4 >> 1);
                    brake = 0x10000;
                }
                case 6 -> {
                    a = d4 >> 2;
                    max = d4;
                    brake = (a >> 1) + 0x8000;
                }
                case 8 -> {
                    a = d4 >> 1;
                    max = d4 + d4;
                    brake = d4 != 0 ? d4 >> 2 : Math.abs(m.camera.vx()) >> 1;
                }
                default -> { // 10
                    a = d4 >> 1;
                    max = d4 - (d4 >> 1);
                    brake = (d4 >> 1) + 0x20000;
                }
            }
            vel = accelerate(d5, m.camera.vx(), a, max, brake);
        }
        // 0x4ACE: apply and clamp
        m.camera.vx(vel);
        int x = m.camera.x() + vel;
        if (x < m.cameraLimits.minX()) {
            x = m.cameraLimits.minX();
            m.camera.vx(0);
        } else if (x > m.cameraLimits.maxX()) {
            x = m.cameraLimits.maxX();
            m.camera.vx(0);
        }
        m.camera.x(x);
        m.contacts.cameraX(x);
        int y = m.camera.py();
        m.contacts.cameraPy(y);
        int oldX = (short) m.camera.lastPx(), oldY = (short) m.camera.lastPy();
        int nx = x >> 16;
        m.camera.lastPx(nx);
        m.camera.lastPy(y);
        m.screen.scrollX(nx - oldX);
        m.screen.scrollY(y - oldY);
    }

    /** 0x4BCA: velocity change (d3 = hero move, d4 = velocity, d0 = acceleration, d1 = limit, d2 = brake). */
    private static int accelerate(int d3, int d4, int d0, int d1, int d2) {
        if (d3 == 0) {
            if (d4 > 0) {
                d4 -= d2;
                return d4 < 0 ? 0 : d4;
            }
            if (d4 < 0) {
                d4 += d2;
                return d4 > 0 ? 0 : d4;
            }
            return d4;
        }
        if (d3 < 0) {
            d0 = -d0;
        }
        d4 += d0;
        if (d4 >= 0) {
            return d4 > d1 ? d1 : d4;
        }
        return d4 < -d1 ? -d1 : d4;
    }

    /** 0x4BFC. */
    static void scroll(GameMemory m) {
        int x = (short) (m.camera.px() + m.cameraLimits.shakeX());
        m.screen.column(x >> 4);
        int fine = (-x) & 15;
        m.screen.delay(fine | fine << 4);
        m.screen.fineX(x & 15);
        int y = (short) (m.camera.py() + m.cameraLimits.shakeY() - 6);
        if (y < 0) {
            y = 0;
        }
        m.screen.row(y >> 4);
        m.screen.fineY(y & 15);
        int d0 = -(x & 0xfff0);
        if ((short) m.screen.scrollX() >= 0) {
            d0 += 0x10;
        }
        int d1 = (short) (m.screen.fineY() - m.camera.py());
        int d2 = (short) m.screen.row(), d3 = d2;
        if (d2 > 0 && !((short) m.screen.scrollY() < 0 && (short) m.screen.fineY() > 3)) {
            d1 += 0x10;
            d2 -= 1;
        }
        m.write16(0x51d0, d3 - d2);
        d1 -= m.cameraLimits.shakeY();
        m.screen.originX(d0);
        m.screen.originY(d1);
    }
}
