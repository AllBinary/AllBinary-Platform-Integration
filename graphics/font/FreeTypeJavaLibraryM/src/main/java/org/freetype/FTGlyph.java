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

/** A loaded glyph. The outline and the metrics are 26.6 pixels, or font units when loaded without scale. */
public class FTGlyph {

    public final int glyphIndex;
    public final FTOutline outline;

    /** Horizontal advance. */
    public int advance;

    /** Horizontal advance in font units. */
    public int linearAdvance;

    public FTGlyph(final int glyphIndex, final FTOutline outline) {
        this.glyphIndex = glyphIndex;
        this.outline = outline;
    }

    /** Growth of a bold glyph in 26.6 pixels. */
    public static int getBoldStrength(final int ppem) {
        return ppem * 0xAAA / 1024;
    }

    /** Makes a bold glyph from a regular one the way FT_GlyphSlot_Embolden does. */
    public void embolden(final int ppem) {
        final int strength = FTGlyph.getBoldStrength(ppem);
        this.outline.embolden(strength, strength);
        if (this.advance != 0) {
            this.advance += strength;
        }
    }

    /** Makes an italic glyph from an upright one the way FT_GlyphSlot_Oblique does. */
    public void oblique() {
        this.outline.transformFrom(0, 0x10000, 0x0366A, 0, 0x10000);
    }
}
