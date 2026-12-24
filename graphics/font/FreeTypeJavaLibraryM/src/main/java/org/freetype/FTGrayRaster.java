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
 * Anti-aliased scan converter with exact area coverage. Port of
 * src/smooth/ftgrays.c and the bitmap placement in src/base/ftobjs.c. The cell
 * pool grows as needed so the bands of the C version are not required.
 */
public class FTGrayRaster implements FTOutlineSink {

    private static final int PIXEL_BITS = 8;
    private static final int ONE_PIXEL = 256;
    private static final int FRACTION = 255;
    private static final int MAX_SIZE = 0x7FFF;
    private static final int MAX_PIXELS = 1 << 26;

    private int[] cellX = new int[512];
    private int[] cellCover = new int[512];
    private int[] cellArea = new int[512];
    private int[] cellNext = new int[512];
    private int cellCount;

    /** Cell 0 takes everything outside of the clip box and ends each list. */
    private int cell;

    private int[] rowCells = new int[64];

    private int maxX;
    private int maxY;

    private int x;
    private int y;

    private final int[] arcX = new int[49];
    private final int[] arcY = new int[49];

    /** Oversampling of outlines with overlapping contours. */
    private static final int OVERLAP_SCALE = 4;

    /** Renders the outline into a new bitmap that just covers it. */
    public FTBitmap render(final FTOutline outline) throws FTException {
        final FTBitmap bitmap = new FTBitmap();
        if (outline.numPoints == 0 || outline.numContours == 0) {
            return bitmap;
        }
        outline.updateControlBox();
        final int left = outline.xMin >> 6;
        final int bottom = outline.yMin >> 6;
        final int right = (outline.xMax + 63) >> 6;
        final int top = (outline.yMax + 63) >> 6;
        bitmap.left = left;
        bitmap.top = top;
        bitmap.width = right - left;
        bitmap.rows = top - bottom;
        final int scale = outline.overlap ? FTGrayRaster.OVERLAP_SCALE : 1;
        if (bitmap.width > FTGrayRaster.MAX_SIZE || bitmap.rows > FTGrayRaster.MAX_SIZE
            || bitmap.width * bitmap.rows > FTGrayRaster.MAX_PIXELS / (scale * scale)) {
            throw new FTException("Glyph is too large to render");
        }
        if (bitmap.width == 0 || bitmap.rows == 0) {
            return bitmap;
        }
        bitmap.buffer = new byte[bitmap.width * bitmap.rows];

        final int shiftX = -left * 64;
        final int shiftY = -bottom * 64;
        outline.translate(shiftX, shiftY);
        try {
            if (outline.overlap) {
                this.renderOverlap(outline, bitmap);
            } else {
                this.renderInto(outline, bitmap);
            }
        } finally {
            outline.translate(-shiftX, -shiftY);
        }
        return bitmap;
    }

    private void renderInto(final FTOutline outline, final FTBitmap bitmap) throws FTException {
        this.start(bitmap.width, bitmap.rows);
        outline.decompose(this);
        this.sweep(bitmap);
    }

    /** Averages an oversampled image. This hides the seams where antialiased edges cross. */
    private void renderOverlap(final FTOutline outline, final FTBitmap bitmap) throws FTException {
        final int scale = FTGrayRaster.OVERLAP_SCALE;
        final FTOutline largeOutline = outline.copy();
        for (int index = 0; index < largeOutline.numPoints; index++) {
            largeOutline.x[index] *= scale;
            largeOutline.y[index] *= scale;
        }
        final FTBitmap large = new FTBitmap();
        large.width = bitmap.width * scale;
        large.rows = bitmap.rows * scale;
        large.buffer = new byte[large.width * large.rows];
        this.renderInto(largeOutline, large);

        final int samples = scale * scale;
        for (int row = 0; row < large.rows; row++) {
            final int line = (row / scale) * bitmap.width;
            for (int column = 0; column < large.width; column++) {
                final int cover = (large.getCoverage(column, row) + samples / 2) / samples;
                final int target = line + column / scale;
                final int sum = (bitmap.buffer[target] & 0xFF) + cover;
                bitmap.buffer[target] = (byte) (sum - (sum >> 8));
            }
        }
    }

    private void start(final int width, final int height) {
        this.maxX = width;
        this.maxY = height;
        if (this.rowCells.length < height) {
            this.rowCells = new int[height];
        }
        for (int index = 0; index < height; index++) {
            this.rowCells[index] = 0;
        }
        this.cellX[0] = Integer.MAX_VALUE;
        this.cellNext[0] = 0;
        this.cellCount = 1;
        this.cell = 0;
    }

    private static int[] grow(final int[] source) {
        final int[] result = new int[source.length * 2];
        System.arraycopy(source, 0, result, 0, source.length);
        return result;
    }

    private void setCell(final int column, final int row) {
        if (row < 0 || row >= this.maxY || column >= this.maxX) {
            this.cell = 0;
            return;
        }
        final int ex = Math.max(column, -1);
        int previous = -1;
        int current = this.rowCells[row];
        while (this.cellX[current] < ex) {
            previous = current;
            current = this.cellNext[current];
        }
        if (this.cellX[current] != ex) {
            if (this.cellCount == this.cellX.length) {
                this.cellX = FTGrayRaster.grow(this.cellX);
                this.cellCover = FTGrayRaster.grow(this.cellCover);
                this.cellArea = FTGrayRaster.grow(this.cellArea);
                this.cellNext = FTGrayRaster.grow(this.cellNext);
            }
            final int added = this.cellCount;
            this.cellCount++;
            this.cellX[added] = ex;
            this.cellCover[added] = 0;
            this.cellArea[added] = 0;
            this.cellNext[added] = current;
            if (previous < 0) {
                this.rowCells[row] = added;
            } else {
                this.cellNext[previous] = added;
            }
            current = added;
        }
        this.cell = current;
    }

    private void integrate(final int a, final int b) {
        this.cellCover[this.cell] += a;
        this.cellArea[this.cell] += a * b;
    }

    private static int multiplyShift(final long a, final long reciprocal) {
        return (int) ((a * reciprocal) >>> 32);
    }

    private void renderLine(final int toX, final int toY) {
        int ey1 = this.y >> FTGrayRaster.PIXEL_BITS;
        final int ey2 = toY >> FTGrayRaster.PIXEL_BITS;

        if ((ey1 >= this.maxY && ey2 >= this.maxY) || (ey1 < 0 && ey2 < 0)) {
            this.x = toX;
            this.y = toY;
            return;
        }

        int ex1 = this.x >> FTGrayRaster.PIXEL_BITS;
        final int ex2 = toX >> FTGrayRaster.PIXEL_BITS;
        int fx1 = this.x & FTGrayRaster.FRACTION;
        int fy1 = this.y & FTGrayRaster.FRACTION;
        final long dx = (long) toX - this.x;
        final long dy = (long) toY - this.y;

        this.x = toX;
        this.y = toY;

        if (ex1 != ex2 || ey1 != ey2) {
            if (dy == 0) {
                this.setCell(ex2, ey2);
                return;
            }
            if (dx == 0) {
                if (dy > 0) {
                    while (ey1 != ey2) {
                        this.integrate(FTGrayRaster.ONE_PIXEL - fy1, fx1 * 2);
                        fy1 = 0;
                        ey1++;
                        this.setCell(ex1, ey1);
                    }
                } else {
                    while (ey1 != ey2) {
                        this.integrate(-fy1, fx1 * 2);
                        fy1 = FTGrayRaster.ONE_PIXEL;
                        ey1--;
                        this.setCell(ex1, ey1);
                    }
                }
            } else {
                final long pixelDx = dx * FTGrayRaster.ONE_PIXEL;
                final long pixelDy = dy * FTGrayRaster.ONE_PIXEL;
                final long dxReciprocal = ex1 != ex2 ? 0xFFFFFFFFL / dx : 0;
                final long dyReciprocal = ey1 != ey2 ? 0xFFFFFFFFL / dy : 0;
                long prod = dx * fy1 - dy * fx1;
                int fx2;
                int fy2;
                do {
                    if (prod - pixelDx > 0 && prod <= 0) {
                        fx2 = 0;
                        fy2 = FTGrayRaster.multiplyShift(-prod, -dxReciprocal);
                        prod -= pixelDy;
                        this.integrate(fy2 - fy1, fx1 + fx2);
                        fx1 = FTGrayRaster.ONE_PIXEL;
                        fy1 = fy2;
                        ex1--;
                    } else if (prod - pixelDx + pixelDy > 0 && prod - pixelDx <= 0) {
                        prod -= pixelDx;
                        fx2 = FTGrayRaster.multiplyShift(-prod, dyReciprocal);
                        fy2 = FTGrayRaster.ONE_PIXEL;
                        this.integrate(fy2 - fy1, fx1 + fx2);
                        fx1 = fx2;
                        fy1 = 0;
                        ey1++;
                    } else if (prod + pixelDy >= 0 && prod - pixelDx + pixelDy <= 0) {
                        prod += pixelDy;
                        fx2 = FTGrayRaster.ONE_PIXEL;
                        fy2 = FTGrayRaster.multiplyShift(prod, dxReciprocal);
                        this.integrate(fy2 - fy1, fx1 + fx2);
                        fx1 = 0;
                        fy1 = fy2;
                        ex1++;
                    } else {
                        fx2 = FTGrayRaster.multiplyShift(prod, -dyReciprocal);
                        fy2 = 0;
                        prod += pixelDx;
                        this.integrate(fy2 - fy1, fx1 + fx2);
                        fx1 = fx2;
                        fy1 = FTGrayRaster.ONE_PIXEL;
                        ey1--;
                    }
                    this.setCell(ex1, ey1);
                } while (ex1 != ex2 || ey1 != ey2);
            }
        }

        this.integrate((toY & FTGrayRaster.FRACTION) - fy1, fx1 + (toX & FTGrayRaster.FRACTION));
    }

    public void beginContour(final int startX, final int startY) {
        this.x = startX * 4;
        this.y = startY * 4;
        this.setCell(this.x >> FTGrayRaster.PIXEL_BITS, this.y >> FTGrayRaster.PIXEL_BITS);
    }

    public void lineTo(final int toX, final int toY) {
        this.renderLine(toX * 4, toY * 4);
    }

    public void conicTo(final int controlX, final int controlY, final int toX, final int toY) {
        final int p1x = controlX * 4;
        final int p1y = controlY * 4;
        final int p2x = toX * 4;
        final int p2y = toY * 4;

        final int row0 = this.y >> FTGrayRaster.PIXEL_BITS;
        final int row1 = p1y >> FTGrayRaster.PIXEL_BITS;
        final int row2 = p2y >> FTGrayRaster.PIXEL_BITS;
        if ((row0 >= this.maxY && row1 >= this.maxY && row2 >= this.maxY)
            || (row0 < 0 && row1 < 0 && row2 < 0)) {
            this.x = p2x;
            this.y = p2y;
            return;
        }

        final long bx = (long) p1x - this.x;
        final long by = (long) p1y - this.y;
        final long ax = p2x - p1x - bx;
        final long ay = p2y - p1y - by;
        long deviation = Math.max(Math.abs(ax), Math.abs(ay));
        if (deviation <= FTGrayRaster.ONE_PIXEL / 4) {
            this.renderLine(p2x, p2y);
            return;
        }

        int shift = 16;
        do {
            deviation = deviation >> 2;
            shift--;
        } while (deviation > FTGrayRaster.ONE_PIXEL / 4);

        long rx = ax << (shift + shift);
        long ry = ay << (shift + shift);
        long qx = (bx << (shift + 17)) + rx;
        long qy = (by << (shift + 17)) + ry;
        rx = rx * 2;
        ry = ry * 2;
        long px = ((long) this.x) << 32;
        long py = ((long) this.y) << 32;
        for (int count = 0x10000 >> shift; count > 0; count--) {
            px += qx;
            py += qy;
            qx += rx;
            qy += ry;
            this.renderLine((int) (px >> 32), (int) (py >> 32));
        }
    }

    static void splitCubic(final int[] base, final int offset) {
        base[offset + 6] = base[offset + 3];
        int a = base[offset] + base[offset + 1];
        final int b = base[offset + 1] + base[offset + 2];
        int c = base[offset + 2] + base[offset + 3];
        base[offset + 5] = c >> 1;
        c += b;
        base[offset + 4] = c >> 2;
        base[offset + 1] = a >> 1;
        a += b;
        base[offset + 2] = a >> 2;
        base[offset + 3] = (a + c) >> 3;
    }

    private static boolean isFlat(final int[] base, final int offset) {
        final int half = FTGrayRaster.ONE_PIXEL / 2;
        return Math.abs(2 * base[offset] - 3 * base[offset + 1] + base[offset + 3]) <= half
            && Math.abs(base[offset] - 3 * base[offset + 2] + 2 * base[offset + 3]) <= half;
    }

    public void cubicTo(final int control1X, final int control1Y, final int control2X, final int control2Y,
        final int toX, final int toY) {
        this.arcX[0] = toX * 4;
        this.arcY[0] = toY * 4;
        this.arcX[1] = control2X * 4;
        this.arcY[1] = control2Y * 4;
        this.arcX[2] = control1X * 4;
        this.arcY[2] = control1Y * 4;
        this.arcX[3] = this.x;
        this.arcY[3] = this.y;

        boolean above = true;
        boolean below = true;
        for (int index = 0; index < 4; index++) {
            final int row = this.arcY[index] >> FTGrayRaster.PIXEL_BITS;
            above = above && row >= this.maxY;
            below = below && row < 0;
        }
        if (above || below) {
            this.x = this.arcX[0];
            this.y = this.arcY[0];
            return;
        }

        int arc = 0;
        while (arc >= 0) {
            // The C version relies on convergence. The size check keeps broken data inside of the stack.
            if (arc + 6 < this.arcX.length
                && (!FTGrayRaster.isFlat(this.arcX, arc) || !FTGrayRaster.isFlat(this.arcY, arc))) {
                FTGrayRaster.splitCubic(this.arcX, arc);
                FTGrayRaster.splitCubic(this.arcY, arc);
                arc += 3;
            } else {
                this.renderLine(this.arcX[arc], this.arcY[arc]);
                arc -= 3;
            }
        }
    }

    public void endContour(final int startX, final int startY, final boolean needsClosingLine) {
        if (needsClosingLine) {
            this.lineTo(startX, startY);
        }
    }

    private static int toCoverage(final int area) {
        int coverage = area >> (FTGrayRaster.PIXEL_BITS * 2 + 1 - 8);
        if (coverage < 0) {
            coverage = -coverage - 1;
        }
        return Math.min(coverage, 255);
    }

    private void sweep(final FTBitmap bitmap) {
        for (int row = 0; row < this.maxY; row++) {
            final int line = (this.maxY - 1 - row) * bitmap.width;
            int column = 0;
            int cover = 0;
            int current = this.rowCells[row];
            while (current != 0) {
                final int currentX = this.cellX[current];
                if (cover != 0 && currentX > column) {
                    this.fill(bitmap.buffer, line + column, line + currentX, FTGrayRaster.toCoverage(cover));
                }
                cover += this.cellCover[current] * (FTGrayRaster.ONE_PIXEL * 2);
                final int area = cover - this.cellArea[current];
                if (area != 0 && currentX >= 0) {
                    bitmap.buffer[line + currentX] = (byte) FTGrayRaster.toCoverage(area);
                }
                column = currentX + 1;
                current = this.cellNext[current];
            }
            if (cover != 0) {
                this.fill(bitmap.buffer, line + column, line + this.maxX, FTGrayRaster.toCoverage(cover));
            }
        }
    }

    private void fill(final byte[] buffer, final int start, final int end, final int coverage) {
        final byte value = (byte) coverage;
        for (int index = start; index < end; index++) {
            buffer[index] = value;
        }
    }
}
