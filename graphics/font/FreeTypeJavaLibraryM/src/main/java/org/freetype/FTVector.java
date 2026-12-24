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

/** Point or vector. */
public class FTVector {

    public int x;
    public int y;

    public void set(final int x, final int y) {
        this.x = x;
        this.y = y;
    }

    public void setVector(final FTVector vector) {
        this.x = vector.x;
        this.y = vector.y;
    }
}
