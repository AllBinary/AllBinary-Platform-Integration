/*
 * Java port of parts of the FreeType 2 font engine.
 *
 * Portions of this software are copyright (c) 1996-2026 The FreeType
 * Project (https://freetype.org).  All rights reserved.
 *
 * Used, modified and distributed under the terms of the FreeType project
 * license, docs/FTL.TXT.
 */
package org.freetype;

/**
 * CORDIC trigonometry on 16.16 degrees. Port of src/base/fttrigon.c.
 */
public class FTTrigon {

    public static final int ANGLE_PI = 180 << 16;
    public static final int ANGLE_2PI = 360 << 16;
    public static final int ANGLE_PI2 = 90 << 16;
    public static final int ANGLE_PI4 = 45 << 16;

    private static final long TRIG_SCALE = 0xDBD95B16L;
    private static final int TRIG_SAFE_MSB = 29;
    private static final int TRIG_MAX_ITERS = 23;

    private static final int[] ARCTAN_TABLE = {
        1740967, 919879, 466945, 234379, 117304, 58666, 29335,
        14668, 7334, 3667, 1833, 917, 458, 229, 115,
        57, 29, 14, 7, 4, 2, 1
    };

    private FTTrigon() {
    }

    private static int downscale(final int value) {
        final long positive = Math.abs((long) value);
        final int result = (int) ((positive * FTTrigon.TRIG_SCALE + 0x40000000L) >>> 32);
        return value < 0 ? -result : result;
    }

    private static int prenorm(final FTVector vector) {
        final int x = vector.x;
        final int y = vector.y;
        int shift = FTCalc.msb(Math.abs(x) | Math.abs(y));
        if (shift <= FTTrigon.TRIG_SAFE_MSB) {
            shift = FTTrigon.TRIG_SAFE_MSB - shift;
            vector.x = x << shift;
            vector.y = y << shift;
        } else {
            shift -= FTTrigon.TRIG_SAFE_MSB;
            vector.x = x >> shift;
            vector.y = y >> shift;
            shift = -shift;
        }
        return shift;
    }

    private static void pseudoRotate(final FTVector vector, final int angle) {
        int theta = angle;
        int x = vector.x;
        int y = vector.y;
        int temp;

        while (theta < -FTTrigon.ANGLE_PI4) {
            temp = y;
            y = -x;
            x = temp;
            theta += FTTrigon.ANGLE_PI2;
        }
        while (theta > FTTrigon.ANGLE_PI4) {
            temp = -y;
            y = x;
            x = temp;
            theta -= FTTrigon.ANGLE_PI2;
        }

        int b = 1;
        for (int i = 1; i < FTTrigon.TRIG_MAX_ITERS; i++) {
            final int a = FTTrigon.ARCTAN_TABLE[i - 1];
            if (theta < 0) {
                temp = x + ((y + b) >> i);
                y = y - ((x + b) >> i);
                x = temp;
                theta += a;
            } else {
                temp = x - ((y + b) >> i);
                y = y + ((x + b) >> i);
                x = temp;
                theta -= a;
            }
            b = b << 1;
        }

        vector.x = x;
        vector.y = y;
    }

    private static void pseudoPolarize(final FTVector vector) {
        int x = vector.x;
        int y = vector.y;
        int theta;
        int temp;

        if (y > x) {
            if (y > -x) {
                theta = FTTrigon.ANGLE_PI2;
                temp = y;
                y = -x;
                x = temp;
            } else {
                theta = y > 0 ? FTTrigon.ANGLE_PI : -FTTrigon.ANGLE_PI;
                x = -x;
                y = -y;
            }
        } else {
            if (y < -x) {
                theta = -FTTrigon.ANGLE_PI2;
                temp = -y;
                y = x;
                x = temp;
            } else {
                theta = 0;
            }
        }

        int b = 1;
        for (int i = 1; i < FTTrigon.TRIG_MAX_ITERS; i++) {
            final int a = FTTrigon.ARCTAN_TABLE[i - 1];
            if (y >= 0) {
                temp = x + ((y + b) >> i);
                y = y - ((x + b) >> i);
                x = temp;
                theta += a;
            } else {
                temp = x - ((y + b) >> i);
                y = y + ((x + b) >> i);
                x = temp;
                theta -= a;
            }
            b = b << 1;
        }

        if (theta < 0) {
            theta = (theta - 1 + 8) & -16;
        } else {
            theta = (theta + 8) & -16;
        }

        vector.x = x;
        vector.y = theta;
    }

    public static int cos(final int angle) {
        final FTVector vector = new FTVector();
        FTTrigon.unit(vector, angle);
        return vector.x;
    }

    public static int sin(final int angle) {
        final FTVector vector = new FTVector();
        FTTrigon.unit(vector, angle);
        return vector.y;
    }

    public static int tan(final int angle) {
        final FTVector vector = new FTVector();
        vector.set(1 << 24, 0);
        FTTrigon.pseudoRotate(vector, angle);
        return FTCalc.divFix(vector.y, vector.x);
    }

    public static int atan2(final int dx, final int dy) {
        if (dx == 0 && dy == 0) {
            return 0;
        }
        final FTVector vector = new FTVector();
        vector.set(dx, dy);
        FTTrigon.prenorm(vector);
        FTTrigon.pseudoPolarize(vector);
        return vector.y;
    }

    public static void unit(final FTVector vector, final int angle) {
        vector.set((int) (FTTrigon.TRIG_SCALE >> 8), 0);
        FTTrigon.pseudoRotate(vector, angle);
        vector.x = (vector.x + 0x80) >> 8;
        vector.y = (vector.y + 0x80) >> 8;
    }

    public static void rotate(final FTVector vector, final int angle) {
        if (angle == 0 || (vector.x == 0 && vector.y == 0)) {
            return;
        }
        int shift = FTTrigon.prenorm(vector);
        FTTrigon.pseudoRotate(vector, angle);
        final int x = FTTrigon.downscale(vector.x);
        final int y = FTTrigon.downscale(vector.y);
        if (shift > 0) {
            final int half = 1 << (shift - 1);
            vector.x = (x + half - (x < 0 ? 1 : 0)) >> shift;
            vector.y = (y + half - (y < 0 ? 1 : 0)) >> shift;
        } else {
            shift = -shift;
            vector.x = x << shift;
            vector.y = y << shift;
        }
    }

    public static int length(final int x, final int y) {
        if (x == 0) {
            return Math.abs(y);
        }
        if (y == 0) {
            return Math.abs(x);
        }
        final FTVector vector = new FTVector();
        vector.set(x, y);
        final int shift = FTTrigon.prenorm(vector);
        FTTrigon.pseudoPolarize(vector);
        final int length = FTTrigon.downscale(vector.x);
        if (shift > 0) {
            return (length + (1 << (shift - 1))) >> shift;
        }
        return length << -shift;
    }

    public static void fromPolar(final FTVector vector, final int length, final int angle) {
        vector.set(length, 0);
        FTTrigon.rotate(vector, angle);
    }

    public static int angleDiff(final int angle1, final int angle2) {
        int delta = angle2 - angle1;
        while (delta <= -FTTrigon.ANGLE_PI) {
            delta += FTTrigon.ANGLE_2PI;
        }
        while (delta > FTTrigon.ANGLE_PI) {
            delta -= FTTrigon.ANGLE_2PI;
        }
        return delta;
    }
}
