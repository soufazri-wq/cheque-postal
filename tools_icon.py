#!/usr/bin/env python3
"""أيقونة «تعبئة الصك البريدي»: صورة الصك نفسها (assets/postal_cheque.png)
على خلفية خضراء غامقة من ثيم البرنامج. تولّد أيقونات mipmap بكل الكثافات
ومقدمة الأيقونة التكيفية (adaptive foreground) وصورة عرض 512."""
from PIL import Image, ImageDraw, ImageFilter
import os

ROOT = os.path.dirname(os.path.abspath(__file__))
CHEQUE = Image.open(os.path.join(ROOT, "app/src/main/assets/postal_cheque.png")).convert("RGBA")
GREEN_TOP = (16, 102, 86, 255)     # أخضر الثيم
GREEN_BOTTOM = (10, 74, 63, 255)
BG_HEX = "#0E5A4D"


def cheque_layer(canvas_w, width_frac):
    """الصك بعرض نسبي من اللوحة، بحواف مستديرة خفيفة وظل وحدّ رفيع."""
    w = int(canvas_w * width_frac)
    h = int(w * CHEQUE.height / CHEQUE.width)
    ch = CHEQUE.resize((w, h), Image.LANCZOS)
    # حواف مستديرة
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], radius=max(4, w // 40), fill=255)
    ch.putalpha(mask)
    # حدّ رفيع حول الصك حتى يبرز على الخلفية
    d = ImageDraw.Draw(ch)
    d.rounded_rectangle([1, 1, w - 2, h - 2], radius=max(4, w // 40),
                        outline=(120, 95, 30, 160), width=max(2, w // 180))
    return ch


def compose(size, width_frac, background=True):
    if background:
        img = Image.new("RGBA", (size, size), GREEN_TOP)
        px = img.load()
        for y in range(size):
            t = y / max(1, size - 1)
            c = tuple(int(GREEN_TOP[i] + (GREEN_BOTTOM[i] - GREEN_TOP[i]) * t) for i in range(3)) + (255,)
            for x in range(size):
                px[x, y] = c
    else:
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ch = cheque_layer(size, width_frac)
    x = (size - ch.width) // 2
    y = (size - ch.height) // 2
    if background:  # ظل خفيف تحت الصك
        shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle(
            [x, y + size // 64, x + ch.width, y + ch.height + size // 64],
            radius=max(4, ch.width // 40), fill=(0, 0, 0, 90))
        img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(size / 128)))
    img.alpha_composite(ch, (x, y))
    return img


sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
for name, px in sizes.items():
    d = os.path.join(ROOT, f"app/src/main/res/mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    compose(px, 0.92).save(os.path.join(d, "ic_launcher.png"))
    compose(px, 0.86).save(os.path.join(d, "ic_launcher_round.png"))
    # مقدمة تكيفية 108dp: الصك داخل منطقة الأمان الظاهرة (72/108)
    fg = int(px * 108 / 48)
    compose(fg, 0.72, background=False).save(os.path.join(d, "ic_launcher_foreground.png"))

# أيقونة تكيفية + لون الخلفية
anydpi = os.path.join(ROOT, "app/src/main/res/mipmap-anydpi-v26")
os.makedirs(anydpi, exist_ok=True)
xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
       '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
       '    <background android:drawable="@color/ic_launcher_background" />\n'
       '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
       '</adaptive-icon>\n')
for f in ("ic_launcher.xml", "ic_launcher_round.xml"):
    with open(os.path.join(anydpi, f), "w", encoding="utf-8") as fh:
        fh.write(xml)
with open(os.path.join(ROOT, "app/src/main/res/values/ic_launcher_background.xml"), "w", encoding="utf-8") as fh:
    fh.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
             f'    <color name="ic_launcher_background">{BG_HEX}</color>\n</resources>\n')

compose(512, 0.92).save(os.path.expanduser("~/workspace/your_files/Cheque-Postal-Icon-88.png"))
print("icons done: cheque image on green, legacy + adaptive")
