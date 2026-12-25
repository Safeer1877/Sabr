#!/usr/bin/env python3
"""Cuts the solid shapes that float in Sabr's window, and writes them to one small file.

Each shape is kept as its outline, the outward direction at every point and the triangles of its flat
face. The app sweeps a round bevel along the outline when it starts, so the file stays small.

    pip install shapely mapbox_earcut fonttools numpy uharfbuzz
    python3 scripts/window/shapes.py Kufam[wght].ttf app/src/main/assets/window/shapes.bin

Kufam is the variable font from github.com/google/fonts (SIL Open Font License 1.1).

File, little endian: "SWS1", count (u16), then for every shape: name length (u8) and UTF-8 name, bevel,
half depth, left, bottom, right, top (6 x f32), contours (u16) with their lengths (u16 each), points as
x, y in tenths and normal x, y in ten-thousandths (4 x i16 each), index count (u32), indices (u16 each).
"""
import io
import math
import struct
import sys

import mapbox_earcut
import numpy as np
import uharfbuzz as hb
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from shapely.affinity import rotate, scale, translate
from shapely.geometry import LineString, MultiPolygon, Point, Polygon, box
from shapely.ops import unary_union

WEIGHT = 800
DIGITS = "0123456789:" + "٠١٢٣٤٥٦٧٨٩" + "۴۵۶۷"
LAYERS = 6


def signed_area(ring):
    return sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(ring, ring[1:] + ring[:1])) / 2


def flatten(glyph_set, name):
    """The outline of a glyph as rings of points."""
    pen = DecomposingRecordingPen(glyph_set)
    glyph_set[name].draw(pen)
    rings, ring = [], []
    for op, args in pen.value:
        if op == "moveTo":
            ring = [args[0]]
        elif op == "lineTo":
            ring.append(args[0])
        elif op == "qCurveTo":
            start = ring[-1]
            for i, control in enumerate(args[:-1]):
                following = args[i + 1]
                end = following if i == len(args) - 2 else tuple((control[j] + following[j]) / 2 for j in (0, 1))
                for step in range(1, 13):
                    t = step / 12
                    ring.append(tuple((1 - t) ** 2 * start[j] + 2 * t * (1 - t) * control[j] + t * t * end[j] for j in (0, 1)))
                start = end
        elif op == "curveTo":
            start, (one, two, end) = ring[-1], args
            for step in range(1, 17):
                t = step / 16
                ring.append(tuple(
                    (1 - t) ** 3 * start[j] + 3 * t * (1 - t) ** 2 * one[j] + 3 * t * t * (1 - t) * two[j] + t**3 * end[j]
                    for j in (0, 1)
                ))
        elif op == "closePath":
            rings.append(ring)
    if not rings:
        return Polygon()
    outer = math.copysign(1, signed_area(max(rings, key=lambda r: abs(signed_area(r)))))
    solid = unary_union([Polygon(r).buffer(0) for r in rings if signed_area(r) * outer > 0])
    holes = [Polygon(r).buffer(0) for r in rings if signed_area(r) * outer < 0]
    return solid.difference(unary_union(holes)) if holes else solid


def build(shape, bevel, half, round_out, round_in, step):
    """Pulls the outline in by the bevel, so that sweeping the bevel gives back the true size."""
    box = shape.bounds
    shape = shape.buffer(round_in, quad_segs=24).buffer(-round_in, quad_segs=24)
    shape = shape.buffer(-(bevel + round_out), quad_segs=24).buffer(round_out, quad_segs=24)
    pieces = list(shape.geoms) if isinstance(shape, MultiPolygon) else [shape]
    points, normals, contours, faces = [], [], [], []
    for piece in pieces:
        first, ends, local = len(points), [], []
        for index, ring in enumerate([piece.exterior, *piece.interiors]):
            count = max(16, int(ring.length / step))
            ring_points = np.array([ring.interpolate(i * ring.length / count).coords[0] for i in range(count)])
            after, before = np.roll(ring_points, -1, 0), np.roll(ring_points, 1, 0)
            area = np.sum(ring_points[:, 0] * after[:, 1] - after[:, 0] * ring_points[:, 1])
            if (area > 0) != (index == 0):
                ring_points = ring_points[::-1]
                after, before = np.roll(ring_points, -1, 0), np.roll(ring_points, 1, 0)
            along = after - before
            along /= np.linalg.norm(along, axis=1)[:, None]
            contours.append(count)
            points += ring_points.tolist()
            normals += np.stack([along[:, 1], -along[:, 0]], 1).tolist()
            local += ring_points.tolist()
            ends.append(len(local))
        triangles = mapbox_earcut.triangulate_float64(np.array(local), np.array(ends, dtype=np.uint32))
        faces += (triangles + first).tolist()
    return dict(bevel=bevel, half=half, box=box, points=points, normals=normals, contours=contours, faces=faces)


def arch(width, height, thickness):
    """A pointed arch standing on the ground, open below."""

    def solid(w, h):
        radius = w * 1.18
        spring = h - math.sqrt(radius**2 - (radius - w / 2) ** 2)
        left = Point(-w / 2 + radius, spring).buffer(radius, quad_segs=90)
        right = Point(w / 2 - radius, spring).buffer(radius, quad_segs=90)
        top = left.intersection(right).intersection(Polygon([(-w, spring), (w, spring), (w, h * 2), (-w, h * 2)]))
        return unary_union([top, Polygon([(-w / 2, 0), (w / 2, 0), (w / 2, spring + 0.01), (-w / 2, spring + 0.01)])])

    outside = solid(width, height)
    inner = width / 2 - thickness
    foot = Polygon([(-inner, -9), (inner, -9), (inner, thickness + 9), (-inner, thickness + 9)])
    return outside.difference(outside.buffer(-thickness, quad_segs=32).union(foot))


def leaf(width, height, lines):
    """One leaf of an open book, from the spine at the left to its rounded outer corners. The lines of
    writing are cut out of it."""
    corner = 26
    sheet = box(corner, -height / 2 + corner, width - corner, height / 2 - corner).buffer(corner, quad_segs=24)
    sheet = sheet.union(box(0, -height / 2, corner * 2, height / 2))
    room = height - 150
    cuts = []
    for line in range(lines):
        y = room / 2 - line * room / (lines - 1)
        short = 74 if line == lines - 1 else 0
        cuts.append(LineString([(66 + short, y), (width - 62 - short, y)]).buffer(11, quad_segs=12))
    return sheet.difference(unary_union(cuts)) if cuts else sheet


def panel(low, high, height, window=None):
    """One side of the lamp, low wide at its foot and high at its top, with an opening for the light."""
    whole = Polygon([(-low / 2, 0), (low / 2, 0), (high / 2, height), (-high / 2, height)])
    return whole.difference(window) if window else whole


def star_window(width, height, frame, bar):
    """A pointed opening with an eight-pointed star of thin bars in it, as in a lattice."""
    radius = width - frame * 2
    spring = height - frame - radius * math.sqrt(3) / 2
    left, right = Point(-radius / 2, spring).buffer(radius, quad_segs=60), Point(radius / 2, spring).buffer(radius, quad_segs=60)
    top = left.intersection(right).intersection(box(-width, spring, width, height * 2))
    opening = unary_union([top, box(-radius / 2, frame, radius / 2, spring + 0.01)])
    middle, reach = (0, frame + (height - frame * 2) * 0.46), radius * 0.36
    square = box(-reach, -reach, reach, reach)
    star = unary_union([rotate(square, turn, origin=(0, 0)) for turn in (0, 45)])
    star = translate(star.difference(star.buffer(-bar, join_style=2)), *middle)
    rays = [LineString([middle, (math.cos(a) * height, middle[1] + math.sin(a) * height)]) for a in (math.pi * k / 4 for k in range(8))]
    core = star.convex_hull.buffer(-bar)
    lattice = unary_union([star, unary_union([ray.buffer(bar / 2) for ray in rays]).difference(core)])
    return opening.difference(lattice)


def word(font_bytes, text, glyph_set, order):
    """Arabic letters joined the way the font joins them."""
    font = hb.Font(hb.Face(font_bytes))
    buffer = hb.Buffer()
    buffer.add_str(text)
    buffer.guess_segment_properties()
    hb.shape(font, buffer)
    x, parts = 0, []
    for info, position in zip(buffer.glyph_infos, buffer.glyph_positions):
        parts.append(translate(flatten(glyph_set, order[info.codepoint]), x + position.x_offset, position.y_offset))
        x += position.x_advance
    return unary_union([p.buffer(0.5) for p in parts])


def main(font_path, target):
    font = instantiateVariableFont(TTFont(font_path), {"wght": WEIGHT})
    saved = io.BytesIO()
    font.save(saved)
    glyph_set, names, unit = font.getGlyphSet(), font.getBestCmap(), 1000 / font["head"].unitsPerEm
    shapes = {}
    for character in DIGITS:
        glyph = scale(flatten(glyph_set, names[ord(character)]), unit, unit, origin=(0, 0))
        shapes[character] = build(glyph, 44, 84, 24, 16, 9)
    sabr = scale(word(saved.getvalue(), "صبر", glyph_set, font.getGlyphOrder()), unit, unit, origin=(0, 0))
    shapes["sabr"] = build(sabr, 34, 70, 10, 8, 9)
    for layer in range(LAYERS):
        shapes[f"arch{layer}"] = build(arch(640 - layer * 94, 740 - layer * 88, 36), 12, 26, 1, 4, 8)
    moon = Point(0, 0).buffer(330, quad_segs=90).difference(Point(120, 46).buffer(268, quad_segs=90))
    shapes["moon"] = build(moon, 40, 60, 6, 0, 10)
    needle = Polygon([(0, 360), (232, -270), (0, -150), (-232, -270)])
    shapes["needle"] = build(needle, 40, 60, 14, 30, 10)
    shapes["leaf"] = build(leaf(330, 440, 6), 5, 7, 0, 0, 9)
    shapes["cover"] = build(leaf(350, 466, 0), 9, 13, 0, 0, 10)
    shapes["pane"] = build(panel(190, 220, 330, star_window(196, 330, 20, 9)), 3, 8, 0, 0, 7)
    shapes["roof"] = build(panel(258, 74, 200), 6, 10, 0, 0, 9)
    shapes["foot"] = build(panel(150, 224, 62), 6, 10, 0, 0, 9)
    drop = [(math.sin(t) * 62 * math.sin(t / 2) ** 1.6, math.cos(t) * -96) for t in (math.pi * 2 * k / 120 for k in range(120))]
    shapes["flame"] = build(scale(Polygon(drop).buffer(0), 1, -1, origin=(0, 0)), 26, 27, 0, 0, 6)
    ring = Point(0, 0).buffer(52, quad_segs=40).difference(Point(0, 0).buffer(33, quad_segs=40))
    shapes["ring"] = build(ring, 9, 10, 0, 0, 7)

    with open(target, "wb") as out:
        out.write(b"SWS1" + struct.pack("<H", len(shapes)))
        for name, shape in shapes.items():
            label = name.encode()
            out.write(struct.pack("<B", len(label)) + label)
            out.write(struct.pack("<6f", shape["bevel"], shape["half"], *shape["box"]))
            out.write(struct.pack(f"<H{len(shape['contours'])}H", len(shape["contours"]), *shape["contours"]))
            for (x, y), (nx, ny) in zip(shape["points"], shape["normals"]):
                out.write(struct.pack("<4h", round(x * 10), round(y * 10), round(nx * 10000), round(ny * 10000)))
            out.write(struct.pack(f"<I{len(shape['faces'])}H", len(shape["faces"]), *shape["faces"]))
            box = [round(v) for v in shape["box"]]
            print(f"{name}: {len(shape['points'])} points, {len(shape['contours'])} contours, box {box}")


if __name__ == "__main__":
    main(*sys.argv[1:])
