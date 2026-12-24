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
 * Fixed point math. Port of src/base/ftcalc.c.
 *
 * 16.16 values and 26.6 coordinates are ints, products are longs.
 */
public class FTCalc {

    private FTCalc() {
    }

    public static int mulFix(final int a, final int b) {
        final long ab = (long) a * (long) b;
        return (int) ((ab + 0x8000L + (ab >> 63)) >> 16);
    }

    public static int divFix(final int a, final int b) {
        final long unsignedA = Math.abs((long) a);
        final long unsignedB = Math.abs((long) b);
        long q = 0x7FFFFFFFL;
        if (unsignedB > 0) {
            q = ((unsignedA << 16) + (unsignedB >> 1)) / unsignedB;
        }
        if ((a < 0) != (b < 0)) {
            q = -q;
        }
        return (int) q;
    }

    public static int mulDiv(final int a, final int b, final int c) {
        final long unsignedC = Math.abs((long) c);
        long d = 0x7FFFFFFFL;
        if (unsignedC > 0) {
            d = (Math.abs((long) a) * Math.abs((long) b) + (unsignedC >> 1)) / unsignedC;
        }
        final boolean negative = ((a < 0) != (b < 0)) != (c < 0);
        if (negative) {
            d = -d;
        }
        return (int) d;
    }

    public static int pixFloor(final int x) {
        return x & -64;
    }

    public static int pixRound(final int x) {
        return (x + 32) & -64;
    }

    public static int pixCeil(final int x) {
        return (x + 63) & -64;
    }

    /** Index of the highest bit that is set. The value must not be zero. */
    public static int msb(final int value) {
        int z = value;
        int shift = 0;
        if ((z & 0xFFFF0000) != 0) {
            z = z >>> 16;
            shift += 16;
        }
        if ((z & 0x0000FF00) != 0) {
            z = z >>> 8;
            shift += 8;
        }
        if ((z & 0x000000F0) != 0) {
            z = z >>> 4;
            shift += 4;
        }
        if ((z & 0x0000000C) != 0) {
            z = z >>> 2;
            shift += 2;
        }
        if ((z & 0x00000002) != 0) {
            shift += 1;
        }
        return shift;
    }

    /** Normalizes the vector to 16.16 unit length and returns its old length. */
    public static int normLen(final FTVector vector) {
        final int sx = vector.x < 0 ? -1 : 1;
        final int sy = vector.y < 0 ? -1 : 1;
        int x = vector.x * sx;
        int y = vector.y * sy;

        if (x == 0) {
            if (y > 0) {
                vector.y = sy * 0x10000;
            }
            return y;
        }
        if (y == 0) {
            vector.x = sx * 0x10000;
            return x;
        }

        int l = x > y ? x + (y >>> 1) : y + (x >>> 1);
        int shift = 31 - FTCalc.msb(l);
        final long limit = 0xAAAAAAAAL >> shift;
        shift -= 15;
        if ((l & 0xFFFFFFFFL) >= limit) {
            shift -= 1;
        }

        if (shift > 0) {
            x = x << shift;
            y = y << shift;
            l = x > y ? x + (y >>> 1) : y + (x >>> 1);
        } else {
            x = x >>> -shift;
            y = y >>> -shift;
            l = l >>> -shift;
        }

        int z = 0x10000 - l;
        int u = x + ((x * z + 0x8000) >> 16);
        int v = y + ((y * z + 0x8000) >> 16);

        do {
            z = (-(u * u + v * v) + 0x10000) >> 17;
            u += (u * z + 0x8000) >> 16;
            v += (v * z + 0x8000) >> 16;
        } while (z > 1);

        vector.x = sx * u;
        vector.y = sy * v;

        l = 0x10000 + (u * x + v * y) / 0x10000;
        if (shift > 0) {
            l = (l + (1 << (shift - 1))) >>> shift;
        } else {
            l = l << -shift;
        }
        return l;
    }
}
