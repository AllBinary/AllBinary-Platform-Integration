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

/**
 * Pair kerning in font units. Uses the pair adjustments of the GPOS table, else
 * the kern table. Based on src/sfnt/ttgpos.c and ttkern.c. The C library reads
 * the kern table first and only a part of the GPOS formats. This class follows
 * the OpenType rules instead, since many fonts have a very small kern table.
 */
class FTKerning {

    private static final int TAG_KERN = 0x6B65726E;
    private static final int TAG_LATN = 0x6C61746E;
    private static final int TAG_DFLT = 0x44464C54;
    /** Limits for damaged fonts. */
    private static final int MAX_SCRIPTS = 256;
    private static final int MAX_SUBTABLES = 8192;
    private static final int MAX_WORK = 200000;

    private final FTStream stream;
    private final int kernOffset;
    /** Kerning subtables of each script, Latin and the default script first. */
    private int[][] scripts = new int[0][];
    /** Lookup of each subtable. Only the first match of a lookup is used. */
    private int[][] scriptLookups = new int[0][];
    private int work;

    FTKerning(final FTStream stream, final int kernOffset, final int kernLength,
        final int gposOffset, final int gposLength) {
        this.stream = stream;
        boolean general = false;
        if (gposLength >= 10) {
            general = this.collect(gposOffset);
        }
        // Some fonts only have GPOS kerning for other scripts and a kern table for Latin.
        this.kernOffset = !general && kernLength >= 4 && stream.u16(kernOffset) == 0 ? kernOffset : -1;
    }

    boolean hasKerning() {
        return this.scripts.length > 0 || this.kernOffset >= 0;
    }

    /** Returns true when Latin or the default script has kerning. */
    private boolean collect(final int gpos) {
        final int scriptList = gpos + this.stream.u16(gpos + 4);
        final int scriptCount = Math.min(this.stream.u16(scriptList), FTKerning.MAX_SCRIPTS);
        boolean general = false;
        for (int pass = 0; pass < 3; pass++) {
            for (int index = 0; index < scriptCount; index++) {
                final int record = scriptList + 2 + index * 6;
                final int tag = this.stream.s32(record);
                final int order = tag == FTKerning.TAG_LATN ? 0 : tag == FTKerning.TAG_DFLT ? 1 : 2;
                if (order == pass) {
                    final int script = scriptList + this.stream.u16(record + 4);
                    int language = this.stream.u16(script);
                    if (language == 0 && this.stream.u16(script + 2) > 0) {
                        language = this.stream.u16(script + 8);
                    }
                    if (language != 0 && this.collectLanguage(gpos, script + language) && pass < 2) {
                        general = true;
                    }
                }
            }
        }
        return general;
    }

    private boolean collectLanguage(final int gpos, final int language) {
        final int features = gpos + this.stream.u16(gpos + 6);
        final int featureCount = this.stream.u16(features);
        final int lookups = gpos + this.stream.u16(gpos + 8);
        final int lookupCount = this.stream.u16(lookups);
        final boolean[] used = new boolean[lookupCount];
        final int count = this.stream.u16(language + 4);
        for (int index = 0; index < count; index++) {
            final int featureIndex = this.stream.u16(language + 6 + index * 2);
            final int record = features + 2 + featureIndex * 6;
            if (featureIndex < featureCount && this.stream.s32(record) == FTKerning.TAG_KERN) {
                final int feature = features + this.stream.u16(record + 4);
                final int size = this.stream.u16(feature + 2);
                this.work += size;
                if (this.work > FTKerning.MAX_WORK) {
                    return false;
                }
                for (int item = 0; item < size; item++) {
                    final int lookup = this.stream.u16(feature + 4 + item * 2);
                    if (lookup < lookupCount) {
                        used[lookup] = true;
                    }
                }
            }
        }

        int total = 0;
        for (int index = 0; index < lookupCount; index++) {
            if (used[index]) {
                total += this.stream.u16(lookups + this.stream.u16(lookups + 2 + index * 2) + 4);
                if (total > FTKerning.MAX_SUBTABLES) {
                    return false;
                }
            }
        }
        final int[] subtables = new int[total];
        final int[] subtableLookups = new int[total];
        int subtableCount = 0;
        for (int index = 0; index < lookupCount; index++) {
            if (used[index]) {
                final int lookup = lookups + this.stream.u16(lookups + 2 + index * 2);
                final int type = this.stream.u16(lookup);
                final int size = this.stream.u16(lookup + 4);
                for (int item = 0; item < size; item++) {
                    int subtable = lookup + this.stream.u16(lookup + 6 + item * 2);
                    int subtableType = type;
                    if (type == 9) {
                        subtableType = this.stream.u16(subtable + 2);
                        subtable += this.stream.s32(subtable + 4);
                    }
                    if (subtableType == 2) {
                        subtables[subtableCount] = subtable;
                        subtableLookups[subtableCount] = lookup;
                        subtableCount++;
                    }
                }
            }
        }
        if (subtableCount > 0) {
            this.addScript(FTKerning.trim(subtables, subtableCount), FTKerning.trim(subtableLookups, subtableCount));
        }
        return subtableCount > 0;
    }

    private static int[] trim(final int[] source, final int size) {
        final int[] result = new int[size];
        System.arraycopy(source, 0, result, 0, size);
        return result;
    }

    private static boolean isSame(final int[] first, final int[] second) {
        boolean same = first.length == second.length;
        for (int index = 0; same && index < first.length; index++) {
            same = first[index] == second[index];
        }
        return same;
    }

    /** Most scripts share their subtables. These are only searched once. */
    private void addScript(final int[] subtables, final int[] subtableLookups) {
        final int count = this.scripts.length;
        for (int index = 0; index < count; index++) {
            if (FTKerning.isSame(this.scripts[index], subtables)) {
                return;
            }
        }
        final int[][] newScripts = new int[count + 1][];
        final int[][] newLookups = new int[count + 1][];
        System.arraycopy(this.scripts, 0, newScripts, 0, count);
        System.arraycopy(this.scriptLookups, 0, newLookups, 0, count);
        newScripts[count] = subtables;
        newLookups[count] = subtableLookups;
        this.scripts = newScripts;
        this.scriptLookups = newLookups;
    }

    int getKerning(final int left, final int right) {
        for (int index = 0; index < this.scripts.length; index++) {
            final int result = this.getScriptKerning(this.scripts[index], this.scriptLookups[index], left, right);
            if (result != 0) {
                return result;
            }
        }
        return this.kernOffset >= 0 ? this.getTableKerning(left, right) : 0;
    }

    private int getScriptKerning(final int[] subtables, final int[] subtableLookups, final int left,
        final int right) {
        int result = 0;
        int matched = -1;
        for (int index = 0; index < subtables.length; index++) {
            if (subtableLookups[index] != matched) {
                final int subtable = subtables[index];
                final int coverage = this.getCoverageIndex(subtable + this.stream.u16(subtable + 2), left);
                if (coverage >= 0) {
                    final int adjust = this.findPair(subtable, coverage, left, right);
                    if (adjust >= 0) {
                        result += this.stream.s16(adjust);
                        matched = subtableLookups[index];
                    }
                }
            }
        }
        return result;
    }

    private static int bitCount(final int mask) {
        int count = 0;
        for (int bit = 0; bit < 8; bit++) {
            count += (mask >> bit) & 1;
        }
        return count;
    }

    /** Offset of the horizontal advance change, -1 when the subtable does not have the pair. */
    private int findPair(final int subtable, final int coverage, final int left, final int right) {
        final int format = this.stream.u16(subtable);
        final int valueFormat1 = this.stream.u16(subtable + 4);
        final int valueFormat2 = this.stream.u16(subtable + 6);
        final int advanceOffset = FTKerning.bitCount(valueFormat1 & 3) * 2;
        final boolean hasAdvance = (valueFormat1 & 4) != 0;
        final int valueSize = (FTKerning.bitCount(valueFormat1) + FTKerning.bitCount(valueFormat2)) * 2;

        if (format == 1) {
            final int set = subtable + this.stream.u16(subtable + 10 + coverage * 2);
            final int recordSize = 2 + valueSize;
            int low = 0;
            int high = this.stream.u16(set) - 1;
            while (low <= high) {
                final int middle = (low + high) >>> 1;
                final int record = set + 2 + middle * recordSize;
                final int second = this.stream.u16(record);
                if (second == right) {
                    return hasAdvance ? record + 2 + advanceOffset : -1;
                }
                if (second < right) {
                    low = middle + 1;
                } else {
                    high = middle - 1;
                }
            }
            return -1;
        }
        if (format == 2) {
            final int class1 = this.getGlyphClass(subtable + this.stream.u16(subtable + 8), left);
            final int class2 = this.getGlyphClass(subtable + this.stream.u16(subtable + 10), right);
            final int class1Count = this.stream.u16(subtable + 12);
            final int class2Count = this.stream.u16(subtable + 14);
            if (hasAdvance && class1 < class1Count && class2 < class2Count) {
                return subtable + 16 + (class1 * class2Count + class2) * valueSize + advanceOffset;
            }
        }
        return -1;
    }

    private int getCoverageIndex(final int coverage, final int glyphIndex) {
        final int format = this.stream.u16(coverage);
        int low = 0;
        int high = this.stream.u16(coverage + 2) - 1;
        while (low <= high) {
            final int middle = (low + high) >>> 1;
            if (format == 1) {
                final int glyph = this.stream.u16(coverage + 4 + middle * 2);
                if (glyph == glyphIndex) {
                    return middle;
                }
                if (glyph < glyphIndex) {
                    low = middle + 1;
                } else {
                    high = middle - 1;
                }
            } else {
                final int range = coverage + 4 + middle * 6;
                final int start = this.stream.u16(range);
                if (glyphIndex < start) {
                    high = middle - 1;
                } else if (glyphIndex > this.stream.u16(range + 2)) {
                    low = middle + 1;
                } else {
                    return this.stream.u16(range + 4) + glyphIndex - start;
                }
            }
        }
        return -1;
    }

    private int getGlyphClass(final int definition, final int glyphIndex) {
        final int format = this.stream.u16(definition);
        if (format == 1) {
            final int index = glyphIndex - this.stream.u16(definition + 2);
            return index >= 0 && index < this.stream.u16(definition + 4)
                ? this.stream.u16(definition + 6 + index * 2) : 0;
        }
        int low = 0;
        int high = this.stream.u16(definition + 2) - 1;
        while (low <= high) {
            final int middle = (low + high) >>> 1;
            final int range = definition + 4 + middle * 6;
            if (glyphIndex < this.stream.u16(range)) {
                high = middle - 1;
            } else if (glyphIndex > this.stream.u16(range + 2)) {
                low = middle + 1;
            } else {
                return this.stream.u16(range + 4);
            }
        }
        return 0;
    }

    private int getTableKerning(final int left, final int right) {
        final int count = this.stream.u16(this.kernOffset + 2);
        int subtable = this.kernOffset + 4;
        int result = 0;
        for (int index = 0; index < count; index++) {
            final int length = this.stream.u16(subtable + 2);
            final int coverage = this.stream.u16(subtable + 4);
            // Format 0 with horizontal kerning values.
            if ((coverage & 0xFF07) == 1) {
                final int value = this.findTablePair(subtable, left, right);
                if ((coverage & 8) != 0) {
                    result = value;
                } else {
                    result += value;
                }
            }
            subtable += length;
        }
        return result;
    }

    private int findTablePair(final int subtable, final int left, final int right) {
        int low = 0;
        int high = this.stream.u16(subtable + 6) - 1;
        while (low <= high) {
            final int middle = (low + high) >>> 1;
            final int pair = subtable + 14 + middle * 6;
            final int pairLeft = this.stream.u16(pair);
            final int pairRight = this.stream.u16(pair + 2);
            if (pairLeft == left && pairRight == right) {
                return this.stream.s16(pair + 4);
            }
            if (pairLeft < left || (pairLeft == left && pairRight < right)) {
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return 0;
    }
}
