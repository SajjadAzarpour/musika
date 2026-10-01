"""Generate Musika's Android and store icons from the transparent launcher mark."""
from pathlib import Path
from shutil import copyfile

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "brand" / "musika_launcher_mark.png"
NAVY = (8, 17, 31, 255)  # #08111F
RESAMPLING = getattr(Image, "Resampling", Image).LANCZOS


def square_icon(size: int) -> Image.Image:
    mark = Image.open(SOURCE).convert("RGBA").resize((size, size), RESAMPLING)
    icon = Image.new("RGBA", (size, size), NAVY)
    icon.alpha_composite(mark)
    return icon


if not SOURCE.is_file():
    raise SystemExit(f"Launcher mark is missing: {SOURCE}")

# Android adaptive foreground stays transparent and is safely centered in its viewport.
foreground = ROOT / "android" / "app" / "src" / "main" / "res" / "drawable-nodpi" / "musika_launcher_foreground.png"
foreground.parent.mkdir(parents=True, exist_ok=True)
copyfile(SOURCE, foreground)
print("wrote", foreground)

# Legacy launcher densities (adaptive icon XML is used on API 26+).
for density, pixels in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    output = ROOT / "android" / "app" / "src" / "main" / "res" / f"mipmap-{density}" / "ic_launcher.png"
    output.parent.mkdir(parents=True, exist_ok=True)
    square_icon(pixels).save(output)
    print("wrote", output)

# Brand/store exports at standard square sizes.
for pixels in (48, 72, 96, 144, 192, 512, 1024):
    output = ROOT / "brand" / f"musika_icon_{pixels}.png"
    square_icon(pixels).save(output)
    print("wrote", output)
