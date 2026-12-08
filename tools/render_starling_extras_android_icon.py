from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "packaging/android/icon-source.jpg"
RES = ROOT / "packaging/android/res"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
LEGACY = {"mdpi": 48, "xxhdpi": 128, "xxxhdpi": 256}
SAFE_DP = 66
LAYER_DP = 108

with Image.open(SOURCE) as opened:
    artwork = opened.convert("RGB")

background = artwork.getpixel((0, 0))
background_hex = "#" + "".join(f"{channel:02X}" for channel in background)

for density, scale in DENSITIES.items():
    layer_size = round(LAYER_DP * scale)
    artwork_size = round(SAFE_DP * scale)
    foreground = Image.new("RGBA", (layer_size, layer_size), (0, 0, 0, 0))
    resized = artwork.resize((artwork_size, artwork_size), Image.Resampling.LANCZOS).convert("RGBA")
    offset = ((layer_size - artwork_size) // 2, (layer_size - artwork_size) // 2)
    foreground.alpha_composite(resized, offset)
    output = RES / f"mipmap-{density}" / "ic_launcher_foreground.png"
    output.parent.mkdir(parents=True, exist_ok=True)
    foreground.save(output, optimize=True)

for density, size in LEGACY.items():
    folder = RES / f"mipmap-{density}"
    folder.mkdir(parents=True, exist_ok=True)
    artwork.resize((size, size), Image.Resampling.LANCZOS).save(
        folder / "ic_launcher.png", optimize=True
    )

(RES / "values" / "ic_launcher_background.xml").write_text(
    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
    "<resources>\n"
    f"    <color name=\"ic_launcher_background\">{background_hex}</color>\n"
    "</resources>\n",
    encoding="utf-8",
)
