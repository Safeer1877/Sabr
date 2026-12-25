#!/usr/bin/env python3
"""Gives Alexandria the sign ﷺ, taken from Amiri Quran.

It stands more than ten thousand times in the hadiths and translations. Without it each phone takes the
sign from some typeface of its own, which can be so high that it runs into the lines around it. Both
typefaces are under the SIL Open Font License 1.1 and reserve no names. Amiri Quran itself is only read.

Needs fonttools: python3 scripts/add-salawat.py
"""
from pathlib import Path

from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

FONTS = Path(__file__).parent.parent / "app/src/main/res/font"
SIGN = 0xFDFA
NAME = "uniFDFA"
# As large as the line allows: its top stays below the ascent of Alexandria.
SCALE = 1.14
# Air on both sides, for the brackets it often stands in.
SIDE = 40

amiri, alexandria = TTFont(FONTS / "amiri_quran.ttf"), TTFont(FONTS / "alexandria.ttf")
if SIGN in alexandria.getBestCmap():
    raise SystemExit("Alexandria already has the sign")
source = amiri.getBestCmap()[SIGN]
scale = SCALE * alexandria["head"].unitsPerEm / amiri["head"].unitsPerEm
drawn, pen = DecomposingRecordingPen(amiri.getGlyphSet()), TTGlyphPen(None)
amiri.getGlyphSet()[source].draw(drawn)
drawn.replay(TransformPen(pen, (scale, 0, 0, scale, SIDE, 0)))
glyph = pen.glyph()

# Read whole before anything changes: its tables count the signs.
alexandria.ensureDecompiled()
alexandria.setGlyphOrder(alexandria.getGlyphOrder() + [NAME])
alexandria["glyf"][NAME] = glyph
glyph.recalcBounds(alexandria["glyf"])
alexandria["hmtx"][NAME] = (round(amiri["hmtx"][source][0] * scale) + 2 * SIDE, glyph.xMin)
# The sign is as bold in every weight.
alexandria["gvar"].variations[NAME] = []
# And as wide: it shares its place in the table of widths with the fatha, which is never wide.
fatha, widths = alexandria.getBestCmap()[0x064E], alexandria["HVAR"].table.AdvWidthMap.mapping
assert alexandria["hmtx"][fatha][0] == 0
widths[NAME] = widths[fatha]
alexandria["GDEF"].table.GlyphClassDef.classDefs[NAME] = 1
for table in alexandria["cmap"].tables:
    if table.isUnicode():
        table.cmap[SIGN] = NAME
bottom, top = glyph.yMin, glyph.yMax
assert top <= alexandria["hhea"].ascent and bottom >= alexandria["hhea"].descent, (top, bottom)
alexandria.save(FONTS / "alexandria.ttf")
print("Added", chr(SIGN), alexandria["hmtx"][NAME], bottom, top)
