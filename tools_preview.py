#!/usr/bin/env python3
"""Render the postal-cheque preview with the same coordinates as drawPaper()
in MainActivity.java (image pixels, 1438x601), example data."""
from PIL import Image, ImageDraw, ImageFont
from pathlib import Path

ROOT = Path(__file__).resolve().parent
INK = (11, 61, 145)
FONT = str(Path.home() / "workspace/fonts/ScheherazadeNew-Medium.ttf")

img = Image.open(ROOT / "app/src/main/assets/postal_cheque.png").convert("RGB")
d = ImageDraw.Draw(img)

def font(size):
    return ImageFont.truetype(FONT, int(size))

def fit(text, max_w, start):
    size = start
    while size > 16 and d.textlength(text, font=font(size)) > max_w:
        size -= 1
    return size

def text(t, x, y, size, anchor):
    d.text((x, y), t, font=font(size), fill=INK, anchor=anchor)

# amount in figures, centred in the DA box (x1101..1358, y25..84)
text("1 500,50", 1230, 72, fit("1 500,50", 240, 48), "ms")
# amount in words, inside 390..1040, baseline on its line (y153)
words = "ألف وخمسمائة دينار جزائري وخمسون سنتيمًا"
text(words, 1040, 153, fit(words, 650, 44), "rs")
# beneficiary, ends before printed لأمر, baseline on its line (y257)
text("محمد بن أحمد", 1240, 257, fit("محمد بن أحمد", 990, 42), "rs")
# place right segment, date left segment, clear of Le / في, line y302
text("بسكرة", 1227, 302, fit("بسكرة", 170, 40), "ms")
text("31/12/2026", 995, 302, fit("31/12/2026", 180, 36), "ms")
# signature frame, above the white-zone warning (~y492)
x0, y0, x1, y1 = 980, 340, 1345, 478
dash, gap, col = 14, 10, (122, 106, 69)
x = x0
while x < x1:
    d.line([(x, y0), (min(x + dash, x1), y0)], fill=col, width=3)
    d.line([(x, y1), (min(x + dash, x1), y1)], fill=col, width=3)
    x += dash + gap
y = y0
while y < y1:
    d.line([(x0, y), (x0, min(y + dash, y1))], fill=col, width=3)
    d.line([(x1, y), (x1, min(y + dash, y1))], fill=col, width=3)
    y += dash + gap
d.text((1162, 425), "التوقيع بيدك", font=font(38), fill=col, anchor="ms")

out = Path.home() / "workspace/your_files/Cheque-Postal-Preview-88.png"
img.save(out)
print("saved", out, img.size)
