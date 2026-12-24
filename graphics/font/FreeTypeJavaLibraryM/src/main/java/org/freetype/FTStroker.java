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
 * Strokes the closed contours of a glyph outline. Port of src/base/ftstroke.c.
 * Line caps are not included since glyph contours are always closed.
 */
public class FTStroker implements FTOutlineSink {

    public static final int LINEJOIN_ROUND = 0;
    public static final int LINEJOIN_BEVEL = 1;
    public static final int LINEJOIN_MITER_VARIABLE = 2;
    public static final int LINEJOIN_MITER_FIXED = 3;

    private static final int SMALL_CONIC_THRESHOLD = FTTrigon.ANGLE_PI / 6;
    private static final int SMALL_CUBIC_THRESHOLD = FTTrigon.ANGLE_PI / 8;
    private static final int MAX_INTERSECT_ANGLE = 0x59C000;

    private final FTStrokeBorder[] borders = {new FTStrokeBorder(), new FTStrokeBorder()};

    private final int radius;
    private final int savedLineJoin;
    private final int miterLimit;
    private final boolean handleWideStrokes;

    private int lineJoin;

    private int angleIn;
    private int angleOut;
    private final FTVector center = new FTVector();
    private int lineLength;
    private boolean firstPoint;
    private int subpathAngle;
    private int subpathLineLength;

    private final int[] arcX = new int[37];
    private final int[] arcY = new int[37];

    private int arcAngleIn;
    private int arcAngleMid;
    private int arcAngleOut;

    /**
     * @param radius half of the stroke width in 26.6 pixels
     * @param lineJoin one of the LINEJOIN values
     * @param miterLimit 16.16 limit for the miter line joins
     */
    public FTStroker(final int radius, final int lineJoin, final int miterLimit) {
        this.radius = radius;
        this.lineJoin = lineJoin;
        this.savedLineJoin = lineJoin;
        this.miterLimit = Math.max(miterLimit, 0x10000);
        this.handleWideStrokes = lineJoin != FTStroker.LINEJOIN_ROUND;
    }

    private void parse(final FTOutline outline) throws FTException {
        this.borders[0].reset();
        this.borders[1].reset();
        outline.decompose(this);
    }

    /** Returns the outline of the stroke, a band on both sides of the glyph edge. */
    public FTOutline stroke(final FTOutline outline) throws FTException {
        this.parse(outline);
        final FTOutline result = this.borders[0].path.copy();
        result.append(this.borders[1].path);
        return result;
    }

    /** Returns the glyph grown by the radius, or shrunk when inside is set. */
    public FTOutline strokeBorder(final FTOutline outline, final boolean inside) throws FTException {
        this.parse(outline);
        final boolean trueType = outline.getOrientation() == FTOutline.ORIENTATION_TRUETYPE;
        return this.borders[trueType != inside ? 0 : 1].path.copy();
    }

    private static int sideToRotate(final int side) {
        return FTTrigon.ANGLE_PI2 - side * FTTrigon.ANGLE_PI;
    }

    private static int angleMean(final int angle1, final int angle2) {
        return angle1 + FTTrigon.angleDiff(angle1, angle2) / 2;
    }

    /** Point at the given distance and direction from the center. */
    private FTVector fromCenter(final int length, final int angle) {
        final FTVector vector = new FTVector();
        FTTrigon.fromPolar(vector, length, angle);
        vector.x += this.center.x;
        vector.y += this.center.y;
        return vector;
    }

    private void arcTo(final int side) {
        final int rotate = FTStroker.sideToRotate(side);
        int total = FTTrigon.angleDiff(this.angleIn, this.angleOut);
        if (total == FTTrigon.ANGLE_PI) {
            total = -rotate * 2;
        }
        this.borders[side].arcTo(this.center, this.radius, this.angleIn + rotate, total);
        this.borders[side].movable = false;
    }

    private void inside(final int side, final int length) {
        final FTStrokeBorder border = this.borders[side];
        final int rotate = FTStroker.sideToRotate(side);
        final int theta = FTTrigon.angleDiff(this.angleIn, this.angleOut) / 2;
        final FTVector sigma = new FTVector();
        boolean intersect = false;

        if (border.movable && length != 0
            && theta <= FTStroker.MAX_INTERSECT_ANGLE && theta >= -FTStroker.MAX_INTERSECT_ANGLE) {
            FTTrigon.unit(sigma, theta);
            final int minLength = Math.abs(FTCalc.mulDiv(this.radius, sigma.y, sigma.x));
            intersect = minLength != 0 && this.lineLength >= minLength && length >= minLength;
        }

        FTVector delta;
        if (intersect) {
            delta = this.fromCenter(FTCalc.divFix(this.radius, sigma.x), this.angleIn + theta + rotate);
        } else {
            delta = this.fromCenter(this.radius, this.angleOut + rotate);
            border.movable = false;
        }
        border.lineTo(delta.x, delta.y, false);
    }

    private void outside(final int side, final int length) {
        if (this.lineJoin == FTStroker.LINEJOIN_ROUND) {
            this.arcTo(side);
            return;
        }

        final FTStrokeBorder border = this.borders[side];
        final int rotate = FTStroker.sideToRotate(side);
        final boolean fixedBevel = this.lineJoin != FTStroker.LINEJOIN_MITER_VARIABLE;
        boolean bevel = this.lineJoin == FTStroker.LINEJOIN_BEVEL;
        final FTVector sigma = new FTVector();
        int theta = 0;
        int phi = 0;

        if (!bevel) {
            theta = FTTrigon.angleDiff(this.angleIn, this.angleOut) / 2;
            if (theta == FTTrigon.ANGLE_PI2) {
                theta = -rotate;
            }
            phi = this.angleIn + theta + rotate;
            FTTrigon.fromPolar(sigma, this.miterLimit, theta);
            if (sigma.x < 0x10000 && (fixedBevel || Math.abs(theta) > 57)) {
                bevel = true;
            }
        }

        FTVector delta;
        if (bevel && fixedBevel) {
            delta = this.fromCenter(this.radius, this.angleOut + rotate);
            border.movable = false;
            border.lineTo(delta.x, delta.y, false);
            return;
        }
        if (bevel) {
            final FTVector middle = new FTVector();
            FTTrigon.fromPolar(middle, FTCalc.mulFix(this.radius, this.miterLimit), phi);
            final int coefficient = FTCalc.divFix(0x10000 - sigma.x, sigma.y);
            final int deltaX = FTCalc.mulFix(middle.y, coefficient);
            final int deltaY = FTCalc.mulFix(-middle.x, coefficient);
            middle.x += this.center.x;
            middle.y += this.center.y;
            border.lineTo(middle.x + deltaX, middle.y + deltaY, false);
            border.lineTo(middle.x - deltaX, middle.y - deltaY, false);
        } else {
            delta = this.fromCenter(FTCalc.mulDiv(this.radius, this.miterLimit, sigma.x), phi);
            border.lineTo(delta.x, delta.y, false);
        }
        if (length == 0) {
            delta = this.fromCenter(this.radius, this.angleOut + rotate);
            border.lineTo(delta.x, delta.y, false);
        }
    }

    private void processCorner(final int length) {
        final int turn = FTTrigon.angleDiff(this.angleIn, this.angleOut);
        if (turn == 0) {
            return;
        }
        final int insideSide = turn < 0 ? 1 : 0;
        this.inside(insideSide, length);
        this.outside(1 - insideSide, length);
    }

    private void subpathStart(final int startAngle, final int length) {
        final FTVector delta = new FTVector();
        FTTrigon.fromPolar(delta, this.radius, startAngle + FTTrigon.ANGLE_PI2);
        this.borders[0].moveTo(this.center.x + delta.x, this.center.y + delta.y);
        this.borders[1].moveTo(this.center.x - delta.x, this.center.y - delta.y);
        this.subpathAngle = startAngle;
        this.firstPoint = false;
        this.subpathLineLength = length;
    }

    public void beginContour(final int x, final int y) {
        this.firstPoint = true;
        this.center.set(x, y);
        this.angleIn = 0;
    }

    public void lineTo(final int x, final int y) {
        final int deltaX = x - this.center.x;
        final int deltaY = y - this.center.y;
        if (deltaX == 0 && deltaY == 0) {
            return;
        }
        final int length = FTTrigon.length(deltaX, deltaY);
        final int angle = FTTrigon.atan2(deltaX, deltaY);
        final FTVector delta = new FTVector();
        FTTrigon.fromPolar(delta, this.radius, angle + FTTrigon.ANGLE_PI2);
        if (this.firstPoint) {
            this.subpathStart(angle, length);
        } else {
            this.angleOut = angle;
            this.processCorner(length);
        }
        this.borders[0].lineTo(x + delta.x, y + delta.y, true);
        this.borders[1].lineTo(x - delta.x, y - delta.y, true);
        this.angleIn = angle;
        this.center.set(x, y);
        this.lineLength = length;
    }

    private int arcAngle(final int arc, final int from, final int to) {
        return FTTrigon.atan2(this.arcX[arc + to] - this.arcX[arc + from], this.arcY[arc + to] - this.arcY[arc + from]);
    }

    private boolean isClose(final int arc, final int from, final int to) {
        return FTStrokeBorder.isSmall(this.arcX[arc + to] - this.arcX[arc + from])
            && FTStrokeBorder.isSmall(this.arcY[arc + to] - this.arcY[arc + from]);
    }

    private boolean isConicSmallEnough(final int arc) {
        final boolean close1 = this.isClose(arc, 2, 1);
        final boolean close2 = this.isClose(arc, 1, 0);
        if (!close1) {
            this.arcAngleIn = this.arcAngle(arc, 2, 1);
            this.arcAngleOut = this.arcAngleIn;
        }
        if (!close2) {
            this.arcAngleOut = this.arcAngle(arc, 1, 0);
            if (close1) {
                this.arcAngleIn = this.arcAngleOut;
            }
        }
        return Math.abs(FTTrigon.angleDiff(this.arcAngleIn, this.arcAngleOut)) < FTStroker.SMALL_CONIC_THRESHOLD;
    }

    private boolean isCubicSmallEnough(final int arc) {
        final boolean close1 = this.isClose(arc, 3, 2);
        final boolean close2 = this.isClose(arc, 2, 1);
        final boolean close3 = this.isClose(arc, 1, 0);
        final int angle1 = close1 ? 0 : this.arcAngle(arc, 3, 2);
        final int angle2 = close2 ? 0 : this.arcAngle(arc, 2, 1);
        final int angle3 = close3 ? 0 : this.arcAngle(arc, 1, 0);

        if (!close1) {
            this.arcAngleIn = angle1;
        } else if (!close2) {
            this.arcAngleIn = angle2;
        } else if (!close3) {
            this.arcAngleIn = angle3;
        }
        if (!close3) {
            this.arcAngleOut = angle3;
        } else if (!close2) {
            this.arcAngleOut = angle2;
        } else if (!close1) {
            this.arcAngleOut = angle1;
        }
        if (!close2) {
            this.arcAngleMid = angle2;
        } else if (!close1 && !close3) {
            this.arcAngleMid = FTStroker.angleMean(angle1, angle3);
        } else if (!close1 || !close3) {
            this.arcAngleMid = this.arcAngleIn;
        }
        return Math.abs(FTTrigon.angleDiff(this.arcAngleIn, this.arcAngleMid)) < FTStroker.SMALL_CUBIC_THRESHOLD
            && Math.abs(FTTrigon.angleDiff(this.arcAngleMid, this.arcAngleOut)) < FTStroker.SMALL_CUBIC_THRESHOLD;
    }

    private static void splitConic(final int[] base, final int offset) {
        base[offset + 4] = base[offset + 2];
        final int a = base[offset] + base[offset + 1];
        final int b = base[offset + 1] + base[offset + 2];
        base[offset + 3] = b >> 1;
        base[offset + 2] = (a + b) >> 2;
        base[offset + 1] = a >> 1;
    }

    private void joinArc(final boolean firstArc, final int threshold, final int startIndex) {
        if (firstArc) {
            if (this.firstPoint) {
                this.subpathStart(this.arcAngleIn, 0);
            } else {
                this.angleOut = this.arcAngleIn;
                this.processCorner(0);
            }
        } else if (Math.abs(FTTrigon.angleDiff(this.angleIn, this.arcAngleIn)) > threshold / 4) {
            this.center.set(this.arcX[startIndex], this.arcY[startIndex]);
            this.angleOut = this.arcAngleIn;
            this.lineJoin = FTStroker.LINEJOIN_ROUND;
            this.processCorner(0);
            this.lineJoin = this.savedLineJoin;
        }
    }

    private FTVector fromArcPoint(final int index, final int length, final int angle) {
        final FTVector vector = new FTVector();
        FTTrigon.fromPolar(vector, length, angle);
        vector.x += this.arcX[index];
        vector.y += this.arcY[index];
        return vector;
    }

    /**
     * Handles a border whose radius is larger than the radius of curvature. It
     * goes to the intersection point and leaves the border at the end point.
     */
    private boolean startNegativeSector(final FTStrokeBorder border, final FTVector end, final int arc, final int last) {
        final int startX = border.lastX();
        final int startY = border.lastY();
        final int alpha0 = this.arcAngle(arc, last, 0);
        final int alpha1 = FTTrigon.atan2(end.x - startX, end.y - startY);
        if (Math.abs(FTTrigon.angleDiff(alpha0, alpha1)) <= FTTrigon.ANGLE_PI / 2) {
            return false;
        }
        final int beta = FTTrigon.atan2(this.arcX[arc + last] - startX, this.arcY[arc + last] - startY);
        final int gamma = FTTrigon.atan2(this.arcX[arc] - end.x, this.arcY[arc] - end.y);
        final int length = FTTrigon.length(end.x - startX, end.y - startY);
        final int sinA = Math.abs(FTTrigon.sin(alpha1 - gamma));
        final int sinB = Math.abs(FTTrigon.sin(beta - gamma));
        final FTVector delta = new FTVector();
        FTTrigon.fromPolar(delta, FTCalc.mulDiv(length, sinA, sinB), beta);
        border.movable = false;
        border.lineTo(delta.x + startX, delta.y + startY, false);
        border.lineTo(end.x, end.y, false);
        return true;
    }

    public void conicTo(final int controlX, final int controlY, final int x, final int y) {
        this.arcX[0] = x;
        this.arcY[0] = y;
        this.arcX[1] = controlX;
        this.arcY[1] = controlY;
        this.arcX[2] = this.center.x;
        this.arcY[2] = this.center.y;
        if (this.isClose(0, 2, 1) && this.isClose(0, 1, 0)) {
            this.center.set(x, y);
            return;
        }

        boolean firstArc = true;
        int arc = 0;
        while (arc >= 0) {
            this.arcAngleIn = this.angleIn;
            this.arcAngleOut = this.angleIn;
            if (arc < 30 && !this.isConicSmallEnough(arc)) {
                if (this.firstPoint) {
                    this.angleIn = this.arcAngleIn;
                }
                FTStroker.splitConic(this.arcX, arc);
                FTStroker.splitConic(this.arcY, arc);
                arc += 2;
            } else {
                final int curveIn = this.arcAngleIn;
                final int curveOut = this.arcAngleOut;
                this.joinArc(firstArc, FTStroker.SMALL_CONIC_THRESHOLD, arc + 2);
                firstArc = false;

                final int theta = FTTrigon.angleDiff(curveIn, curveOut) / 2;
                final int length = FTCalc.divFix(this.radius, FTTrigon.cos(theta));
                for (int side = 0; side <= 1; side++) {
                    final FTStrokeBorder border = this.borders[side];
                    final int rotate = FTStroker.sideToRotate(side);
                    final FTVector control = this.fromArcPoint(arc + 1, length, curveIn + theta + rotate);
                    final FTVector end = this.fromArcPoint(arc, this.radius, curveOut + rotate);
                    final int startX = border.lastX();
                    final int startY = border.lastY();
                    if (this.handleWideStrokes && this.startNegativeSector(border, end, arc, 2)) {
                        border.conicTo(control, startX, startY);
                        border.lineTo(end.x, end.y, false);
                    } else {
                        border.conicTo(control, end.x, end.y);
                    }
                }
                this.angleIn = curveOut;
                arc -= 2;
            }
        }
        this.center.set(x, y);
        this.lineLength = 0;
    }

    public void cubicTo(final int control1X, final int control1Y, final int control2X, final int control2Y,
        final int x, final int y) {
        this.arcX[0] = x;
        this.arcY[0] = y;
        this.arcX[1] = control2X;
        this.arcY[1] = control2Y;
        this.arcX[2] = control1X;
        this.arcY[2] = control1Y;
        this.arcX[3] = this.center.x;
        this.arcY[3] = this.center.y;
        if (this.isClose(0, 3, 2) && this.isClose(0, 2, 1) && this.isClose(0, 1, 0)) {
            this.center.set(x, y);
            return;
        }

        boolean firstArc = true;
        int arc = 0;
        while (arc >= 0) {
            this.arcAngleIn = this.angleIn;
            this.arcAngleMid = this.angleIn;
            this.arcAngleOut = this.angleIn;
            if (arc < 32 && arc + 6 < this.arcX.length && !this.isCubicSmallEnough(arc)) {
                if (this.firstPoint) {
                    this.angleIn = this.arcAngleIn;
                }
                FTGrayRaster.splitCubic(this.arcX, arc);
                FTGrayRaster.splitCubic(this.arcY, arc);
                arc += 3;
            } else {
                final int curveIn = this.arcAngleIn;
                final int curveMid = this.arcAngleMid;
                final int curveOut = this.arcAngleOut;
                this.joinArc(firstArc, FTStroker.SMALL_CUBIC_THRESHOLD, arc + 3);
                firstArc = false;

                final int theta1 = FTTrigon.angleDiff(curveIn, curveMid) / 2;
                final int theta2 = FTTrigon.angleDiff(curveMid, curveOut) / 2;
                final int phi1 = FTStroker.angleMean(curveIn, curveMid);
                final int phi2 = FTStroker.angleMean(curveMid, curveOut);
                final int length1 = FTCalc.divFix(this.radius, FTTrigon.cos(theta1));
                final int length2 = FTCalc.divFix(this.radius, FTTrigon.cos(theta2));
                for (int side = 0; side <= 1; side++) {
                    final FTStrokeBorder border = this.borders[side];
                    final int rotate = FTStroker.sideToRotate(side);
                    final FTVector control1 = this.fromArcPoint(arc + 2, length1, phi1 + rotate);
                    final FTVector control2 = this.fromArcPoint(arc + 1, length2, phi2 + rotate);
                    final FTVector end = this.fromArcPoint(arc, this.radius, curveOut + rotate);
                    final int startX = border.lastX();
                    final int startY = border.lastY();
                    if (this.handleWideStrokes && this.startNegativeSector(border, end, arc, 3)) {
                        border.cubicTo(control2, control1, startX, startY);
                        border.lineTo(end.x, end.y, false);
                    } else {
                        border.cubicTo(control1, control2, end.x, end.y);
                    }
                }
                this.angleIn = curveOut;
                arc -= 3;
            }
        }
        this.center.set(x, y);
        this.lineLength = 0;
    }

    public void endContour(final int startX, final int startY, final boolean needsClosingLine) {
        if (this.firstPoint) {
            return;
        }
        if (!FTStrokeBorder.isSmall(this.center.x - startX) || !FTStrokeBorder.isSmall(this.center.y - startY)) {
            this.lineTo(startX, startY);
        }
        this.angleOut = this.subpathAngle;
        this.processCorner(this.subpathLineLength);
        this.borders[0].close(false);
        this.borders[1].close(true);
    }
}
