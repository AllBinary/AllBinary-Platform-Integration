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

/** Big endian reader over a font file. Reads outside of the data return 0. */
public class FTStream {

    private final byte[] data;

    public FTStream(final byte[] data) {
        this.data = data;
    }

    public int size() {
        return this.data.length;
    }

    public int u8(final int offset) {
        if (offset < 0 || offset >= this.data.length) {
            return 0;
        }
        return this.data[offset] & 0xFF;
    }

    public int s8(final int offset) {
        final int value = this.u8(offset);
        return value > 127 ? value - 256 : value;
    }

    public int u16(final int offset) {
        return (this.u8(offset) << 8) | this.u8(offset + 1);
    }

    public int s16(final int offset) {
        final int value = this.u16(offset);
        return value > 32767 ? value - 65536 : value;
    }

    public int s32(final int offset) {
        return (this.u16(offset) << 16) | this.u16(offset + 2);
    }

    /** Unsigned number of 1 to 4 bytes. Used for CFF offsets. */
    public int unsigned(final int offset, final int count) {
        int value = 0;
        for (int index = 0; index < count; index++) {
            value = (value << 8) | this.u8(offset + index);
        }
        return value;
    }
}
