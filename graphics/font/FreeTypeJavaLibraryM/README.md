# FreeTypeJavaLibrary

A Java 8 port of the parts of FreeType 2 (https://freetype.org) that a game needs to draw good looking text.
It has no dependencies. It is made from the C source at commit 84255ea20 and is distributed under the FreeType
License, see [docs/FTL.TXT](docs/FTL.TXT). A program that ships it has to mention FreeType in its documentation.

## What it does

- TrueType (.ttf, .ttc) and OpenType CFF (.otf) outlines, character maps, metrics
- Antialiased rendering with exact coverage, including overlapping contours
- Kerning from the GPOS and kern tables
- Bold and italic made from a regular font
- Stroker for outlined text

## What it does not do

- Hinting (TrueType bytecode, the autohinter and CFF hints). Glyphs look like FreeType with FT_LOAD_NO_HINTING.
  A few old Asian fonts need their bytecode to look right.
- Variable fonts (the default style is used), color glyphs, embedded bitmaps
- WOFF, WOFF2, Type 1, BDF and PCF files
- Shaping of scripts like Arabic or Devanagari

Kerning differs from the C library on purpose: GPOS is used before the kern table and all of its pair formats are
read, like HarfBuzz does.

## Use

    final FTFace face = new FTFace(bytes);
    face.setPixelSize(24);
    final FTGlyph glyph = face.loadGlyph(face.getCharIndex('A'));
    final FTBitmap bitmap = new FTGrayRaster().render(glyph.outline);

A face must only be used by one thread at a time. Games should use FreeTypeFontJavaLibrary instead.

## Checks

The programs are in LLMToolsJavaLibraryM, package org.allbinary.llmtools.freetype: FreeTypeReferenceCheck compares
with the C library, FreeTypeKerningCheck with HarfBuzz and FreeTypeDamageCheck loads damaged files.
