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

/** Character code to glyph index mapping. Port of the common formats of src/sfnt/ttcmap.c. */
class FTCharMap {

    private static final int SYMBOL_BASE = 0xF000;

    private final FTStream stream;
    private final int offset;
    private final int format;
    private final boolean symbol;

    FTCharMap(final FTStream stream, final int cmapOffset, final int cmapLength) {
        this.stream = stream;
        int best = -1;
        int bestScore = 0;
        int bestPlatform = 0;
        int bestEncoding = 0;
        if (cmapLength > 0) {
            final int count = stream.u16(cmapOffset + 2);
            for (int index = 0; index < count; index++) {
                final int record = cmapOffset + 4 + index * 8;
                final int platform = stream.u16(record);
                final int encoding = stream.u16(record + 2);
                final int table = cmapOffset + stream.s32(record + 4);
                final int score = FTCharMap.score(platform, encoding, stream.u16(table));
                if (score > bestScore) {
                    bestScore = score;
                    best = table;
                    bestPlatform = platform;
                    bestEncoding = encoding;
                }
            }
        }
        this.offset = best;
        this.format = best < 0 ? -1 : stream.u16(best);
        this.symbol = bestPlatform == 3 && bestEncoding == 0;
    }

    private static int score(final int platform, final int encoding, final int format) {
        if (format != 0 && format != 4 && format != 6 && format != 10 && format != 12 && format != 13) {
            return 0;
        }
        if (platform == 3 && encoding == 10) {
            return 6;
        }
        if (platform == 0 && (encoding == 4 || encoding == 6)) {
            return 5;
        }
        if (platform == 3 && encoding == 1) {
            return 4;
        }
        if (platform == 0) {
            return 3;
        }
        if (platform == 3 && encoding == 0) {
            return 2;
        }
        if (platform == 1 && encoding == 0) {
            return 1;
        }
        return 0;
    }

    int getGlyphIndex(final int code) {
        int glyphIndex = this.lookup(code);
        if (glyphIndex == 0 && this.symbol && code < 256) {
            glyphIndex = this.lookup(FTCharMap.SYMBOL_BASE + code);
        }
        return glyphIndex;
    }

    private int lookup(final int code) {
        if (code < 0) {
            return 0;
        }
        if (this.format == 0) {
            return code < 256 ? this.stream.u8(this.offset + 6 + code) : 0;
        }
        if (this.format == 4) {
            return code < 0x10000 ? this.lookupSegments(code) : 0;
        }
        if (this.format == 6) {
            final int first = this.stream.u16(this.offset + 6);
            final int count = this.stream.u16(this.offset + 8);
            return code >= first && code - first < count
                ? this.stream.u16(this.offset + 10 + (code - first) * 2) : 0;
        }
        if (this.format == 10) {
            final int first = this.stream.s32(this.offset + 12);
            final int count = this.stream.s32(this.offset + 16);
            return code >= first && code - first < count
                ? this.stream.u16(this.offset + 20 + (code - first) * 2) : 0;
        }
        if (this.format == 12 || this.format == 13) {
            return this.lookupGroups(code);
        }
        return 0;
    }

    private int lookupSegments(final int code) {
        final int segments2 = this.stream.u16(this.offset + 6) & 0xFFFE;
        final int ends = this.offset + 14;
        final int starts = ends + segments2 + 2;
        final int deltas = starts + segments2;
        final int ranges = deltas + segments2;
        for (int index = 0; index < segments2; index += 2) {
            if (code <= this.stream.u16(ends + index)) {
                final int start = this.stream.u16(starts + index);
                if (code >= start) {
                    final int delta = this.stream.u16(deltas + index);
                    final int range = this.stream.u16(ranges + index);
                    if (range == 0) {
                        return (code + delta) & 0xFFFF;
                    }
                    if (range == 0xFFFF) {
                        return 0;
                    }
                    final int glyphIndex = this.stream.u16(ranges + index + range + (code - start) * 2);
                    return glyphIndex == 0 ? 0 : (glyphIndex + delta) & 0xFFFF;
                }
                return 0;
            }
        }
        return 0;
    }

    private int lookupGroups(final int code) {
        int low = 0;
        int high = this.stream.s32(this.offset + 12) - 1;
        while (low <= high) {
            final int middle = (low + high) >>> 1;
            final int group = this.offset + 16 + middle * 12;
            final int start = this.stream.s32(group);
            if (code < start) {
                high = middle - 1;
            } else if (code > this.stream.s32(group + 4)) {
                low = middle + 1;
            } else {
                final int glyphIndex = this.stream.s32(group + 8);
                return this.format == 12 ? glyphIndex + code - start : glyphIndex;
            }
        }
        return 0;
    }
}
