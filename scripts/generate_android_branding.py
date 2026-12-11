#!/usr/bin/env python3
"""Generate Burrow Android vector and compatibility icon resources from the supplied logo."""

from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "assets/brand/originals/burrow-dark.png"
RES = ROOT / "app/src/main/res"
EXPORTS = ROOT / "assets/brand/exports"
INK = (11, 11, 13, 255)


def simplify(points: list[tuple[float, float]], epsilon: float = 0.2) -> list[tuple[float, float]]:
    """Ramer-Douglas-Peucker simplification for the downsampled 66 px contour."""
    if len(points) < 3:
        return points
    start, end = points[0], points[-1]
    dx, dy = end[0] - start[0], end[1] - start[1]
    denom = dx * dx + dy * dy
    best_index, best_distance = 0, -1.0
    for i, point in enumerate(points[1:-1], 1):
        if denom == 0:
            distance = math.hypot(point[0] - start[0], point[1] - start[1])
        else:
            cross = abs(dy * point[0] - dx * point[1] + end[0] * start[1] - end[1] * start[0])
            distance = cross / math.sqrt(denom)
        if distance > best_distance:
            best_index, best_distance = i, distance
    if best_distance > epsilon:
        left = simplify(points[: best_index + 1], epsilon)
        right = simplify(points[best_index:], epsilon)
        return left[:-1] + right
    return [start, end]


def contours(
    alpha: Image.Image,
    bounds: tuple[int, int, int, int],
    scale: float,
    offset_x: float,
    offset_y: float,
) -> list[list[tuple[float, float]]]:
    """Trace subpixel alpha contours and scale them into the 66 dp safe-zone viewport."""
    values = alpha.load()
    segments: list[tuple[tuple[float, float], tuple[float, float]]] = []
    threshold = 128

    def crossing(a: tuple[int, int], b: tuple[int, int], va: int, vb: int) -> tuple[float, float]:
        amount = (threshold - va) / (vb - va)
        return (a[0] + (b[0] - a[0]) * amount, a[1] + (b[1] - a[1]) * amount)

    for y in range(alpha.height - 1):
        for x in range(alpha.width - 1):
            corners = [
                ((x, y), values[x, y]),
                ((x + 1, y), values[x + 1, y]),
                ((x + 1, y + 1), values[x + 1, y + 1]),
                ((x, y + 1), values[x, y + 1]),
            ]
            crossings: list[tuple[int, tuple[float, float]]] = []
            for edge in range(4):
                start, end = corners[edge], corners[(edge + 1) % 4]
                if (start[1] >= threshold) != (end[1] >= threshold):
                    crossings.append((edge, crossing(start[0], end[0], start[1], end[1])))
            if len(crossings) == 2:
                segments.append((crossings[0][1], crossings[1][1]))
            elif len(crossings) == 4:
                by_edge = dict(crossings)
                top_left_inside = corners[0][1] >= threshold
                center_inside = sum(value for _, value in corners) / 4 >= threshold
                around_corners = ((0, 1), (2, 3)) if top_left_inside == center_inside else ((0, 3), (1, 2))
                for first, second in around_corners:
                    segments.append((by_edge[first], by_edge[second]))

    adjacency: dict[tuple[float, float], list[int]] = {}
    normalized: list[tuple[tuple[float, float], tuple[float, float]]] = []
    for a, b in segments:
        a = (round(a[0], 4), round(a[1], 4))
        b = (round(b[0], 4), round(b[1], 4))
        edge_id = len(normalized)
        normalized.append((a, b))
        adjacency.setdefault(a, []).append(edge_id)
        adjacency.setdefault(b, []).append(edge_id)

    used: set[int] = set()
    loops: list[list[tuple[float, float]]] = []
    left, top, right, bottom = bounds
    for edge_id, (start, _) in enumerate(normalized):
        if edge_id in used:
            continue
        points = [start]
        current_edge, current = edge_id, start
        while True:
            used.add(current_edge)
            a, b = normalized[current_edge]
            next_point = b if current == a else a
            if next_point == start:
                break
            points.append(next_point)
            candidates = [candidate for candidate in adjacency[next_point] if candidate not in used]
            if not candidates:
                points = []
                break
            current_edge, current = candidates[0], next_point
        if len(points) < 3:
            continue
        mapped = [((x - left) * scale + offset_x, (y - top) * scale + offset_y) for x, y in points]
        simplified = simplify(mapped + [mapped[0]])
        if len(simplified) >= 4:
            loops.append(simplified[:-1])
    return loops


def path_data(loops: list[list[tuple[float, float]]]) -> str:
    pieces: list[str] = []
    for loop in loops:
        if len(loop) < 3:
            continue
        count = len(loop)
        commands = [f"M{loop[0][0]:.2f},{loop[0][1]:.2f}"]
        # Catmull-Rom to cubic Bezier keeps the traced contour smooth at vector sizes
        # while following the raster boundary within a fraction of one viewport pixel.
        for index in range(count):
            p0, p1 = loop[(index - 1) % count], loop[index]
            p2, p3 = loop[(index + 1) % count], loop[(index + 2) % count]
            c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
            c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
            commands.append(
                f"C{c1[0]:.2f},{c1[1]:.2f} {c2[0]:.2f},{c2[1]:.2f} {p2[0]:.2f},{p2[1]:.2f}"
            )
        commands.append("Z")
        pieces.append(" ".join(commands))
    return " ".join(pieces)


def main() -> None:
    original = Image.open(SOURCE).convert("RGBA")
    alpha = original.getchannel("A")
    # Supplied PNGs contain low-alpha edge dust. Box-filter once to icon scale and
    # retain the two actual logo islands (arch and threshold), excluding that dust.
    small_alpha = alpha.resize((256, 256), Image.Resampling.LANCZOS)
    small = small_alpha.point(lambda value: 255 if value >= 128 else 0)
    bounds = small.getbbox()
    if bounds is None:
        raise RuntimeError("The canonical logo has no visible pixels")
    crop = small.crop(bounds)
    # Trace at the target safe-zone resolution, retaining the source aspect ratio.
    width, height = crop.size
    scale = 62.0 / max(width, height)
    resized = crop.resize((round(width * scale), round(height * scale)), Image.Resampling.LANCZOS)
    target = Image.new("L", (66, 66), 0)
    x = (66 - resized.width) // 2
    y = round((66 - resized.height) / 2 - 0.75)  # Slight upward optical correction for the heavy base.
    target.paste(resized, (x, y))
    loops = contours(small_alpha, bounds, scale, x, float(y))
    data = path_data(loops)
    if not data:
        raise RuntimeError("Logo contour tracing produced no paths")

    drawable = RES / "drawable"
    drawable.mkdir(parents=True, exist_ok=True)
    vector = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="66dp"
    android:height="66dp"
    android:viewportWidth="66"
    android:viewportHeight="66">
    <path android:fillColor="#FFFFFFFF" android:pathData="{data}" />
</vector>
'''
    (drawable / "burrow_mark.xml").write_text(vector, encoding="utf-8")

    # Compatibility icons are the only raster derivatives; retain the supplied colors.
    original_bounds = tuple(
        round(value * original.size[index % 2] / 256)
        for index, value in enumerate(bounds)
    )
    art = original.crop(original_bounds)
    for density, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        mipmap = RES / f"mipmap-{density}"
        mipmap.mkdir(parents=True, exist_ok=True)
        visible = round(size * 62 / 108)
        ratio = min(visible / art.width, visible / art.height)
        art_size = (max(1, round(art.width * ratio)), max(1, round(art.height * ratio)))
        art_scaled = art.resize(art_size, Image.Resampling.LANCZOS)
        canvas = Image.new("RGBA", (size, size), INK)
        canvas.alpha_composite(art_scaled, ((size - art_size[0]) // 2, (size - art_size[1]) // 2))
        for suffix in ("", "_round"):
            canvas.save(mipmap / f"ic_launcher{suffix}.png", optimize=True)

    EXPORTS.mkdir(parents=True, exist_ok=True)
    t3_size = 1024
    brand_background = Image.new("RGBA", (t3_size, t3_size), INK)
    centered = original.resize((t3_size, t3_size), Image.Resampling.LANCZOS)
    brand_background.alpha_composite(centered)
    brand_background.convert("RGB").save(EXPORTS / "burrow-t3code.png", optimize=True)
    print(f"Generated vector with {len(loops)} loops and {sum(len(p) for p in loops)} vertices")
    print("Safe-zone art bounds:", target.getbbox())


if __name__ == "__main__":
    main()
