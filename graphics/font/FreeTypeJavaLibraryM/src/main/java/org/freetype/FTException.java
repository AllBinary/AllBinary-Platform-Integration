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

/** Font data or outline that cannot be processed. */
public class FTException extends Exception {

    private static final long serialVersionUID = 1L;

    public FTException(final String message) {
        super(message);
    }
}
