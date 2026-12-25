"""Draws the signs of the needs and writes them as paths of M, L, C and Z in a box of 24 by 24, for both apps.

needs.py <out.tsv> [preview.png]
"""
import math
import sys

K = 0.5522847498
f = lambda v: f"{v:.2f}".rstrip("0").rstrip(".")
M = lambda x, y: f"M{f(x)} {f(y)}"
L = lambda *p: "".join(f"L{f(p[i])} {f(p[i + 1])}" for i in range(0, len(p), 2))
C = lambda *p: "".join("C" + " ".join(f(v) for v in p[i:i + 6]) for i in range(0, len(p), 6))
Z = "Z"


def ellipse(x, y, a, b=None):
    b = b or a
    return M(x + a, y) + C(x + a, y + b * K, x + a * K, y + b, x, y + b, x - a * K, y + b, x - a, y + b * K, x - a, y,
                           x - a, y - b * K, x - a * K, y - b, x, y - b, x + a * K, y - b, x + a, y - b * K, x + a, y) + Z


def arc(x, y, r, start, end, move=True):
    """Degrees, clockwise from the right."""
    n = max(1, math.ceil(abs(end - start) / 60))
    step = math.radians((end - start) / n)
    h = 4 / 3 * math.tan(step / 4) * r
    out, t = "", math.radians(start)
    if move:
        out = M(x + r * math.cos(t), y + r * math.sin(t))
    for _ in range(n):
        u = t + step
        out += C(x + r * math.cos(t) - h * math.sin(t), y + r * math.sin(t) + h * math.cos(t),
                 x + r * math.cos(u) + h * math.sin(u), y + r * math.sin(u) - h * math.cos(u),
                 x + r * math.cos(u), y + r * math.sin(u))
        t = u
    return out


def heart(x, y, s):
    p = lambda a, b: (x + a * s, y + b * s)
    pts = [*p(-.5, -1.02), *p(-1.0, -.62), *p(-1.0, -.12), *p(-1.0, .42), *p(-.4, .72), *p(0, 1.0),
           *p(.4, .72), *p(1.0, .42), *p(1.0, -.12), *p(1.0, -.62), *p(.5, -1.02), *p(0, -.48)]
    return M(*p(0, -.48)) + C(*pts) + Z


def crescent(x, y, r, turn=0):
    a, b = math.radians(turn - 62), math.radians(turn + 62)
    # The outer edge goes the long way round, the inner one comes back.
    out = arc(x, y, r, turn + 62, turn + 298)
    cx, cy = x + r * .52 * math.cos(math.radians(turn)), y + r * .52 * math.sin(math.radians(turn))
    s = math.degrees(math.atan2(y + r * math.sin(a) - cy, x + r * math.cos(a) - cx))
    e = math.degrees(math.atan2(y + r * math.sin(b) - cy, x + r * math.cos(b) - cx))
    while s > e:
        s -= 360
    while e - s < 180:
        e += 360
    rr = math.hypot(x + r * math.cos(a) - cx, y + r * math.sin(a) - cy)
    return out + arc(cx, cy, rr, s + 360 if s < 0 else s, e - 360 if s >= 0 else e, move=False) + Z


def star5(x, y, r):
    """Five points, because a sparkle of four looks like a cross."""
    pts = []
    for i in range(10):
        t, d = math.radians(36 * i - 90), r if i % 2 == 0 else r * .44
        pts += [x + d * math.cos(t), y + d * math.sin(t)]
    return M(pts[0], pts[1]) + L(*pts[2:]) + Z


line = lambda *p: M(p[0], p[1]) + L(*p[2:])


def star8(x, y, r):
    q = r * math.cos(math.pi / 4) / math.cos(math.pi / 8) * .92
    pts = []
    for i in range(16):
        t = math.radians(22.5 * i - 90)
        d = r if i % 2 == 0 else q * .92
        pts += [x + d * math.cos(t), y + d * math.sin(t)]
    return line(*pts) + Z


def rays(x, y, a, b, angles):
    return "".join(line(x + a * math.cos(math.radians(t)), y + a * math.sin(math.radians(t)),
                        x + b * math.cos(math.radians(t)), y + b * math.sin(math.radians(t))) for t in angles)


def petals(x, y, n, inner, outer, wide):
    out = ""
    for i in range(n):
        t = 2 * math.pi * i / n - math.pi / 2
        at = lambda d, s: (x + d * math.cos(t) - s * math.sin(t), y + d * math.sin(t) + s * math.cos(t))
        out += M(*at(inner, 0)) + C(*at(inner + (outer - inner) * .35, wide), *at(outer, wide), *at(outer, 0),
                                    *at(outer, -wide), *at(inner + (outer - inner) * .35, -wide), *at(inner, 0)) + Z
    return out


SIGNS = {
    # A lowered eye.
    "desire": M(3, 10) + C(6, 15.2, 18, 15.2, 21, 10) + line(6.2, 13.2, 4.6, 15.9) + line(12, 14, 12, 17.4) + line(17.8, 13.2, 19.4, 15.9),
    # The way back.
    "repentance": M(8.5, 4.5) + L(4, 9, 8.5, 13.5) + M(4, 9) + L(14.2, 9) + C(17.9, 9, 20, 11.4, 20, 14.3, 20, 17.2, 17.9, 19.5, 14.2, 19.5) + L(9, 19.5),
    # A seed that comes up.
    "patience": line(12, 20.5, 12, 11) + M(12, 12.5) + C(12, 8.2, 8.8, 6, 4.5, 6) + C(4.5, 10.2, 7.5, 12.5, 12, 12.5) + M(12, 10.2) + C(12, 6.2, 14.8, 3.6, 19.5, 3.6) + C(19.5, 8, 16.6, 10.2, 12, 10.2) + line(6, 20.5, 18, 20.5),
    "sadness": M(12, 3.4) + C(15.2, 7.6, 18, 11, 18, 14.6, 18, 18, 15.4, 20.6, 12, 20.6, 8.6, 20.6, 6, 18, 6, 14.6, 6, 11, 8.8, 7.6, 12, 3.4) + Z + M(9, 15) + C(9.2, 16.6, 10.3, 17.6, 11.8, 17.7),
    "worry": M(7.4, 15.4) + C(4.9, 15.4, 3.2, 13.7, 3.2, 11.6, 3.2, 9.6, 4.7, 8, 6.7, 7.9, 7.4, 5.4, 9.5, 3.9, 12, 3.9, 15, 3.9, 17.2, 6, 17.5, 8.8, 19.5, 9, 20.8, 10.4, 20.8, 12.1, 20.8, 14, 19.4, 15.4, 17.4, 15.4) + Z + line(8.6, 18.4, 7.8, 20.6) + line(12.4, 18.4, 11.6, 20.6) + line(16.2, 18.4, 15.4, 20.6),
    "anger": M(12.4, 3) + C(13, 6.4, 18.2, 9, 18.2, 14.4, 18.2, 18.2, 15.4, 21, 12, 21, 8.6, 21, 5.8, 18.2, 5.8, 14.6, 5.8, 12, 7.2, 10.2, 8.6, 8.8, 8.8, 10.4, 9.4, 11.2, 10.4, 11.6, 10, 8.4, 10.6, 5.2, 12.4, 3) + Z + M(12, 21) + C(10.2, 21, 9.2, 19.6, 9.2, 18.1, 9.2, 16.4, 10.8, 15.4, 12, 13.9, 13.2, 15.4, 14.8, 16.4, 14.8, 18.1, 14.8, 19.6, 13.8, 21, 12, 21),
    # One moon and one star.
    "loneliness": crescent(10.6, 12.6, 7.8, -35) + star5(18.2, 6, 2.8),
    "gratitude": arc(12, 17, 4.6, 180, 360) + line(3, 17, 21, 17) + rays(12, 17, 7.4, 10.2, (-150, -120, -90, -60, -30)) + line(8, 20.4, 16, 20.4),
    # An anchor.
    "trust": ellipse(12, 5.4, 2.2) + line(12, 7.6, 12, 20.4) + line(8.2, 10.8, 15.8, 10.8) + M(4.2, 13.4) + C(4.6, 17.8, 8, 20.4, 12, 20.4, 16, 20.4, 19.4, 17.8, 19.8, 13.4) + line(2.8, 15.4, 4.2, 13.4, 6.4, 14.6) + line(21.2, 15.4, 19.8, 13.4, 17.6, 14.6),
    "money": ellipse(12, 6.6, 7, 2.9) + M(5, 6.6) + L(5, 11.9) + C(5, 13.5, 8.1, 14.8, 12, 14.8, 15.9, 14.8, 19, 13.5, 19, 11.9) + L(19, 6.6) + M(5, 11.9) + L(5, 17.2) + C(5, 18.8, 8.1, 20.1, 12, 20.1, 15.9, 20.1, 19, 18.8, 19, 17.2) + L(19, 11.9),
    # A large heart that holds a small one.
    "parents": heart(12, 12.4, 9) + heart(12, 12.9, 3.4),
    "marriage": ellipse(8.6, 13.4, 5.6) + ellipse(15.4, 13.4, 5.6) + heart(12, 4.8, 2.2),
    # The niche of a mosque and the rug before it.
    "prayer": M(5, 20.6) + L(5, 11.4) + C(5, 7.6, 9.4, 6.4, 12, 3, 14.6, 6.4, 19, 7.6, 19, 11.4) + L(19, 20.6) + Z + M(8.6, 20.6) + L(8.6, 13) + C(8.6, 10.8, 10.8, 10, 12, 8.4, 13.2, 10, 15.4, 10.8, 15.4, 13) + L(15.4, 20.6),
    "envy": line(12, 4, 12, 20.4) + line(8, 20.4, 16, 20.4) + line(5, 7.4, 19, 5.4) + M(2.4, 13) + L(5, 7.4, 7.6, 13) + C(7.4, 15, 2.6, 15, 2.4, 13) + Z + M(16.4, 11) + L(19, 5.4, 21.6, 11) + C(21.4, 13, 16.6, 13, 16.4, 11) + Z,
    "speech": M(12, 4) + C(16.8, 4, 20.6, 7.1, 20.6, 11, 20.6, 14.9, 16.8, 18, 12, 18, 11, 18, 10, 17.9, 9.1, 17.6) + L(5, 20.2, 5.8, 16) + C(4.3, 14.7, 3.4, 12.9, 3.4, 11, 3.4, 7.1, 7.2, 4, 12, 4) + Z + line(8.4, 9.6, 15.6, 9.6) + line(8.4, 12.8, 13, 12.8),
    # Two leaves on one stem.
    "friends": M(12, 21) + C(12, 17, 12, 15, 12, 12.6) + M(12, 15.4) + C(7, 15.8, 3.6, 12.6, 3.4, 7) + C(8.8, 6.8, 11.8, 10, 12, 15.4) + Z + M(12, 15.4) + C(17, 15.8, 20.4, 12.6, 20.6, 7) + C(15.2, 6.8, 12.2, 10, 12, 15.4) + Z + ellipse(12, 4.6, 1.5),
    "heart": heart(12, 12.4, 8.8) + M(7.2, 11.4) + C(7.2, 9.6, 8, 8.5, 9.2, 8.2),
    # A day that ends.
    "death": arc(12, 14.6, 4.8, 180, 360) + line(2.8, 14.6, 21.2, 14.6) + line(5.6, 17.6, 18.4, 17.6) + line(9, 20.6, 15, 20.6) + line(12, 3, 12, 6.8) + line(10, 5, 12, 7, 14, 5),
    "sickness": M(3, 12.6) + L(7.4, 12.6, 9.6, 6, 13.4, 18.6, 15.8, 12.6, 21, 12.6),
    "kindness": petals(12, 12, 6, 2.4, 9.2, 3.4) + ellipse(12, 12, 1.5),
    "time": line(6, 3.4, 18, 3.4) + line(6, 20.6, 18, 20.6) + M(7.4, 3.4) + C(7.4, 8.4, 10.8, 9.6, 10.8, 12, 10.8, 14.4, 7.4, 15.6, 7.4, 20.6) + M(16.6, 3.4) + C(16.6, 8.4, 13.2, 9.6, 13.2, 12, 13.2, 14.4, 16.6, 15.6, 16.6, 20.6) + M(9.6, 18.2) + C(10.4, 16.8, 13.6, 16.8, 14.4, 18.2),
    "quran": M(12, 6.6) + C(9.6, 4.8, 6, 4.4, 2.8, 5.2) + L(2.8, 17.6) + C(6, 16.8, 9.6, 17.2, 12, 19, 14.4, 17.2, 18, 16.8, 21.2, 17.6) + L(21.2, 5.2) + C(18, 4.4, 14.4, 4.8, 12, 6.6) + Z + line(12, 6.6, 12, 19),
    # A cup with a line through it.
    "alcohol": M(7, 4) + L(17, 4) + C(17.4, 9.4, 15.6, 12.6, 12, 12.6, 8.4, 12.6, 6.6, 9.4, 7, 4) + Z + line(12, 12.6, 12, 19.8) + line(8.4, 19.8, 15.6, 19.8) + line(4, 19, 20, 5),
    # The meal at sunset: a bowl under the new moon.
    "fasting": M(3.6, 13.2) + L(20.4, 13.2) + C(20.2, 17.4, 16.8, 20.4, 12, 20.4, 7.2, 20.4, 3.8, 17.4, 3.6, 13.2) + Z + crescent(11.6, 6.4, 3.8, -35),
    # A string of beads.
    "remembrance": "".join(ellipse(12 + 7 * math.cos(math.radians(t)), 10.4 + 7 * math.sin(math.radians(t)), 1.55) for t in range(-90, 270, 40) if t != 70) + ellipse(12, 17.6, 1.7) + line(12, 19.3, 12, 22),
    # What rises from open hands.
    "supplication": M(3.4, 12) + C(3.6, 17, 7.2, 20.6, 12, 20.6, 16.8, 20.6, 20.4, 17, 20.6, 12) + M(7, 13.4) + C(7.6, 15.6, 9.4, 17, 12, 17, 14.4, 17, 16.4, 15.6, 17, 13.4) + star5(12, 7.4, 4.6),
    # A gate with light behind it.
    "paradise": M(4, 20.6) + L(4, 11) + C(4, 6.6, 7.6, 3.4, 12, 3.4, 16.4, 3.4, 20, 6.6, 20, 11) + L(20, 20.6) + M(4, 20.6) + L(9, 18.4, 9, 10.2, 4, 8.8) + M(20, 20.6) + L(15, 18.4, 15, 10.2, 20, 8.8) + star5(12, 13.6, 2.2),
    # A coin that falls into a box.
    "charity": M(4, 12) + L(20, 12, 20, 20.6, 4, 20.6) + Z + arc(12, 8.6, 5, 137, 403) + line(9, 16.4, 15, 16.4) + line(12, 6.8, 12, 9.6),
    "manners": star8(12, 12, 9.4) + star8(12, 12, 4.4),
    # The dome in Madinah.
    "prophet": M(5, 15.6) + C(3.6, 11, 6.4, 7.4, 12, 6.2, 17.6, 7.4, 20.4, 11, 19, 15.6) + Z + line(6.4, 15.6, 6.4, 20.6) + line(17.6, 15.6, 17.6, 20.6) + line(4, 20.6, 20, 20.6) + line(12, 15.6, 12, 20.6) + line(12, 6.2, 12, 4.8) + crescent(12, 3.2, 1.6, -90),
    # A reed pen and its line.
    "knowledge": M(19.8, 3.4) + L(20.8, 4.6) + C(18, 9.6, 14.2, 13.4, 9.6, 16.2) + L(6.8, 17.6, 7.8, 14.6) + C(10.8, 9.8, 14.8, 6, 19.8, 3.4) + Z + line(7.8, 14.6, 9.6, 16.2) + M(3.4, 20.6) + C(7.4, 19.2, 10, 21.8, 13.6, 20.4, 16, 19.5, 18, 20, 20.4, 20.6),
    # Not needs, but the two buttons over the feed: waves of sound, and what was learned.
    "sound": line(3.6, 10.4, 3.6, 13.6) + line(7.8, 7.4, 7.8, 16.6) + line(12, 4, 12, 20) + line(16.2, 7.4, 16.2, 16.6) + line(20.4, 10.4, 20.4, 13.6),
    "tune": line(4, 7.4, 12.6, 7.4) + line(18.6, 7.4, 20, 7.4) + ellipse(15.6, 7.4, 2.6) + line(4, 16.6, 5.4, 16.6) + line(11.4, 16.6, 20, 16.6) + ellipse(8.4, 16.6, 2.6),
}


def flatten(path):
    import re
    nums = [(m[0], [float(v) for v in re.findall(r"-?\d*\.?\d+", m[1])]) for m in re.findall(r"([MLCZ])([^MLCZ]*)", path)]
    lines, now = [], []
    for kind, n in nums:
        if kind == "M":
            now = [(n[0], n[1])]; lines.append(now)
        elif kind == "L":
            now += [(n[i], n[i + 1]) for i in range(0, len(n), 2)]
        elif kind == "C":
            for i in range(0, len(n), 6):
                a = now[-1]; b, c, d = (n[i], n[i + 1]), (n[i + 2], n[i + 3]), (n[i + 4], n[i + 5])
                for s in range(1, 17):
                    t = s / 16; u = 1 - t
                    now.append(tuple(u**3 * a[k] + 3 * u * u * t * b[k] + 3 * u * t * t * c[k] + t**3 * d[k] for k in (0, 1)))
        else:
            now.append(now[0])
    return lines


if __name__ == "__main__":
    with open(sys.argv[1], "w") as out:
        out.write("# The signs of the needs, as paths in a box of 24 by 24. Written by scripts/signs/needs.py.\n")
        for key, path in SIGNS.items():
            out.write(f"{key}\t{path}\n")
    if len(sys.argv) > 2:
        from PIL import Image, ImageDraw
        S, n = 7, 8
        rows = math.ceil(len(SIGNS) / n)
        im = Image.new("RGB", (n * 34 * S, rows * 40 * S), "#10183f"); d = ImageDraw.Draw(im)
        for i, (key, path) in enumerate(SIGNS.items()):
            x, y = (i % n * 34 + 5) * S, (i // n * 40 + 5) * S
            for pts in flatten(path):
                q = [(x + a * S, y + b * S) for a, b in pts]
                d.line(q, fill="white", width=int(1.6 * S), joint="curve")
                for a, b in (q[0], q[-1]):
                    r = .8 * S; d.ellipse((a - r, b - r, a + r, b + r), fill="white")
            d.text((x, y + 26 * S), key, fill="#ffcf9e", font_size=22)
        im.resize((im.width // 2, im.height // 2), Image.LANCZOS).save(sys.argv[2])
