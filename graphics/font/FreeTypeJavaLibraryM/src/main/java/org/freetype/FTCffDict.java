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

/** A dictionary of a CFF table. */
class FTCffDict {

    static final int CHARSTRINGS = 17;
    static final int PRIVATE = 18;
    static final int SUBRS = 19;
    static final int DEFAULT_WIDTH = 20;
    static final int NOMINAL_WIDTH = 21;
    static final int FONT_MATRIX = 0x0C07;
    static final int CHARSTRING_TYPE = 0x0C06;
    static final int ROS = 0x0C1E;
    static final int FD_ARRAY = 0x0C24;
    static final int FD_SELECT = 0x0C25;

    /** Real dictionaries have a few hundred bytes. The length can be wrong in a damaged font. */
    private static final int MAX_LENGTH = 8192;

    private static final String REAL_DIGITS = "0123456789.EE--";

    private final FTStream stream;
    private final int start;
    private final int end;

    FTCffDict(final FTStream stream, final int start, final int end) {
        this.stream = stream;
        this.start = start;
        this.end = Math.min(end, Math.min(start, stream.size()) + FTCffDict.MAX_LENGTH);
    }

    /** Operands of an operator. The array is empty when the dictionary does not have it. */
    double[] get(final int key) {
        final double[] operands = new double[48];
        int count = 0;
        int position = this.start;
        while (position < this.end) {
            final int b0 = this.stream.u8(position);
            position++;
            if (b0 <= 21) {
                int operator = b0;
                if (b0 == 12) {
                    operator = 0x0C00 | this.stream.u8(position);
                    position++;
                }
                if (operator == key) {
                    final double[] result = new double[count];
                    System.arraycopy(operands, 0, result, 0, count);
                    return result;
                }
                count = 0;
            } else {
                double value = 0;
                if (b0 == 28) {
                    value = this.stream.s16(position);
                    position += 2;
                } else if (b0 == 29) {
                    value = this.stream.s32(position);
                    position += 4;
                } else if (b0 == 30) {
                    final StringBuffer text = new StringBuffer();
                    boolean open = true;
                    while (open && position < this.end) {
                        final int pair = this.stream.u8(position);
                        position++;
                        open = this.appendNibble(text, pair >> 4) && this.appendNibble(text, pair & 15);
                    }
                    value = this.parseReal(text.toString());
                } else if (b0 >= 32 && b0 <= 246) {
                    value = b0 - 139;
                } else if (b0 >= 247 && b0 <= 250) {
                    value = (b0 - 247) * 256 + this.stream.u8(position) + 108;
                    position++;
                } else if (b0 >= 251 && b0 <= 254) {
                    value = -(b0 - 251) * 256 - this.stream.u8(position) - 108;
                    position++;
                }
                if (count < operands.length) {
                    operands[count] = value;
                    count++;
                }
            }
        }
        return new double[0];
    }

    private boolean appendNibble(final StringBuffer text, final int nibble) {
        if (nibble == 15) {
            return false;
        }
        if (nibble != 13) {
            text.append(FTCffDict.REAL_DIGITS.charAt(nibble));
            if (nibble == 12) {
                text.append('-');
            }
        }
        return true;
    }

    private double parseReal(final String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    int getInt(final int key, final int index, final int defaultValue) {
        final double[] operands = this.get(key);
        return index < operands.length ? (int) operands[index] : defaultValue;
    }
}
