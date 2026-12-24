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

/** Loads glyphs of one outline format. */
interface FTGlyphSource {

    /** Loads the outline and the advances with the given 16.16 scales. */
    FTGlyph load(int glyphIndex, int xScale, int yScale) throws FTException;

    /** Advance in font units when the font does not have horizontal metrics. */
    int getAdvance(int glyphIndex);
}
