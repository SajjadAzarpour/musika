"""Generate Musika launcher icons: adaptive vector + legacy PNGs + brand set."""
from PIL import Image, ImageDraw
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
NAVY = (9, 18, 33, 255)        # #091221
TEAL = (67, 230, 197, 255)     # #43E6C5
S = 1024 / 108                  # vector-space -> 1024 canvas


def draw_note(draw: ImageDraw.ImageDraw):
    # Beam (slanted double-note crossbar)
    draw.polygon([(36*S, 36*S), (72*S, 29*S), (72*S, 38*S), (36*S, 45*S)], fill=TEAL)
    # Stems
    draw.rectangle([38*S, 41*S, 43.5*S, 70*S], fill=TEAL)
    draw.rectangle([66.5*S, 34*S, 72*S, 63*S], fill=TEAL)
    # Note heads (ellipses)
    draw.ellipse([33*S, 67*S, 48*S, 78*S], fill=TEAL)     # left head
    draw.ellipse([61.5*S, 60*S, 76.5*S, 71*S], fill=TEAL) # right head


def rounded(size: int, radius_ratio: float = 0.2) -> Image.Image:
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    r = int(size * radius_ratio)
    d.rounded_rectangle([0, 0, size - 1, size - 1], radius=r, fill=NAVY)
    scale = size / 1024
    return img, d, scale


# Legacy launcher PNGs (adaptive XML covers API 26+; these keep other launchers happy)
for dpi, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    img, d, scale = rounded(px)
    draw_note(d)
    out = ROOT / "android/app/src/main/res" / f"mipmap-{dpi}" / "ic_launcher.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)
    print("wrote", out)

# Brand set
for px in [48, 72, 96, 144, 192, 512, 1024]:
    img, d, _ = rounded(px)
    draw_note(d)
    out = ROOT / "brand" / f"musika_icon_{px}.png"
    img.save(out)
    print("wrote", out)
