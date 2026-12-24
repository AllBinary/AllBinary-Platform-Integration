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
 * Loads the outlines of a CFF table without hinting. The charstrings are
 * interpreted in 16.16 font units, like src/psaux/psintrp.c does.
 */
class FTCffSource implements FTGlyphSource {

    private final FTStream stream;
    private final FTHorizontalMetrics metrics;
    private final int unitsPerEm;
    private final FTCffIndex globalSubrs;
    private final FTCffIndex charStrings;

    private final boolean cidKeyed;
    private final int fdSelect;

    /** One entry for each font dictionary. Fonts that are not CID keyed have one. */
    private final int[] localSubrs;
    private final int[] defaultWidths;
    private final int[] nominalWidths;
    private final int[][] matrices;

    FTCffSource(final FTStream stream, final int base, final int unitsPerEm,
        final FTHorizontalMetrics metrics) throws FTException {
        this.stream = stream;
        this.metrics = metrics;
        this.unitsPerEm = unitsPerEm;
        final FTCffIndex names = new FTCffIndex(stream, base + stream.u8(base + 2));
        final FTCffIndex topDicts = new FTCffIndex(stream, names.end);
        final FTCffIndex strings = new FTCffIndex(stream, topDicts.end);
        this.globalSubrs = new FTCffIndex(stream, strings.end);
        if (topDicts.count == 0) {
            throw new FTException("CFF table does not have a font");
        }

        final FTCffDict top = new FTCffDict(stream, topDicts.start(0), topDicts.start(1));
        final int charStringsOffset = top.getInt(FTCffDict.CHARSTRINGS, 0, 0);
        if (charStringsOffset == 0 || top.getInt(FTCffDict.CHARSTRING_TYPE, 0, 2) != 2) {
            throw new FTException("CFF table does not have type 2 charstrings");
        }
        this.charStrings = new FTCffIndex(stream, base + charStringsOffset);
        final double[] topMatrix = top.get(FTCffDict.FONT_MATRIX);
        this.cidKeyed = top.get(FTCffDict.ROS).length > 0;

        int fontCount = 1;
        FTCffIndex fonts = topDicts;
        if (this.cidKeyed) {
            this.fdSelect = base + top.getInt(FTCffDict.FD_SELECT, 0, 0);
            fonts = new FTCffIndex(stream, base + top.getInt(FTCffDict.FD_ARRAY, 0, 0));
            fontCount = fonts.count;
        } else {
            this.fdSelect = 0;
        }
        this.localSubrs = new int[fontCount];
        this.defaultWidths = new int[fontCount];
        this.nominalWidths = new int[fontCount];
        this.matrices = new int[fontCount][];
        for (int index = 0; index < fontCount; index++) {
            final FTCffDict font = new FTCffDict(stream, fonts.start(index), fonts.start(index + 1));
            double[] matrix = topMatrix;
            if (this.cidKeyed) {
                matrix = FTCffSource.concat(font.get(FTCffDict.FONT_MATRIX), topMatrix);
            }
            this.matrices[index] = this.toFixedMatrix(matrix);
            final int size = font.getInt(FTCffDict.PRIVATE, 0, 0);
            final int offset = font.getInt(FTCffDict.PRIVATE, 1, 0);
            final FTCffDict privateDict = new FTCffDict(stream, base + offset, base + offset + size);
            final int subrs = privateDict.getInt(FTCffDict.SUBRS, 0, 0);
            this.localSubrs[index] = subrs == 0 ? -1 : base + offset + subrs;
            this.defaultWidths[index] = privateDict.getInt(FTCffDict.DEFAULT_WIDTH, 0, 0);
            this.nominalWidths[index] = privateDict.getInt(FTCffDict.NOMINAL_WIDTH, 0, 0);
        }
    }

    private static double[] concat(final double[] a, final double[] b) {
        if (a.length < 6) {
            return b;
        }
        if (b.length < 6) {
            return a;
        }
        final double[] result = {
            a[0] * b[0] + a[1] * b[2],
            a[0] * b[1] + a[1] * b[3],
            a[2] * b[0] + a[3] * b[2],
            a[2] * b[1] + a[3] * b[3],
            a[4] * b[0] + a[5] * b[2] + b[4],
            a[4] * b[1] + a[5] * b[3] + b[5]
        };
        return result;
    }

    /** Matrix from charstring units to font units, empty when they are the same. */
    private int[] toFixedMatrix(final double[] matrix) {
        final int[] result = {0x10000, 0, 0, 0x10000, 0, 0};
        boolean identity = true;
        if (matrix.length >= 6) {
            for (int index = 0; index < 6; index++) {
                final double scale = index < 4 ? 65536.0 : 1.0;
                final int value = (int) Math.floor(matrix[index] * this.unitsPerEm * scale + 0.5);
                // Matrices such as 0.000488281 are rounded in the font.
                if (Math.abs(value - result[index]) > 8 || index >= 4) {
                    identity = identity && value == result[index];
                    result[index] = value;
                }
            }
        }
        return identity ? new int[0] : result;
    }

    private int getFontIndex(final int glyphIndex) {
        if (!this.cidKeyed) {
            return 0;
        }
        int font = 0;
        final int format = this.stream.u8(this.fdSelect);
        if (format == 0) {
            font = this.stream.u8(this.fdSelect + 1 + glyphIndex);
        } else if (format == 3) {
            int low = 0;
            int high = this.stream.u16(this.fdSelect + 1) - 1;
            while (low < high) {
                final int middle = (low + high + 1) >>> 1;
                if (this.stream.u16(this.fdSelect + 3 + middle * 3) <= glyphIndex) {
                    low = middle;
                } else {
                    high = middle - 1;
                }
            }
            font = this.stream.u8(this.fdSelect + 3 + low * 3 + 2);
        }
        return Math.min(font, this.localSubrs.length - 1);
    }

    private FTCharString interpret(final int glyphIndex) throws FTException {
        if (glyphIndex < 0 || glyphIndex >= this.charStrings.count) {
            throw new FTException("Invalid glyph index");
        }
        final int font = this.getFontIndex(glyphIndex);
        FTCffIndex subrs = null;
        if (this.localSubrs[font] >= 0) {
            subrs = new FTCffIndex(this.stream, this.localSubrs[font]);
        }
        final FTCharString charString = new FTCharString(this.stream, this.globalSubrs, subrs);
        charString.run(this.charStrings.start(glyphIndex), this.charStrings.start(glyphIndex + 1), 0);
        charString.finish();
        return charString;
    }

    public int getAdvance(final int glyphIndex) {
        if (!this.metrics.isEmpty()) {
            return this.metrics.getAdvance(glyphIndex);
        }
        final int font = this.getFontIndex(glyphIndex);
        try {
            final FTCharString charString = this.interpret(glyphIndex);
            return charString.hasWidth
                ? this.nominalWidths[font] + (charString.width >> 16) : this.defaultWidths[font];
        } catch (FTException e) {
            return this.defaultWidths[font];
        }
    }

    public FTGlyph load(final int glyphIndex, final int xScale, final int yScale) throws FTException {
        final FTOutline outline = this.interpret(glyphIndex).outline;
        final int[] matrix = this.matrices[this.getFontIndex(glyphIndex)];
        if (matrix.length > 0) {
            outline.transformFrom(0, matrix[0], matrix[2], matrix[1], matrix[3]);
            outline.translate(matrix[4], matrix[5]);
        }
        outline.scale(xScale, yScale);
        final FTGlyph glyph = new FTGlyph(glyphIndex, outline);
        glyph.linearAdvance = this.getAdvance(glyphIndex);
        glyph.advance = FTCalc.mulFix(glyph.linearAdvance, xScale);
        return glyph;
    }
}
