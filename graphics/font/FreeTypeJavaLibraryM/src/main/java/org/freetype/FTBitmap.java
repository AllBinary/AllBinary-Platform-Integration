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

/** 8 bit coverage bitmap. Row 0 is the top row. */
public class FTBitmap {

    public int width;
    public int rows;

    /** Coverage, 0 to 255, one byte for each pixel. */
    public byte[] buffer = new byte[0];

    /** Pixels from the pen position to the left edge. */
    public int left;

    /** Pixels from the baseline up to the top edge. */
    public int top;

    public int getCoverage(final int x, final int y) {
        return this.buffer[y * this.width + x] & 0xFF;
    }
}
