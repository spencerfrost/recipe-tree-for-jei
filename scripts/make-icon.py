#!/usr/bin/env python3
"""32x32 pixel-art icon for Recipe Tree for JEI: a Minecraft-style panel with a recipe tree.

Usage: scripts/make-icon.py <out-dir>  (writes icon32.png, icon128.png, icon512.png)
"""
import sys
from PIL import Image

W = 32
img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
px = img.load()

def rect(x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = c

# Panel: vanilla GUI grey with a bevel and black outline, rounded corners.
rect(1, 1, 30, 30, (198, 198, 198, 255))
for i in range(1, 31):
    px[i, 0] = px[i, 31] = px[0, i] = px[31, i] = (0, 0, 0, 255)
rect(1, 1, 29, 2, (255, 255, 255, 255)); rect(1, 1, 2, 29, (255, 255, 255, 255))
rect(2, 29, 30, 30, (85, 85, 85, 255)); rect(29, 2, 30, 30, (85, 85, 85, 255))
px[1, 30] = px[30, 1] = (198, 198, 198, 255)

def slot(x, y):  # 10x10 slot, top-left at x,y
    rect(x, y, x + 9, y + 9, (139, 139, 139, 255))
    rect(x, y, x + 8, y, (55, 55, 55, 255)); rect(x, y, x, y + 8, (55, 55, 55, 255))
    rect(x + 1, y + 9, x + 9, y + 9, (255, 255, 255, 255)); rect(x + 9, y + 1, x + 9, y + 9, (255, 255, 255, 255))

def sprite(x, y, rows, pal):
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch != ".":
                px[x + i, y + j] = pal[ch]

LINE = (63, 63, 63, 255)
# Top slot 11..20 x 3..12; children slots at x 4..13 and 18..27, y 18..27.
rect(15, 13, 16, 14, LINE)
rect(8, 15, 23, 15, LINE)
rect(8, 16, 9, 17, LINE); rect(22, 16, 23, 17, LINE)

slot(11, 3)
slot(4, 18); slot(18, 18)

D = {"h": (209, 255, 250, 255), "d": (74, 237, 217, 255), "e": (32, 162, 150, 255),
     "o": (14, 63, 54, 255), "k": (137, 103, 39, 255), "K": (104, 78, 30, 255), "l": (40, 30, 11, 255)}
# Diamond pickaxe (8x8)
sprite(12, 4, [
    ".ohhhho.",
    "oddddddo",
    "eo.kK.oe",
    "...kK...",
    "...kK...",
    "...kK...",
    "...kK...",
    "...lK..."], D)
# Diamond
sprite(5, 19, [
    "..hhhh..",
    ".hddddd.",
    "hdhdddde",
    "dddddeee",
    ".ddddee.",
    "..ddee..",
    "...de...",
    "........"], D)
# Stick
sprite(19, 19, [
    "......lk",
    ".....lkK",
    "....lkK.",
    "...lkK..",
    "..lkK...",
    ".lkK....",
    "lkK.....",
    "lK......"], D)

out = sys.argv[1]
img.save(out + "/icon32.png")
img.resize((512, 512), Image.NEAREST).save(out + "/icon512.png")
img.resize((128, 128), Image.NEAREST).save(out + "/icon128.png")
