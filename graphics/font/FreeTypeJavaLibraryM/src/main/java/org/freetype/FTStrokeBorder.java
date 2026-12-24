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

/** One side of a stroke. Part of the port of src/base/ftstroke.c. */
class FTStrokeBorder {

    private static final int ARC_CUBIC_ANGLE = FTTrigon.ANGLE_PI / 2;

    static final int EPSILON = 2;

    final FTOutline path = new FTOutline();

    boolean movable;

    private int start = -1;

    static boolean isSmall(final int value) {
        return value > -FTStrokeBorder.EPSILON && value < FTStrokeBorder.EPSILON;
    }

    void reset() {
        this.path.clear();
        this.start = -1;
        this.movable = false;
    }

    int lastX() {
        return this.path.x[this.path.numPoints - 1];
    }

    int lastY() {
        return this.path.y[this.path.numPoints - 1];
    }

    private static void reverse(final int[] values, final int first, final int last) {
        int low = first;
        int high = last;
        while (low < high) {
            final int temp = values[low];
            values[low] = values[high];
            values[high] = temp;
            low++;
            high--;
        }
    }

    void close(final boolean reversed) {
        int count = this.path.numPoints;
        if (count <= this.start + 1) {
            this.path.numPoints = this.start;
        } else {
            count--;
            this.path.numPoints = count;
            this.path.x[this.start] = this.path.x[count];
            this.path.y[this.start] = this.path.y[count];
            this.path.tags[this.start] = this.path.tags[count];
            if (reversed) {
                FTStrokeBorder.reverse(this.path.x, this.start + 1, count - 1);
                FTStrokeBorder.reverse(this.path.y, this.start + 1, count - 1);
                FTStrokeBorder.reverse(this.path.tags, this.start + 1, count - 1);
            }
            this.path.addContour(count - 1);
        }
        this.start = -1;
        this.movable = false;
    }

    void moveTo(final int x, final int y) {
        if (this.start >= 0) {
            this.close(false);
        }
        this.start = this.path.numPoints;
        this.movable = false;
        this.lineTo(x, y, false);
    }

    void lineTo(final int x, final int y, final boolean isMovable) {
        final int count = this.path.numPoints;
        if (this.movable) {
            this.path.x[count - 1] = x;
            this.path.y[count - 1] = y;
        } else {
            if (count > this.start && count > 0
                && FTStrokeBorder.isSmall(this.lastX() - x) && FTStrokeBorder.isSmall(this.lastY() - y)) {
                return;
            }
            this.path.addPoint(x, y, FTOutline.TAG_ON);
        }
        this.movable = isMovable;
    }

    void conicTo(final FTVector control, final int x, final int y) {
        this.path.addPoint(control.x, control.y, FTOutline.TAG_CONIC);
        this.path.addPoint(x, y, FTOutline.TAG_ON);
        this.movable = false;
    }

    void cubicTo(final FTVector control1, final FTVector control2, final int x, final int y) {
        this.path.addPoint(control1.x, control1.y, FTOutline.TAG_CUBIC);
        this.path.addPoint(control2.x, control2.y, FTOutline.TAG_CUBIC);
        this.path.addPoint(x, y, FTOutline.TAG_ON);
        this.movable = false;
    }

    void arcTo(final FTVector center, final int radius, final int angleStart, final int angleDiff) {
        int arcs = 1;
        while (angleDiff > FTStrokeBorder.ARC_CUBIC_ANGLE * arcs
            || -angleDiff > FTStrokeBorder.ARC_CUBIC_ANGLE * arcs) {
            arcs++;
        }
        int coefficient = FTTrigon.tan(angleDiff / (4 * arcs));
        coefficient += coefficient / 3;

        final FTVector a0 = new FTVector();
        final FTVector a1 = new FTVector();
        final FTVector a2 = new FTVector();
        final FTVector a3 = new FTVector();
        FTTrigon.fromPolar(a0, radius, angleStart);
        a1.x = FTCalc.mulFix(-a0.y, coefficient);
        a1.y = FTCalc.mulFix(a0.x, coefficient);
        a0.x += center.x;
        a0.y += center.y;
        a1.x += a0.x;
        a1.y += a0.y;

        for (int index = 1; index <= arcs; index++) {
            FTTrigon.fromPolar(a3, radius, angleStart + index * angleDiff / arcs);
            a2.x = FTCalc.mulFix(a3.y, coefficient);
            a2.y = FTCalc.mulFix(-a3.x, coefficient);
            a3.x += center.x;
            a3.y += center.y;
            a2.x += a3.x;
            a2.y += a3.y;
            this.cubicTo(a1, a2, a3.x, a3.y);
            a1.x = a3.x - a2.x + a3.x;
            a1.y = a3.y - a2.y + a3.y;
        }
    }
}
