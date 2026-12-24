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

/** Horizontal metrics of the hmtx table in font units. */
class FTHorizontalMetrics {

    private final FTStream stream;
    private final int offset;
    private final int length;
    private final int count;

    FTHorizontalMetrics(final FTStream stream, final int offset, final int length, final int count) {
        this.stream = stream;
        this.offset = offset;
        this.length = length;
        this.count = length > 0 ? count : 0;
    }

    boolean isEmpty() {
        return this.count == 0;
    }

    private int read(final int position, final boolean signed) {
        if (this.count == 0 || position + 2 > this.length) {
            return 0;
        }
        return signed ? this.stream.s16(this.offset + position) : this.stream.u16(this.offset + position);
    }

    int getAdvance(final int glyphIndex) {
        return this.read(Math.min(glyphIndex, this.count - 1) * 4, false);
    }

    int getLeftBearing(final int glyphIndex) {
        if (glyphIndex < this.count) {
            return this.read(glyphIndex * 4 + 2, true);
        }
        return this.read(this.count * 4 + (glyphIndex - this.count) * 2, true);
    }
}
