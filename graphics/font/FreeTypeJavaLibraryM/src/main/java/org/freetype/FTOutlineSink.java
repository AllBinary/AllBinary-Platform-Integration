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

/** Receives the segments of a decomposed outline. */
public interface FTOutlineSink {

    void beginContour(int x, int y);

    void lineTo(int x, int y);

    void conicTo(int controlX, int controlY, int x, int y);

    void cubicTo(int control1X, int control1Y, int control2X, int control2Y, int x, int y);

    void endContour(int startX, int startY, boolean needsClosingLine);
}
