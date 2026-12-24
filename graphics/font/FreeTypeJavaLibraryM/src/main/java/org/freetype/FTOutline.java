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
 * Glyph outline in 26.6 pixels, or in font units when it is not scaled. The y
 * axis points up. Port of src/base/ftoutln.c.
 */
public class FTOutline {

    public static final int TAG_CONIC = 0;
    public static final int TAG_ON = 1;
    public static final int TAG_CUBIC = 2;

    public static final int ORIENTATION_TRUETYPE = 0;
    public static final int ORIENTATION_POSTSCRIPT = 1;
    public static final int ORIENTATION_NONE = 2;

    public int[] x = new int[64];
    public int[] y = new int[64];
    public int[] tags = new int[64];
    public int numPoints;

    /** Index of the last point of each contour. */
    public int[] contours = new int[8];
    public int numContours;

    /** Contours overlap each other. The rasterizer hides the seams then. */
    public boolean overlap;

    public int xMin;
    public int yMin;
    public int xMax;
    public int yMax;

    private static int[] grow(final int[] source, final int size) {
        final int[] result = new int[size];
        System.arraycopy(source, 0, result, 0, source.length);
        return result;
    }

    public void clear() {
        this.numPoints = 0;
        this.numContours = 0;
        this.overlap = false;
    }

    public void ensurePoints(final int total) {
        if (total > this.x.length) {
            final int size = Math.max(total, this.x.length * 2);
            this.x = FTOutline.grow(this.x, size);
            this.y = FTOutline.grow(this.y, size);
            this.tags = FTOutline.grow(this.tags, size);
        }
    }

    public void addPoint(final int px, final int py, final int tag) {
        this.ensurePoints(this.numPoints + 1);
        this.x[this.numPoints] = px;
        this.y[this.numPoints] = py;
        this.tags[this.numPoints] = tag;
        this.numPoints++;
    }

    /** Ends a contour at the given point index. */
    public void addContour(final int lastPoint) {
        if (this.numContours == this.contours.length) {
            this.contours = FTOutline.grow(this.contours, this.contours.length * 2);
        }
        this.contours[this.numContours] = lastPoint;
        this.numContours++;
    }

    public void append(final FTOutline outline) {
        final int base = this.numPoints;
        this.ensurePoints(base + outline.numPoints);
        System.arraycopy(outline.x, 0, this.x, base, outline.numPoints);
        System.arraycopy(outline.y, 0, this.y, base, outline.numPoints);
        System.arraycopy(outline.tags, 0, this.tags, base, outline.numPoints);
        this.numPoints = base + outline.numPoints;
        for (int index = 0; index < outline.numContours; index++) {
            this.addContour(base + outline.contours[index]);
        }
    }

    public FTOutline copy() {
        final FTOutline outline = new FTOutline();
        outline.append(this);
        outline.overlap = this.overlap;
        return outline;
    }

    public void translate(final int dx, final int dy) {
        this.translateFrom(0, dx, dy);
    }

    public void translateFrom(final int first, final int dx, final int dy) {
        for (int index = first; index < this.numPoints; index++) {
            this.x[index] += dx;
            this.y[index] += dy;
        }
    }

    public void scale(final int xScale, final int yScale) {
        for (int index = 0; index < this.numPoints; index++) {
            this.x[index] = FTCalc.mulFix(this.x[index], xScale);
            this.y[index] = FTCalc.mulFix(this.y[index], yScale);
        }
    }

    public void transformFrom(final int first, final int xx, final int xy, final int yx, final int yy) {
        for (int index = first; index < this.numPoints; index++) {
            final int px = this.x[index];
            final int py = this.y[index];
            this.x[index] = FTCalc.mulFix(px, xx) + FTCalc.mulFix(py, xy);
            this.y[index] = FTCalc.mulFix(px, yx) + FTCalc.mulFix(py, yy);
        }
    }

    /** Computes the control box into xMin, yMin, xMax and yMax. */
    public void updateControlBox() {
        if (this.numPoints == 0) {
            this.xMin = 0;
            this.yMin = 0;
            this.xMax = 0;
            this.yMax = 0;
            return;
        }
        int left = this.x[0];
        int right = left;
        int bottom = this.y[0];
        int top = bottom;
        for (int index = 1; index < this.numPoints; index++) {
            left = Math.min(left, this.x[index]);
            right = Math.max(right, this.x[index]);
            bottom = Math.min(bottom, this.y[index]);
            top = Math.max(top, this.y[index]);
        }
        this.xMin = left;
        this.yMin = bottom;
        this.xMax = right;
        this.yMax = top;
    }

    public int getOrientation() {
        if (this.numPoints <= 0) {
            return FTOutline.ORIENTATION_TRUETYPE;
        }
        long area = 0;
        int last = -1;
        for (int contour = 0; contour < this.numContours; contour++) {
            final int first = last + 1;
            last = this.contours[contour];
            int previousX = this.x[last];
            int previousY = this.y[last];
            for (int index = first; index <= last; index++) {
                final int currentX = this.x[index];
                final int currentY = this.y[index];
                area += ((long) currentY - previousY) * ((long) currentX + previousX);
                previousX = currentX;
                previousY = currentY;
            }
        }
        if (area > 0) {
            return FTOutline.ORIENTATION_POSTSCRIPT;
        }
        if (area < 0) {
            return FTOutline.ORIENTATION_TRUETYPE;
        }
        return FTOutline.ORIENTATION_NONE;
    }

    /** Makes the outline bolder. The strengths are 26.6 pixels. */
    public void embolden(final int xStrengthTotal, final int yStrengthTotal) {
        final int xStrength = xStrengthTotal / 2;
        final int yStrength = yStrengthTotal / 2;
        if (xStrength == 0 && yStrength == 0) {
            return;
        }
        final int orientation = this.getOrientation();
        if (orientation == FTOutline.ORIENTATION_NONE) {
            return;
        }
        int last = -1;
        for (int contour = 0; contour < this.numContours; contour++) {
            final int first = last + 1;
            last = this.contours[contour];
            this.emboldenContour(first, last, xStrength, yStrength,
                orientation == FTOutline.ORIENTATION_TRUETYPE);
        }
    }

    private void emboldenContour(final int first, final int last,
        final int xStrength, final int yStrength, final boolean trueType) {
        final FTVector in = new FTVector();
        final FTVector out = new FTVector();
        final FTVector anchor = new FTVector();
        int lengthIn = 0;
        int lengthOut = 0;
        int lengthAnchor = 0;
        int i = last;
        int j = first;
        int k = -1;

        while (j != i && i != k) {
            boolean skip = false;
            if (j != k) {
                out.set(this.x[j] - this.x[i], this.y[j] - this.y[i]);
                lengthOut = FTCalc.normLen(out);
                skip = lengthOut == 0;
            } else {
                out.setVector(anchor);
                lengthOut = lengthAnchor;
            }

            if (!skip) {
                if (lengthIn != 0) {
                    if (k < 0) {
                        k = i;
                        anchor.setVector(in);
                        lengthAnchor = lengthIn;
                    }
                    int shiftX = 0;
                    int shiftY = 0;
                    int d = FTCalc.mulFix(in.x, out.x) + FTCalc.mulFix(in.y, out.y);
                    if (d > -0xF000) {
                        d += 0x10000;
                        shiftX = in.y + out.y;
                        shiftY = in.x + out.x;
                        int q = FTCalc.mulFix(out.x, in.y) - FTCalc.mulFix(out.y, in.x);
                        if (trueType) {
                            shiftX = -shiftX;
                            q = -q;
                        } else {
                            shiftY = -shiftY;
                        }
                        final int l = Math.min(lengthIn, lengthOut);
                        final int limit = FTCalc.mulFix(l, d);
                        if (FTCalc.mulFix(xStrength, q) <= limit) {
                            shiftX = FTCalc.mulDiv(shiftX, xStrength, d);
                        } else {
                            shiftX = FTCalc.mulDiv(shiftX, l, q);
                        }
                        if (FTCalc.mulFix(yStrength, q) <= limit) {
                            shiftY = FTCalc.mulDiv(shiftY, yStrength, d);
                        } else {
                            shiftY = FTCalc.mulDiv(shiftY, l, q);
                        }
                    }
                    while (i != j) {
                        this.x[i] += xStrength + shiftX;
                        this.y[i] += yStrength + shiftY;
                        i = i < last ? i + 1 : first;
                    }
                } else {
                    i = j;
                }
                in.setVector(out);
                lengthIn = lengthOut;
            }
            j = j < last ? j + 1 : first;
        }
    }

    /** Sends every contour to the sink as lines, conic arcs and cubic arcs. */
    public void decompose(final FTOutlineSink sink) throws FTException {
        int last = -1;
        for (int contour = 0; contour < this.numContours; contour++) {
            final int first = last + 1;
            last = this.contours[contour];
            if (last < first || last >= this.numPoints) {
                throw new FTException("Invalid outline contour");
            }
            this.decomposeContour(sink, first, last);
        }
    }

    private void decomposeContour(final FTOutlineSink sink, final int first, final int last) throws FTException {
        int limit = last;
        int startX = this.x[first];
        int startY = this.y[first];
        int point = first;
        int tag = this.tags[first];

        if (tag == FTOutline.TAG_CUBIC) {
            throw new FTException("Outline contour starts with a cubic control point");
        }
        if (tag == FTOutline.TAG_CONIC) {
            if (this.tags[last] == FTOutline.TAG_ON) {
                startX = this.x[last];
                startY = this.y[last];
                limit--;
            } else {
                startX = (startX + this.x[last]) / 2;
                startY = (startY + this.y[last]) / 2;
            }
            point--;
        }

        sink.beginContour(startX, startY);

        while (point < limit) {
            point++;
            tag = this.tags[point];
            if (tag == FTOutline.TAG_ON) {
                sink.lineTo(this.x[point], this.y[point]);
            } else if (tag == FTOutline.TAG_CONIC) {
                int controlX = this.x[point];
                int controlY = this.y[point];
                boolean open = true;
                while (open && point < limit) {
                    point++;
                    final int px = this.x[point];
                    final int py = this.y[point];
                    tag = this.tags[point];
                    if (tag == FTOutline.TAG_ON) {
                        sink.conicTo(controlX, controlY, px, py);
                        open = false;
                    } else if (tag == FTOutline.TAG_CONIC) {
                        sink.conicTo(controlX, controlY, (controlX + px) / 2, (controlY + py) / 2);
                        controlX = px;
                        controlY = py;
                    } else {
                        throw new FTException("Outline mixes conic and cubic control points");
                    }
                }
                if (open) {
                    sink.conicTo(controlX, controlY, startX, startY);
                    sink.endContour(startX, startY, false);
                    return;
                }
            } else {
                if (point + 1 > limit || this.tags[point + 1] != FTOutline.TAG_CUBIC) {
                    throw new FTException("Outline has a single cubic control point");
                }
                final int control = point;
                point += 2;
                if (point > limit) {
                    sink.cubicTo(this.x[control], this.y[control], this.x[control + 1], this.y[control + 1],
                        startX, startY);
                    sink.endContour(startX, startY, false);
                    return;
                }
                int px = this.x[point];
                int py = this.y[point];
                tag = this.tags[point];
                if (tag == FTOutline.TAG_CONIC) {
                    throw new FTException("Outline mixes conic and cubic control points");
                }
                if (tag == FTOutline.TAG_CUBIC) {
                    px = (this.x[control + 1] + px) / 2;
                    py = (this.y[control + 1] + py) / 2;
                    point--;
                }
                sink.cubicTo(this.x[control], this.y[control], this.x[control + 1], this.y[control + 1], px, py);
            }
        }
        sink.endContour(startX, startY, true);
    }
}
