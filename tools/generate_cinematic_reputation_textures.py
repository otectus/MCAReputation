#!/usr/bin/env python3
"""
Deterministic generator for MCAReputation's Stoneborn brown/bronze/gold 256x256 GUI atlas
(textures/gui/cinematic/reputation.png and textures/gui/reputation.png) featuring crisp 32x32 icons.

Run from /home/otectus/Projects/Mods/MCAReputation (or anywhere):
    python3 tools/generate_cinematic_reputation_textures.py
    python3 tools/generate_cinematic_reputation_textures.py --check
"""

from __future__ import annotations

import argparse
import hashlib
import math
import os
import sys
from pathlib import Path

from PIL import Image, ImageDraw

REPO_ROOT = Path(__file__).resolve().parent.parent
OUT_CINEMATIC = REPO_ROOT / "src/main/resources/assets/mcareputation/textures/gui/cinematic/reputation.png"
OUT_FALLBACK = REPO_ROOT / "src/main/resources/assets/mcareputation/textures/gui/reputation.png"
PREVIEW_PATH = REPO_ROOT / "build" / "mcareputation_preview.png"

SHEET_SIZE = 256

# Warm Stoneborn color palette (zero blue-dominant pixels)
TRANSPARENT = (0, 0, 0, 0)
INK_DARK = (17, 19, 21, 255)
INK_SEPIA = (32, 22, 14, 255)

WALNUT_DEEP = (24, 26, 28, 255)
WALNUT_BG = (36, 38, 41, 255)
WALNUT_MID = (49, 52, 56, 255)
WALNUT_WARM = (67, 71, 74, 255)

BRONZE_DARK = (48, 51, 54, 255)
BRONZE_MID = (67, 71, 74, 255)
BRONZE_BRIGHT = (85, 89, 92, 255)
GOLD_LIGHT = (100, 104, 103, 255)
GOLD_BRIGHT = (121, 124, 123, 255)
GOLD_SHINE = (149, 149, 140, 255)

LEATHER_DARK = (69, 74, 80, 255)
LEATHER_MID = (80, 85, 90, 255)
LEATHER_LIGHT = (96, 101, 105, 255)

RIBBON_DARK = (80, 54, 54, 255)
RIBBON_MID = (115, 77, 72, 255)
RIBBON_LIGHT = (153, 114, 103, 255)

CRIMSON_DARK = (114, 67, 67, 255)
CRIMSON_MID = (165, 99, 96, 255)
CRIMSON_BRIGHT = (188, 119, 112, 255)

PARCHMENT_BASE = (214, 205, 186, 255)
PARCHMENT_LIGHT = (225, 216, 198, 255)
PARCHMENT_GRAIN = (207, 197, 177, 255)
PARCHMENT_SHADE = (171, 160, 141, 255)

IVORY_BRIGHT = (248, 240, 222, 255)
IVORY_MID = (224, 210, 182, 255)
IVORY_SHADE = (176, 156, 122, 255)


def put(img: Image.Image, x: int, y: int, col: tuple[int, int, int, int]) -> None:
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), col)


def draw_panel_frame(sheet: Image.Image, u: int, v: int, w: int = 48, h: int = 48) -> None:
    """48x48 dark walnut + gilded bronze outer container frame (corner=10)."""
    for y in range(h):
        for x in range(w):
            dx = w - 1 - x
            dy = h - 1 - y
            d = min(x, y, dx, dy)
            # Chamfer outer 2-px corners cleanly
            if (x + y < 2) or (dx + y < 2) or (x + dy < 2) or (dx + dy < 2):
                col = TRANSPARENT
            elif (x + y == 2) or (dx + y == 2) or (x + dy == 2) or (dx + dy == 2) or d == 0:
                col = INK_DARK
            elif d == 1:
                col = GOLD_BRIGHT if (x < 6 and y < 6) or (dx < 6 and dy < 6) or y == 1 or x == 1 else BRONZE_BRIGHT
            elif d == 2:
                col = BRONZE_MID if (x + y) % 5 != 0 else GOLD_LIGHT
            elif d == 3:
                col = INK_DARK
            elif d == 4:
                col = BRONZE_DARK
            else:
                # Dark walnut texture grain inside panel
                grain = ((x * 7 + y * 13) ^ (x * y)) & 15
                if d == 5 and (x % 4 == 0 or y % 4 == 0):
                    col = WALNUT_MID
                elif grain < 2:
                    col = WALNUT_DEEP
                elif grain == 15:
                    col = WALNUT_MID
                else:
                    col = WALNUT_BG
            put(sheet, u + x, v + y, col)

    # Ornate corner rivets within 10x10 corner slices
    for cx, cy in [(4, 4), (w - 6, 4), (4, h - 6), (w - 6, h - 6)]:
        put(sheet, u + cx, v + cy, GOLD_SHINE)
        put(sheet, u + cx + 1, v + cy, GOLD_BRIGHT)
        put(sheet, u + cx, v + cy + 1, BRONZE_BRIGHT)
        put(sheet, u + cx + 1, v + cy + 1, BRONZE_DARK)


def draw_parchment_well(sheet: Image.Image, u: int, v: int, w: int = 48, h: int = 48) -> None:
    """48x48 aged Stoneborn parchment ledger well (corner=8)."""
    for y in range(h):
        for x in range(w):
            dx = w - 1 - x
            dy = h - 1 - y
            d = min(x, y, dx, dy)
            if d == 0:
                col = INK_DARK
            elif d == 1:
                col = BRONZE_DARK if (x < w - 2 and y < h - 2) else BRONZE_MID
            elif d == 2:
                col = BRONZE_MID if (x == 2 or y == 2) else GOLD_LIGHT
            elif d == 3:
                col = PARCHMENT_SHADE
            else:
                # Subtle organic paper fiber variation staying strictly within bright parchment range
                hval = ((x * 19 + y * 31) ^ (x * 7 - y * 11)) & 31
                if x < 6 and y < 6 or dx < 6 and y < 6 or x < 6 and dy < 6 or dx < 6 and dy < 6:
                    # Corner flourish tint
                    if min(x, dx) + min(y, dy) == 8:
                        col = PARCHMENT_SHADE
                    else:
                        col = PARCHMENT_LIGHT if hval < 10 else PARCHMENT_BASE
                elif hval < 5:
                    col = PARCHMENT_LIGHT
                elif hval > 27:
                    col = PARCHMENT_GRAIN
                else:
                    col = PARCHMENT_BASE
            put(sheet, u + x, v + y, col)


def draw_title_banner(sheet: Image.Image, u: int, v: int, w: int = 128, h: int = 24) -> None:
    """128x24 Stoneborn chamfered title plaque with russet leather side tabs (sideSlice=20)."""
    for y in range(h):
        for x in range(w):
            dx = w - 1 - x
            dy = h - 1 - y
            # Chamfer top corners cleanly (rows 0..1) and bottom edge
            if y == 0 or y == h - 1:
                col = TRANSPARENT
                put(sheet, u + x, v + y, col)
                continue
            # Swallowtail / leather ribbon wings on left [2..17] and right [w-18..w-3]
            if x < 18 or dx < 18:
                lx = x if x < 18 else dx
                if y < 4 or y >= h - 4:
                    col = TRANSPARENT
                elif lx < (y - 12 if y >= 12 else 11 - y):
                    col = TRANSPARENT
                elif lx == (y - 12 if y >= 12 else 11 - y) or y == 4 or y == h - 5 or lx == 17:
                    col = INK_DARK
                elif y == 5:
                    col = GOLD_BRIGHT
                elif y == 6:
                    col = RIBBON_LIGHT
                elif y >= h - 6:
                    col = RIBBON_DARK
                else:
                    col = RIBBON_MID
                put(sheet, u + x, v + y, col)
                continue

            # Center plaque [18 .. w-19]
            px = x - 18
            pw = w - 36
            pdx = pw - 1 - px
            corner_cut = (px == 0 and (y <= 2 or y >= h - 3)) or (pdx == 0 and (y <= 2 or y >= h - 3))
            if corner_cut:
                col = TRANSPARENT
            elif y == 1 or y == h - 2 or px == 0 or pdx == 0 or (px <= 1 and (y == 3 or y == h - 4)) or (pdx <= 1 and (y == 3 or y == h - 4)):
                col = INK_DARK
            elif y == 2:
                col = GOLD_SHINE if 6 < px < pw - 7 else GOLD_BRIGHT
            elif y == h - 3 or px == 1 or pdx == 1:
                col = BRONZE_MID
            elif y == 3 or y == h - 4 or px == 2 or pdx == 2:
                col = BRONZE_DARK
            else:
                # Subtle horizontal bronze filigree gradient inside walnut core
                col = WALNUT_MID if y in (5, h - 6) else WALNUT_BG
            put(sheet, u + x, v + y, col)

    # Rivets at plaque ends
    for rx in (22, w - 24):
        for ry in (5, h - 7):
            put(sheet, u + rx, v + ry, GOLD_BRIGHT)
            put(sheet, u + rx + 1, v + ry, BRONZE_BRIGHT)


def draw_button_plate(
    sheet: Image.Image,
    u: int,
    v: int,
    w: int = 96,
    h: int = 24,
    mode: str = "idle",
) -> None:
    """96x24 nine-slice button plate (corner=5)."""
    if mode == "hover":
        top_edge = GOLD_SHINE
        rim_top = GOLD_BRIGHT
        rim_bot = BRONZE_BRIGHT
        inner_bevel_top = LEATHER_LIGHT
        inner_bevel_bot = BRONZE_DARK
        fill_top = LEATHER_MID
        fill_bot = LEATHER_DARK
    elif mode == "disabled":
        top_edge = BRONZE_DARK
        rim_top = BRONZE_DARK
        rim_bot = WALNUT_MID
        inner_bevel_top = WALNUT_MID
        inner_bevel_bot = WALNUT_DEEP
        fill_top = WALNUT_BG
        fill_bot = WALNUT_DEEP
    else:  # idle
        top_edge = GOLD_LIGHT
        rim_top = BRONZE_BRIGHT
        rim_bot = BRONZE_DARK
        inner_bevel_top = WALNUT_WARM
        inner_bevel_bot = WALNUT_DEEP
        fill_top = WALNUT_MID
        fill_bot = WALNUT_BG

    for y in range(h):
        for x in range(w):
            dx = w - 1 - x
            dy = h - 1 - y
            if (x == 0 and y == 0) or (dx == 0 and y == 0) or (x == 0 and dy == 0) or (dx == 0 and dy == 0):
                col = TRANSPARENT
            elif x == 0 or y == 0 or dx == 0 or dy == 0:
                col = INK_DARK
            elif y == 1:
                col = top_edge
            elif x == 1 or dx == 1:
                col = rim_top
            elif y == h - 2:
                col = rim_bot
            elif y == 2 or x == 2:
                col = inner_bevel_top
            elif dy == 2 or dx == 2:
                col = inner_bevel_bot
            else:
                col = fill_top if y < h // 2 else fill_bot
            put(sheet, u + x, v + y, col)


def draw_toast_plaque(sheet: Image.Image, u: int = 96, v: int = 144, w: int = 160, h: int = 32) -> None:
    """160x32 ornate Stoneborn toast plaque with left 24x24 medallion recess."""
    for y in range(h):
        for x in range(w):
            dx = w - 1 - x
            dy = h - 1 - y
            if (x + y < 2) or (dx + y < 2) or (x + dy < 2) or (dx + dy < 2):
                col = TRANSPARENT
            elif (x + y == 2) or (dx + y == 2) or (x + dy == 2) or (dx + dy == 2) or x == 0 or y == 0 or dx == 0 or dy == 0:
                col = INK_DARK
            elif x == 1 or y == 1 or dx == 1 or dy == 1:
                col = GOLD_BRIGHT if (y <= 3 or x <= 3) else BRONZE_BRIGHT
            elif x == 2 or y == 2 or dx == 2 or dy == 2:
                col = BRONZE_DARK
            elif 4 <= x <= 27 and 4 <= y <= 27:
                # Left medallion recess
                mx, my = x - 4, y - 4
                if mx == 0 or my == 0 or mx == 23 or my == 23:
                    col = BRONZE_MID if (mx == 23 or my == 23) else INK_DARK
                elif mx == 1 or my == 1 or mx == 22 or my == 22:
                    col = GOLD_LIGHT if (mx in (22, 1) and my in (22, 1)) else BRONZE_DARK
                else:
                    col = WALNUT_DEEP if ((mx + my) % 2 == 0) else WALNUT_BG
            else:
                col = WALNUT_MID if y in (4, h - 5) else WALNUT_BG
            put(sheet, u + x, v + y, col)

    # Corner accents
    for cx, cy in [(4, 3), (w - 5, 3), (4, h - 4), (w - 5, h - 4)]:
        put(sheet, u + cx, v + cy, GOLD_SHINE)


def draw_progress_and_scroll(sheet: Image.Image) -> None:
    """Progress bar, separator, and scrollbar pieces matching GuiTextures UVs."""
    # Progress track: (0, 144), 16x7, cap=3
    for y in range(7):
        for x in range(16):
            if y == 0 or y == 6 or x == 0 or x == 15:
                col = INK_DARK
            elif y == 1 or x == 1:
                col = WALNUT_DEEP
            elif y == 5 or x == 14:
                col = BRONZE_MID
            else:
                col = WALNUT_BG
            put(sheet, x, 144 + y, col)

    # Progress fill: (24, 144), 16x5, cap=2
    fill_rows = [GOLD_SHINE, GOLD_BRIGHT, GOLD_LIGHT, BRONZE_BRIGHT, BRONZE_MID]
    for y in range(5):
        for x in range(16):
            if x == 0 or x == 15:
                col = BRONZE_MID
            elif x == 1:
                col = GOLD_BRIGHT
            else:
                col = fill_rows[y]
            put(sheet, 24 + x, 144 + y, col)

    # Engraved rule: (40, 144), 24x3, cap=4
    for y in range(3):
        for x in range(24):
            if x == 0 or x == 23:
                col = BRONZE_DARK
            elif x == 1 or x == 22:
                col = GOLD_BRIGHT
            elif y == 0:
                col = INK_DARK
            elif y == 1:
                col = GOLD_LIGHT if (x % 4 == 0) else BRONZE_BRIGHT
            else:
                col = BRONZE_DARK
            put(sheet, 40 + x, 144 + y, col)

    # Scroll groove: (0, 160), 14x24, cap=4
    for y in range(24):
        for x in range(14):
            if x == 0 or y == 0 or x == 13 or y == 23:
                col = INK_DARK
            elif x == 1 or y == 1:
                col = WALNUT_DEEP
            elif x == 12 or y == 22:
                col = BRONZE_DARK
            elif x in (6, 7):
                col = WALNUT_DEEP
            else:
                col = WALNUT_BG
            put(sheet, x, 160 + y, col)

    # Scroll thumb: (16, 160), 12x24, cap=4
    for y in range(24):
        for x in range(12):
            if x == 0 or y == 0 or x == 11 or y == 23:
                col = INK_DARK
            elif y == 1 or x == 1:
                col = GOLD_BRIGHT if y == 1 else GOLD_LIGHT
            elif y == 22 or x == 10:
                col = BRONZE_DARK
            elif y % 2 == 0 and 3 <= x <= 8 and 3 <= y <= 20:
                col = BRONZE_MID
            else:
                col = BRONZE_BRIGHT
            put(sheet, 16 + x, 160 + y, col)


def render_icon_grid(sheet: Image.Image) -> None:
    """
    Renders 6 crisp 32x32 icons along row y=192..223 (columns 0..5 -> x = idx*32).
    All pixels remain within [2..29] so 2px margin is transparent (zero edge touch).
    """

    def canvas() -> Image.Image:
        return Image.new("RGBA", (32, 32), TRANSPARENT)

    def add_dark_outline(im: Image.Image) -> Image.Image:
        out = im.copy()
        px = im.load()
        for y in range(1, 31):
            for x in range(1, 31):
                if px[x, y][3] == 0:
                    for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                        if px[nx, ny][3] > 0:
                            out.putpixel((x, y), INK_DARK)
                            break
        return out

    # Icon 0 (0, 192): LAUREL / Standing crest - twin golden laurel wreath + burnished brass crest
    im0 = canvas()
    d0 = ImageDraw.Draw(im0)
    # Center wooden heraldic shield
    d0.polygon([(11, 8), (20, 8), (21, 18), (16, 25), (15, 25), (10, 18)], fill=LEATHER_DARK)
    d0.polygon([(12, 9), (19, 9), (20, 17), (16, 23), (15, 23), (11, 17)], fill=CRIMSON_MID)
    d0.line([(16, 10), (16, 22)], fill=GOLD_BRIGHT, width=2)
    d0.line([(12, 14), (19, 14)], fill=GOLD_BRIGHT, width=2)
    d0.point([(15, 13), (16, 13)], fill=GOLD_SHINE)
    # Left & Right Golden Laurel Leaves flanking shield
    leaf_coords_l = [(7, 19), (6, 15), (7, 11), (9, 7), (9, 23), (12, 26)]
    for lx, ly in leaf_coords_l:
        rx = 31 - lx
        d0.ellipse([lx - 2, ly - 1, lx + 1, ly + 2], fill=GOLD_BRIGHT)
        d0.point((lx - 1, ly), fill=GOLD_SHINE)
        d0.ellipse([rx - 1, ly - 1, rx + 2, ly + 2], fill=GOLD_BRIGHT)
        d0.point((rx + 1, ly), fill=GOLD_SHINE)
    im0 = add_dark_outline(im0)
    sheet.paste(im0, (0, 192), im0)

    # Icon 1 (32, 192): CHEVRON_LEFT - crisp shadowed gilded left arrow
    im1 = canvas()
    d1 = ImageDraw.Draw(im1)
    pts_l = [(8, 16), (20, 5), (24, 9), (16, 16), (24, 23), (20, 27)]
    d1.polygon(pts_l, fill=GOLD_BRIGHT)
    d1.line([(9, 16), (20, 6), (23, 9), (15, 16)], fill=GOLD_SHINE, width=2)
    d1.line([(16, 16), (23, 22), (20, 26)], fill=BRONZE_BRIGHT, width=2)
    im1 = add_dark_outline(im1)
    sheet.paste(im1, (32, 192), im1)

    # Icon 2 (64, 192): CHEVRON_RIGHT - crisp mirrored right arrow
    im2 = canvas()
    d2 = ImageDraw.Draw(im2)
    pts_r = [(23, 16), (11, 5), (7, 9), (15, 16), (7, 23), (11, 27)]
    d2.polygon(pts_r, fill=GOLD_BRIGHT)
    d2.line([(22, 16), (11, 6), (8, 9), (16, 16)], fill=GOLD_SHINE, width=2)
    d2.line([(15, 16), (8, 22), (11, 26)], fill=BRONZE_BRIGHT, width=2)
    im2 = add_dark_outline(im2)
    sheet.paste(im2, (64, 192), im2)

    # Icon 3 (96, 192): LEDGER - warm bound parchment book with crimson wax seal
    im3 = canvas()
    d3 = ImageDraw.Draw(im3)
    d3.rectangle([6, 6, 25, 25], fill=LEATHER_MID)
    d3.rectangle([8, 7, 23, 24], fill=PARCHMENT_BASE)
    d3.rectangle([6, 6, 9, 25], fill=BRONZE_DARK)
    for ly in (10, 13, 16):
        d3.line([(12, ly), (21, ly)], fill=INK_SEPIA)
    # Wax seal bottom-right
    d3.ellipse([18, 17, 26, 25], fill=CRIMSON_MID)
    d3.ellipse([20, 19, 24, 23], fill=CRIMSON_BRIGHT)
    d3.polygon([(20, 24), (21, 28), (22, 25)], fill=CRIMSON_DARK)
    d3.polygon([(23, 24), (24, 28), (25, 25)], fill=CRIMSON_DARK)
    im3 = add_dark_outline(im3)
    sheet.paste(im3, (96, 192), im3)

    # Icon 4 (128, 192): MEDALLION - Tier Milestone radiant gold star medal over crimson ribbon
    im4 = canvas()
    d4 = ImageDraw.Draw(im4)
    # Ribbon tails
    d4.polygon([(11, 18), (15, 18), (13, 28), (9, 27)], fill=CRIMSON_MID)
    d4.polygon([(16, 18), (20, 18), (22, 27), (18, 28)], fill=CRIMSON_DARK)
    # Radiant octagonal gold medallion
    cx, cy = 15.5, 13.5
    outer = []
    for i in range(16):
        ang = -math.pi / 2 + i * math.pi / 8
        rad = 10.2 if i % 2 == 0 else 6.6
        outer.append((round(cx + rad * math.cos(ang)), round(cy + rad * math.sin(ang))))
    d4.polygon(outer, fill=BRONZE_BRIGHT)
    inner = []
    for i in range(16):
        ang = -math.pi / 2 + i * math.pi / 8
        rad = 8.4 if i % 2 == 0 else 4.8
        inner.append((round(cx + rad * math.cos(ang)), round(cy + rad * math.sin(ang))))
    d4.polygon(inner, fill=GOLD_BRIGHT)
    d4.ellipse([12, 10, 19, 17], fill=CRIMSON_MID)
    d4.ellipse([14, 12, 17, 15], fill=GOLD_SHINE)
    im4 = add_dark_outline(im4)
    sheet.paste(im4, (128, 192), im4)

    # Icon 5 (160, 192): QUILL - Ivory feather quill & brass inkpot
    im5 = canvas()
    d5 = ImageDraw.Draw(im5)
    # Brass inkpot bottom-left
    d5.rectangle([6, 19, 14, 26], fill=BRONZE_MID)
    d5.rectangle([7, 17, 13, 19], fill=GOLD_BRIGHT)
    d5.rectangle([8, 21, 12, 25], fill=WALNUT_WARM)
    # Ivory feather diagonally into pot
    d5.polygon([(11, 21), (22, 6), (26, 7), (25, 12), (14, 22)], fill=IVORY_MID)
    d5.polygon([(12, 20), (22, 7), (25, 8), (15, 19)], fill=IVORY_BRIGHT)
    d5.line([(10, 22), (24, 8)], fill=GOLD_LIGHT, width=1)
    im5 = add_dark_outline(im5)
    sheet.paste(im5, (160, 192), im5)


def build_sheet() -> Image.Image:
    sheet = Image.new("RGBA", (SHEET_SIZE, SHEET_SIZE), TRANSPARENT)
    draw_panel_frame(sheet, 0, 0, 48, 48)
    draw_parchment_well(sheet, 56, 0, 48, 48)
    draw_title_banner(sheet, 112, 0, 128, 24)
    draw_button_plate(sheet, 0, 56, 96, 24, "idle")
    draw_button_plate(sheet, 0, 84, 96, 24, "hover")
    draw_button_plate(sheet, 0, 112, 96, 24, "disabled")
    draw_toast_plaque(sheet, 96, 144, 160, 32)
    draw_progress_and_scroll(sheet)
    render_icon_grid(sheet)
    return sheet


def audit_sheet(sheet: Image.Image) -> tuple[int, list[int]]:
    blue_pixels = 0
    px = sheet.load()
    for y in range(sheet.height):
        for x in range(sheet.width):
            r, g, b, a = px[x, y]
            if a > 16 and b > r + 10 and b > g + 6:
                blue_pixels += 1
    edge_touches: list[int] = []
    for idx in range(6):
        u0 = idx * 32
        for y in range(192, 224):
            for x in range(u0, u0 + 32):
                lx, ly = x - u0, y - 192
                if (lx in (0, 31) or ly in (0, 31)) and px[x, y][3] > 0:
                    edge_touches.append(idx)
                    break
            else:
                continue
            break
    return blue_pixels, edge_touches


def write_preview(sheet: Image.Image) -> None:
    PREVIEW_PATH.parent.mkdir(parents=True, exist_ok=True)
    # Composite zoomed 2x sheet alongside 4x icon strip on dark walnut backdrop
    preview = Image.new("RGBA", (544, 672), WALNUT_DEEP)
    zoomed = sheet.resize((512, 512), Image.Resampling.NEAREST)
    preview.paste(zoomed, (16, 16), zoomed)
    draw = ImageDraw.Draw(preview)
    for i in range(6):
        cell = sheet.crop((i * 32, 192, (i + 1) * 32, 224)).resize((80, 80), Image.Resampling.NEAREST)
        bx = 20 + i * 86
        by = 548
        draw.rectangle([bx - 2, by - 2, bx + 81, by + 81], outline=GOLD_BRIGHT, fill=WALNUT_BG)
        preview.paste(cell, (bx, by), cell)
    preview.save(PREVIEW_PATH, "PNG")


def png_bytes(img: Image.Image) -> bytes:
    from io import BytesIO
    buf = BytesIO()
    img.save(buf, format="PNG", optimize=False)
    return buf.getvalue()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()

    sheet = build_sheet()
    blue_count, edge_touches = audit_sheet(sheet)
    if blue_count > 0 or edge_touches:
        print(f"AUDIT FAIL: blue_pixels={blue_count}, edge_touches={edge_touches}", file=sys.stderr)
        return 1

    if args.check:
        expected = hashlib.sha256(png_bytes(sheet)).hexdigest()
        for target in (OUT_CINEMATIC, OUT_FALLBACK):
            if not target.exists():
                print(f"MISSING: {target}", file=sys.stderr)
                return 1
            actual_img = Image.open(target).convert("RGBA")
            if actual_img.size != (SHEET_SIZE, SHEET_SIZE) or list(actual_img.getdata()) != list(sheet.getdata()):
                print(f"MISMATCH: {target}", file=sys.stderr)
                return 1
        print(f"OK: MCAReputation 256x256 textures match ({expected[:12]}), blue_pixels=0, edge_touches=[]")
        return 0

    for target in (OUT_CINEMATIC, OUT_FALLBACK):
        target.parent.mkdir(parents=True, exist_ok=True)
        sheet.save(target, "PNG")
    write_preview(sheet)
    print(f"Wrote {OUT_CINEMATIC}, {OUT_FALLBACK}, and {PREVIEW_PATH}; blue_pixels=0, edge_touches=[]")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
