#!/usr/bin/env python3
"""
Render the TypeShift app icon (macOS AppIcon set) from code so it stays reproducible.

Design: macOS-grid squircle (824/1024 body), deep indigo→violet field, a glass "lens" plate
with top-leading rim light and specular sheen, and the white "T›" mark.

    pip install pillow && python3 scripts/gen_icon.py
"""
from __future__ import annotations

import json
import math
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "macos" / "TypeShift" / "Resources" / "Assets.xcassets"
FONT_CANDIDATES = [
    "/usr/share/fonts/opentype/inter/InterDisplay-SemiBold.otf",
    "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]
S = 1024  # master canvas


def squircle_mask(size: int, body: int) -> Image.Image:
    """macOS icon grid body: 824/1024 rounded rect with ~22.5% continuous-looking corners."""
    scale = 4
    big = size * scale
    m = Image.new("L", (big, big), 0)
    off = (size - body) / 2 * scale
    ImageDraw.Draw(m).rounded_rectangle([off, off, big - off, big - off], radius=body * 0.225 * scale, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def gradient(size, c0, c1, angle_deg=135):
    g = Image.new("RGBA", (size, size))
    px = g.load()
    a = math.radians(angle_deg)
    dx, dy = math.cos(a), math.sin(a)
    for y in range(size):
        for x in range(size):
            t = ((x / size - 0.5) * dx + (y / size - 0.5) * dy) + 0.5
            px[x, y] = lerp(c0, c1, max(0.0, min(1.0, t)))
    return g


def radial(size, center, radius, color, alpha):
    layer = Image.new("RGBA", (size, size), color + (0,))
    m = Image.new("L", (size, size), 0)
    ImageDraw.Draw(m).ellipse([center[0] - radius, center[1] - radius, center[0] + radius, center[1] + radius], fill=alpha)
    m = m.filter(ImageFilter.GaussianBlur(radius * 0.55))
    layer.putalpha(m)
    return layer


def render_master() -> Image.Image:
    body = 824
    field = gradient(S, (52, 38, 190, 255), (122, 92, 255, 255), 125)
    # atmosphere inside the field
    field.alpha_composite(radial(S, (300, 260), 360, (160, 200, 255), 120))
    field.alpha_composite(radial(S, (780, 820), 380, (255, 140, 200), 70))

    # glass lens plate
    plate = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    pm = Image.new("L", (S, S), 0)
    inset = 236
    ImageDraw.Draw(pm).rounded_rectangle([inset, inset, S - inset, S - inset], radius=150, fill=255)
    # lens: the field behind, blurred, slightly magnified and brightened (refraction stand-in)
    blurred = field.filter(ImageFilter.GaussianBlur(26))
    mag = blurred.resize((int(S * 1.12), int(S * 1.12)), Image.LANCZOS).crop((int(S * 0.06), int(S * 0.06), int(S * 0.06) + S, int(S * 0.06) + S))
    lens = ImageEnhance.Brightness(ImageEnhance.Color(mag).enhance(1.25)).enhance(1.18)
    plate.paste(lens, (0, 0), pm)
    tint = Image.new("RGBA", (S, S), (255, 255, 255, 34))
    plate.alpha_composite(Image.composite(tint, Image.new("RGBA", (S, S)), pm))
    # rim light (top-leading bright → bottom-trailing faint)
    rim = Image.new("L", (S, S), 0)
    ImageDraw.Draw(rim).rounded_rectangle([inset, inset, S - inset, S - inset], radius=150, outline=255, width=6)
    rim_grad = gradient(S, (255, 255, 255, 230), (255, 255, 255, 40), 45)
    plate.alpha_composite(Image.composite(rim_grad, Image.new("RGBA", (S, S)), rim))
    # specular sheen
    sheen = Image.new("L", (S, S), 0)
    ImageDraw.Draw(sheen).ellipse([inset + 40, inset - 140, S - inset - 40, inset + 170], fill=70)
    sheen = ImageChops.multiply(sheen.filter(ImageFilter.GaussianBlur(40)), pm)
    plate.alpha_composite(Image.composite(Image.new("RGBA", (S, S), (255, 255, 255, 255)), Image.new("RGBA", (S, S)), sheen))

    # soft shadow under the plate
    shadow = Image.new("RGBA", (S, S), (20, 10, 70, 0))
    sm = pm.filter(ImageFilter.GaussianBlur(30))
    shadow.putalpha(sm.point(lambda v: int(v * 0.45)))
    field.alpha_composite(shadow, (0, 22))
    field.alpha_composite(plate)

    # mark
    font_path = next((p for p in FONT_CANDIDATES if Path(p).exists()), None)
    font = ImageFont.truetype(font_path, 330) if font_path else ImageFont.load_default()
    mark = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    md = ImageDraw.Draw(mark)
    text = "T›"
    bbox = md.textbbox((0, 0), text, font=font)
    w, h = bbox[2] - bbox[0], bbox[3] - bbox[1]
    pos = ((S - w) / 2 - bbox[0], (S - h) / 2 - bbox[1] - 6)
    shadow_mark = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(shadow_mark).text((pos[0], pos[1] + 10), text, font=font, fill=(25, 12, 90, 120))
    field.alpha_composite(shadow_mark.filter(ImageFilter.GaussianBlur(12)))
    md.text(pos, text, font=font, fill=(255, 255, 255, 255))
    field.alpha_composite(mark)

    # clip to squircle, place on transparent canvas with the macOS grid margin
    out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    out.paste(field, (0, 0), squircle_mask(S, body))
    # icon drop shadow (part of macOS icon grid)
    final = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sh = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sh.putalpha(squircle_mask(S, body).filter(ImageFilter.GaussianBlur(18)).point(lambda v: int(v * 0.30)))
    final.alpha_composite(sh, (0, 12))
    final.alpha_composite(out)
    return final


def main() -> None:
    master = render_master()
    iconset = OUT / "AppIcon.appiconset"
    iconset.mkdir(parents=True, exist_ok=True)
    images = []
    for pt in (16, 32, 128, 256, 512):
        for scale in (1, 2):
            px = pt * scale
            name = f"icon_{pt}x{pt}{'@2x' if scale == 2 else ''}.png"
            master.resize((px, px), Image.LANCZOS).save(iconset / name)
            images.append({"idiom": "mac", "size": f"{pt}x{pt}", "scale": f"{scale}x", "filename": name})
    (iconset / "Contents.json").write_text(json.dumps({"images": images, "info": {"version": 1, "author": "gen_icon.py"}}, indent=2))
    (OUT / "Contents.json").write_text(json.dumps({"info": {"version": 1, "author": "gen_icon.py"}}, indent=2))
    master.save(ROOT / "docs" / "icon-preview.png")
    print("wrote", iconset)


if __name__ == "__main__":
    main()
