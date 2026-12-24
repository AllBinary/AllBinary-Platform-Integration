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

/** An index of a CFF table, a list of data blocks. */
class FTCffIndex {

    private final FTStream stream;
    private final int offsets;
    private final int offsetSize;
    private final int dataStart;

    final int count;

    /** Position after the index. */
    final int end;

    FTCffIndex(final FTStream stream, final int position) {
        this.stream = stream;
        this.count = stream.u16(position);
        if (this.count == 0) {
            this.offsetSize = 1;
            this.offsets = position;
            this.dataStart = position;
            this.end = position + 2;
        } else {
            this.offsetSize = stream.u8(position + 2);
            this.offsets = position + 3;
            this.dataStart = this.offsets + (this.count + 1) * this.offsetSize - 1;
            this.end = this.start(this.count);
        }
    }

    /** Start of an item. The start of item index + 1 is the end of item index. */
    final int start(final int index) {
        return this.dataStart + this.stream.unsigned(this.offsets + index * this.offsetSize, this.offsetSize);
    }
}
