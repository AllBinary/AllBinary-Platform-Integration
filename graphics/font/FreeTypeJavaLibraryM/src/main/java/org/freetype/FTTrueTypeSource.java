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
 * Loads the outlines of the glyf table without hinting. Port of the glyph
 * loader in src/truetype/ttgload.c.
 */
class FTTrueTypeSource implements FTGlyphSource {

    private static final int ON_CURVE = 1;
    private static final int X_SHORT = 2;
    private static final int Y_SHORT = 4;
    private static final int REPEAT = 8;
    private static final int SAME_X = 16;
    private static final int SAME_Y = 32;
    private static final int OVERLAP_SIMPLE = 0x40;

    private static final int ARGS_ARE_WORDS = 1;
    private static final int ARGS_ARE_XY_VALUES = 2;
    private static final int WE_HAVE_A_SCALE = 8;
    private static final int MORE_COMPONENTS = 0x20;
    private static final int WE_HAVE_AN_XY_SCALE = 0x40;
    private static final int WE_HAVE_A_2X2 = 0x80;
    private static final int USE_MY_METRICS = 0x200;
    private static final int OVERLAP_COMPOUND = 0x400;
    private static final int SCALED_COMPONENT_OFFSET = 0x800;

    private static final int MAX_DEPTH = 32;
    /** Parts of one glyph including nested parts. */
    private static final int MAX_PARTS = 4096;

    private final FTStream stream;
    private final int glyfOffset;
    private final int glyfLength;
    private final int locaOffset;
    private final int locaLength;
    private final boolean longOffsets;
    private final int numGlyphs;
    private final FTHorizontalMetrics metrics;

    /** Origin and advance point of the last loaded glyph. */
    private int originX;
    private int parts;
    private int advanceX;

    FTTrueTypeSource(final FTStream stream, final int glyfOffset, final int glyfLength,
        final int locaOffset, final int locaLength, final boolean longOffsets, final int numGlyphs,
        final FTHorizontalMetrics metrics) {
        this.stream = stream;
        this.glyfOffset = glyfOffset;
        this.glyfLength = glyfLength;
        this.locaOffset = locaOffset;
        this.locaLength = locaLength;
        this.longOffsets = longOffsets;
        this.numGlyphs = numGlyphs;
        this.metrics = metrics;
    }

    public int getAdvance(final int glyphIndex) {
        return this.metrics.getAdvance(glyphIndex);
    }

    public FTGlyph load(final int glyphIndex, final int xScale, final int yScale) throws FTException {
        final FTOutline outline = new FTOutline();
        this.parts = 0;
        this.loadInto(outline, glyphIndex, xScale, yScale, 0);
        outline.translate(-this.originX, 0);
        final FTGlyph glyph = new FTGlyph(glyphIndex, outline);
        glyph.linearAdvance = this.metrics.getAdvance(glyphIndex);
        glyph.advance = this.advanceX - this.originX;
        return glyph;
    }

    private int location(final int index) {
        if (this.longOffsets) {
            return index * 4 + 4 <= this.locaLength ? this.stream.s32(this.locaOffset + index * 4) : this.glyfLength;
        }
        return index * 2 + 2 <= this.locaLength ? this.stream.u16(this.locaOffset + index * 2) * 2 : this.glyfLength;
    }

    private void setMetrics(final int glyphIndex, final int xMin, final int xScale) {
        final int origin = xMin - this.metrics.getLeftBearing(glyphIndex);
        this.originX = FTCalc.mulFix(origin, xScale);
        this.advanceX = FTCalc.mulFix(origin + this.metrics.getAdvance(glyphIndex), xScale);
    }

    private void loadInto(final FTOutline outline, final int glyphIndex, final int xScale, final int yScale,
        final int depth) throws FTException {
        this.parts++;
        if (depth > FTTrueTypeSource.MAX_DEPTH || this.parts > FTTrueTypeSource.MAX_PARTS) {
            throw new FTException("Composite glyph has too many parts");
        }
        if (glyphIndex < 0 || glyphIndex >= this.numGlyphs) {
            throw new FTException("Invalid glyph index");
        }
        this.setMetrics(glyphIndex, 0, xScale);
        final int start = this.location(glyphIndex);
        int end = this.location(glyphIndex + 1);
        if (start < 0 || start >= this.glyfLength) {
            return;
        }
        if (end < start || end > this.glyfLength) {
            end = this.glyfLength;
        }
        if (end - start < 10) {
            return;
        }
        final int position = this.glyfOffset + start;
        final int limit = this.glyfOffset + end;
        final int contourCount = this.stream.s16(position);
        if (contourCount != 0) {
            this.setMetrics(glyphIndex, this.stream.s16(position + 2), xScale);
        }
        if (contourCount > 0) {
            this.loadSimple(outline, position + 10, limit, contourCount, xScale, yScale);
        } else if (contourCount < 0) {
            this.loadComposite(outline, position + 10, limit, xScale, yScale, depth);
        }
    }

    private void loadSimple(final FTOutline outline, final int start, final int limit, final int contourCount,
        final int xScale, final int yScale) throws FTException {
        final int base = outline.numPoints;
        int position = start;
        if (position + contourCount * 2 + 2 > limit) {
            throw new FTException("Glyph contours are outside of the glyf table");
        }
        int count = 0;
        for (int index = 0; index < contourCount; index++) {
            final int last = this.stream.u16(position);
            position += 2;
            if (last < count) {
                throw new FTException("Glyph contours are not in order");
            }
            count = last + 1;
            outline.addContour(base + last);
        }
        position += 2 + this.stream.u16(position);

        final int total = base + count;
        outline.ensurePoints(total);
        final int[] flags = new int[count];
        int flagCount = 0;
        while (flagCount < count) {
            if (position >= limit) {
                throw new FTException("Glyph points are outside of the glyf table");
            }
            final int flag = this.stream.u8(position);
            position++;
            flags[flagCount] = flag;
            flagCount++;
            if ((flag & FTTrueTypeSource.REPEAT) != 0) {
                int repeat = this.stream.u8(position);
                position++;
                if (flagCount + repeat > count) {
                    throw new FTException("Glyph has too many point flags");
                }
                while (repeat > 0) {
                    flags[flagCount] = flag;
                    flagCount++;
                    repeat--;
                }
            }
        }

        position = this.readCoordinates(flags, outline.x, base, position, limit,
            FTTrueTypeSource.X_SHORT, FTTrueTypeSource.SAME_X, xScale);
        this.readCoordinates(flags, outline.y, base, position, limit,
            FTTrueTypeSource.Y_SHORT, FTTrueTypeSource.SAME_Y, yScale);
        for (int index = 0; index < count; index++) {
            outline.tags[base + index] = (flags[index] & FTTrueTypeSource.ON_CURVE) != 0
                ? FTOutline.TAG_ON : FTOutline.TAG_CONIC;
        }
        if (count > 0 && (flags[0] & FTTrueTypeSource.OVERLAP_SIMPLE) != 0) {
            outline.overlap = true;
        }
        outline.numPoints = total;
    }

    private int readCoordinates(final int[] flags, final int[] target, final int base, final int start,
        final int limit, final int shortFlag, final int sameFlag, final int scale) throws FTException {
        int position = start;
        int value = 0;
        for (int index = 0; index < flags.length; index++) {
            final boolean same = (flags[index] & sameFlag) != 0;
            if ((flags[index] & shortFlag) != 0) {
                final int delta = this.stream.u8(position);
                position++;
                value += same ? delta : -delta;
            } else if (!same) {
                value += this.stream.s16(position);
                position += 2;
            }
            target[base + index] = FTCalc.mulFix(value, scale);
        }
        if (position > limit) {
            throw new FTException("Glyph points are outside of the glyf table");
        }
        return position;
    }

    private void loadComposite(final FTOutline outline, final int start, final int limit,
        final int xScale, final int yScale, final int depth) throws FTException {
        final int startPoint = outline.numPoints;
        int position = start;
        int flags = FTTrueTypeSource.MORE_COMPONENTS;
        boolean first = true;
        while ((flags & FTTrueTypeSource.MORE_COMPONENTS) != 0) {
            if (position + 6 > limit) {
                throw new FTException("Composite glyph is outside of the glyf table");
            }
            flags = this.stream.u16(position);
            final int component = this.stream.u16(position + 2);
            position += 4;
            if (first && (flags & FTTrueTypeSource.OVERLAP_COMPOUND) != 0) {
                outline.overlap = true;
            }
            first = false;

            final boolean words = (flags & FTTrueTypeSource.ARGS_ARE_WORDS) != 0;
            final boolean offsets = (flags & FTTrueTypeSource.ARGS_ARE_XY_VALUES) != 0;
            int arg1;
            int arg2;
            if (words) {
                arg1 = offsets ? this.stream.s16(position) : this.stream.u16(position);
                arg2 = offsets ? this.stream.s16(position + 2) : this.stream.u16(position + 2);
                position += 4;
            } else {
                arg1 = offsets ? this.stream.s8(position) : this.stream.u8(position);
                arg2 = offsets ? this.stream.s8(position + 1) : this.stream.u8(position + 1);
                position += 2;
            }

            int xx = 0x10000;
            int xy = 0;
            int yx = 0;
            int yy = 0x10000;
            boolean transformed = true;
            if ((flags & FTTrueTypeSource.WE_HAVE_A_SCALE) != 0) {
                xx = this.stream.s16(position) * 4;
                yy = xx;
                position += 2;
            } else if ((flags & FTTrueTypeSource.WE_HAVE_AN_XY_SCALE) != 0) {
                xx = this.stream.s16(position) * 4;
                yy = this.stream.s16(position + 2) * 4;
                position += 4;
            } else if ((flags & FTTrueTypeSource.WE_HAVE_A_2X2) != 0) {
                xx = this.stream.s16(position) * 4;
                yx = this.stream.s16(position + 2) * 4;
                xy = this.stream.s16(position + 4) * 4;
                yy = this.stream.s16(position + 6) * 4;
                position += 8;
            } else {
                transformed = false;
            }

            final int basePoints = outline.numPoints;
            final int ownOriginX = this.originX;
            final int ownAdvanceX = this.advanceX;
            this.loadInto(outline, component, xScale, yScale, depth + 1);
            if ((flags & FTTrueTypeSource.USE_MY_METRICS) == 0) {
                this.originX = ownOriginX;
                this.advanceX = ownAdvanceX;
            }
            if (outline.numPoints != basePoints) {
                if (transformed) {
                    outline.transformFrom(basePoints, xx, xy, yx, yy);
                }
                int dx;
                int dy;
                if (offsets) {
                    dx = arg1;
                    dy = arg2;
                    if (transformed && (flags & FTTrueTypeSource.SCALED_COMPONENT_OFFSET) != 0) {
                        dx = FTCalc.mulFix(dx, FTTrigon.length(xx, xy));
                        dy = FTCalc.mulFix(dy, FTTrigon.length(yy, yx));
                    }
                    dx = FTCalc.mulFix(dx, xScale);
                    dy = FTCalc.mulFix(dy, yScale);
                } else {
                    final int parent = startPoint + arg1;
                    final int child = basePoints + arg2;
                    if (parent >= basePoints || child >= outline.numPoints) {
                        throw new FTException("Composite glyph has invalid anchor points");
                    }
                    dx = outline.x[parent] - outline.x[child];
                    dy = outline.y[parent] - outline.y[child];
                }
                outline.translateFrom(basePoints, dx, dy);
            }
        }
    }
}
