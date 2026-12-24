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
 * A font face of a TrueType or OpenType file, .ttf, .otf or .ttc, at one size.
 *
 * Glyphs are loaded without hinting, like FT_LOAD_NO_HINTING. Sizes and metrics
 * are 26.6 pixels unless noted.
 */
public class FTFace {

    private static final int TAG_TTCF = 0x74746366;
    private static final int TAG_OTTO = 0x4F54544F;
    private static final int TAG_TRUE = 0x74727565;
    private static final int VERSION_1 = 0x00010000;

    private static final int TAG_CFF = 0x43464620;
    private static final int TAG_CMAP = 0x636D6170;
    private static final int TAG_GLYF = 0x676C7966;
    private static final int TAG_GPOS = 0x47504F53;
    private static final int TAG_HEAD = 0x68656164;
    private static final int TAG_HHEA = 0x68686561;
    private static final int TAG_HMTX = 0x686D7478;
    private static final int TAG_KERN = 0x6B65726E;
    private static final int TAG_LOCA = 0x6C6F6361;
    private static final int TAG_MAXP = 0x6D617870;
    private static final int TAG_NAME = 0x6E616D65;
    private static final int TAG_OS2 = 0x4F532F32;
    private static final int TAG_POST = 0x706F7374;

    private final FTStream stream;
    private final int directory;
    private final FTGlyphSource source;
    private final FTCharMap charMap;
    private final FTKerning kerning;

    private final FTHorizontalMetrics metrics;

    public final int numGlyphs;
    public final int unitsPerEm;

    /** Font units. The descender is negative below the baseline. */
    public final int ascender;
    public final int descender;
    public final int height;
    public final int maxAdvanceWidth;
    public final int underlinePosition;
    public final int underlineThickness;

    public final boolean bold;
    public final boolean italic;
    public final String familyName;
    public final String styleName;

    private int ppem;
    private int xScale = 0x10000;
    private int yScale = 0x10000;

    public FTFace(final byte[] data) throws FTException {
        this(data, 0);
    }

    /**
     * @param data the whole font file. It is not copied.
     * @param faceIndex index of the face in a font collection, else 0
     */
    public FTFace(final byte[] data, final int faceIndex) throws FTException {
        this.stream = new FTStream(data);
        this.directory = FTFace.findDirectory(this.stream, faceIndex);

        final int head = this.requireTable(FTFace.TAG_HEAD);
        final int maxp = this.requireTable(FTFace.TAG_MAXP);
        final int hhea = this.requireTable(FTFace.TAG_HHEA);
        this.unitsPerEm = this.stream.u16(head + 18);
        if (this.unitsPerEm == 0) {
            throw new FTException("Font does not have units per em");
        }
        this.numGlyphs = this.stream.u16(maxp + 4);
        this.maxAdvanceWidth = this.stream.s16(hhea + 10);

        this.metrics = new FTHorizontalMetrics(this.stream,
            this.getTableOffset(FTFace.TAG_HMTX), this.getTableLength(FTFace.TAG_HMTX), this.stream.u16(hhea + 34));

        final int os2 = this.getTableOffset(FTFace.TAG_OS2);
        final boolean hasOs2 = this.getTableLength(FTFace.TAG_OS2) >= 78;
        final int selection = hasOs2 ? this.stream.u16(os2 + 62) : 0;
        int newAscender = this.stream.s16(hhea + 4);
        int newDescender = this.stream.s16(hhea + 6);
        int newHeight = newAscender - newDescender + this.stream.s16(hhea + 8);
        if (hasOs2) {
            final int typoAscender = this.stream.s16(os2 + 68);
            final int typoDescender = this.stream.s16(os2 + 70);
            final boolean noMetrics = newAscender == 0 && newDescender == 0;
            if ((selection & 128) != 0 || (noMetrics && (typoAscender != 0 || typoDescender != 0))) {
                newAscender = typoAscender;
                newDescender = typoDescender;
                newHeight = typoAscender - typoDescender + this.stream.s16(os2 + 72);
            } else if (noMetrics) {
                newAscender = this.stream.s16(os2 + 74);
                newDescender = -this.stream.s16(os2 + 76);
                newHeight = newAscender - newDescender;
            }
            this.bold = (selection & 32) != 0;
            this.italic = (selection & 513) != 0;
        } else {
            final int macStyle = this.stream.u16(head + 44);
            this.bold = (macStyle & 1) != 0;
            this.italic = (macStyle & 2) != 0;
        }
        this.ascender = newAscender;
        this.descender = newDescender;
        this.height = newHeight;

        final int post = this.getTableOffset(FTFace.TAG_POST);
        if (this.getTableLength(FTFace.TAG_POST) >= 12) {
            this.underlineThickness = this.stream.s16(post + 10);
            this.underlinePosition = this.stream.s16(post + 8) - this.underlineThickness / 2;
        } else {
            this.underlineThickness = 0;
            this.underlinePosition = 0;
        }

        this.familyName = this.getName(16, 1);
        this.styleName = this.getName(17, 2);
        this.charMap = new FTCharMap(this.stream,
            this.getTableOffset(FTFace.TAG_CMAP), this.getTableLength(FTFace.TAG_CMAP));
        this.kerning = new FTKerning(this.stream,
            this.getTableOffset(FTFace.TAG_KERN), this.getTableLength(FTFace.TAG_KERN),
            this.getTableOffset(FTFace.TAG_GPOS), this.getTableLength(FTFace.TAG_GPOS));
        this.source = this.createSource(head);
    }

    private static int findDirectory(final FTStream stream, final int faceIndex) throws FTException {
        int offset = 0;
        if (stream.s32(0) == FTFace.TAG_TTCF) {
            if (faceIndex < 0 || faceIndex >= stream.s32(8)) {
                throw new FTException("Invalid face index");
            }
            offset = stream.s32(12 + faceIndex * 4);
        } else if (faceIndex != 0) {
            throw new FTException("Invalid face index");
        }
        final int version = stream.s32(offset);
        if (version != FTFace.VERSION_1 && version != FTFace.TAG_TRUE && version != FTFace.TAG_OTTO) {
            throw new FTException("Not a TrueType or OpenType font");
        }
        return offset;
    }

    /** Number of faces in a font file. */
    public static int getFaceCount(final byte[] data) {
        final FTStream stream = new FTStream(data);
        return stream.s32(0) == FTFace.TAG_TTCF ? stream.s32(8) : 1;
    }

    private FTGlyphSource createSource(final int head) throws FTException {
        if (this.getTableLength(FTFace.TAG_GLYF) > 0) {
            this.requireTable(FTFace.TAG_LOCA);
            return new FTTrueTypeSource(this.stream,
                this.getTableOffset(FTFace.TAG_GLYF), this.getTableLength(FTFace.TAG_GLYF),
                this.getTableOffset(FTFace.TAG_LOCA), this.getTableLength(FTFace.TAG_LOCA),
                this.stream.s16(head + 50) != 0, this.numGlyphs, this.metrics);
        }
        return new FTCffSource(this.stream, this.requireTable(FTFace.TAG_CFF), this.unitsPerEm, this.metrics);
    }

    private int findTable(final int tag) {
        final int count = this.stream.u16(this.directory + 4);
        for (int index = 0; index < count; index++) {
            final int record = this.directory + 12 + index * 16;
            if (this.stream.s32(record) == tag) {
                return record;
            }
        }
        return -1;
    }

    private int getTableOffset(final int tag) {
        final int record = this.findTable(tag);
        return record < 0 ? 0 : this.stream.s32(record + 8);
    }

    private int getTableLength(final int tag) {
        final int record = this.findTable(tag);
        if (record < 0) {
            return 0;
        }
        final int offset = this.stream.s32(record + 8);
        final int length = this.stream.s32(record + 12);
        if (offset < 0 || offset > this.stream.size() || length < 0) {
            return 0;
        }
        return Math.min(length, this.stream.size() - offset);
    }

    private int requireTable(final int tag) throws FTException {
        if (this.getTableLength(tag) == 0) {
            final char[] name = {
                (char) ((tag >> 24) & 255), (char) ((tag >> 16) & 255), (char) ((tag >> 8) & 255), (char) (tag & 255)
            };
            throw new FTException("Font does not have a table " + new String(name));
        }
        return this.getTableOffset(tag);
    }

    private String getName(final int preferredId, final int nameId) {
        final String name = this.findName(preferredId);
        return name.length() > 0 ? name : this.findName(nameId);
    }

    private String findName(final int nameId) {
        final int table = this.getTableOffset(FTFace.TAG_NAME);
        if (this.getTableLength(FTFace.TAG_NAME) < 6) {
            return "";
        }
        final int count = this.stream.u16(table + 2);
        final int strings = table + this.stream.u16(table + 4);
        int best = -1;
        int bestScore = 0;
        for (int index = 0; index < count; index++) {
            final int record = table + 6 + index * 12;
            if (this.stream.u16(record + 6) == nameId) {
                final int platform = this.stream.u16(record);
                int score = 0;
                if (platform == 3) {
                    score = this.stream.u16(record + 4) == 0x409 ? 4 : 2;
                } else if (platform == 0) {
                    score = 3;
                } else if (platform == 1 && this.stream.u16(record + 4) == 0) {
                    score = 1;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = record;
                }
            }
        }
        if (best < 0) {
            return "";
        }
        final int length = this.stream.u16(best + 8);
        final int start = strings + this.stream.u16(best + 10);
        final int size = bestScore == 1 ? 1 : 2;
        final char[] result = new char[length / size];
        for (int index = 0; index < result.length; index++) {
            result[index] = (char) this.stream.unsigned(start + index * size, size);
        }
        return new String(result);
    }

    /** Sets the em size in whole pixels, like FT_Set_Pixel_Sizes. */
    public void setPixelSize(final int pixels) {
        this.setSize(Math.max(pixels, 1) << 6);
    }

    /** Sets the em size in 26.6 pixels. */
    public void setSize(final int size) {
        this.yScale = FTCalc.divFix(size, this.unitsPerEm);
        this.xScale = this.yScale;
        this.ppem = (size + 32) >> 6;
    }

    /** Em size rounded to pixels. */
    public int getPpem() {
        return this.ppem;
    }

    /** Distance from the baseline to the top of the line, in whole pixels as 26.6. */
    public int getScaledAscender() {
        return FTCalc.pixCeil(FTCalc.mulFix(this.ascender, this.yScale));
    }

    /** Negative distance from the baseline to the bottom of the line, in whole pixels as 26.6. */
    public int getScaledDescender() {
        return FTCalc.pixFloor(FTCalc.mulFix(this.descender, this.yScale));
    }

    /** Distance between two baselines, in whole pixels as 26.6. */
    public int getScaledHeight() {
        return FTCalc.pixRound(FTCalc.mulFix(this.height, this.yScale));
    }

    public int getScaledUnderlinePosition() {
        return FTCalc.mulFix(this.underlinePosition, this.yScale);
    }

    public int getScaledUnderlineThickness() {
        return FTCalc.mulFix(this.underlineThickness, this.yScale);
    }

    /** Glyph index of a Unicode code point, 0 when the font does not have it. */
    public int getCharIndex(final int codePoint) {
        final int glyphIndex = this.charMap.getGlyphIndex(codePoint);
        return glyphIndex < this.numGlyphs ? glyphIndex : 0;
    }

    /** Advance of a glyph in font units. */
    public int getAdvanceWidth(final int glyphIndex) {
        return this.source.getAdvance(glyphIndex);
    }

    public int getScaledAdvance(final int glyphIndex) {
        return FTCalc.mulFix(this.getAdvanceWidth(glyphIndex), this.xScale);
    }

    public boolean hasKerning() {
        return this.kerning.hasKerning();
    }

    /** Change of the distance between two glyphs. */
    public int getKerning(final int leftGlyphIndex, final int rightGlyphIndex) {
        return FTCalc.mulFix(this.kerning.getKerning(leftGlyphIndex, rightGlyphIndex), this.xScale);
    }

    public FTGlyph loadGlyph(final int glyphIndex) throws FTException {
        return this.source.load(glyphIndex, this.xScale, this.yScale);
    }

    /** Loads a glyph in font units, like FT_LOAD_NO_SCALE. */
    public FTGlyph loadUnscaledGlyph(final int glyphIndex) throws FTException {
        return this.source.load(glyphIndex, 0x10000, 0x10000);
    }
}
