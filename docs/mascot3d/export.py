"""Turns the rendered 3D pictures into the files the app and website use.

    node docs/mascot3d/render.mjs build/zuno3d 320 500
    node docs/mascot3d/render.mjs build/zuno3d-big 720 500 mark,happy_3,excited_2,wave
    node docs/mascot3d/render.mjs build/zuno3d-web 640 320 happy_*,blink_*,spin_*,sleepy_0,excited_2
    python docs/mascot3d/export.py build/zuno3d build/zuno3d-big build/zuno3d-web
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
ASSETS = ROOT / "docs/assets"
STORE_ICON = ROOT / "fastlane/metadata/android/en-US/images/icon.png"
frames, big, web = map(Path, sys.argv[1:4])


def load(path, size):
    return Image.open(path).convert("RGBA").resize((size, size), Image.LANCZOS)


def webp(im, path, quality=72):
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, quality=quality, method=6, alpha_quality=85)


def tile(size, rounded=True):
    """The logo on its dark tile with the violet and pink glow, like the launcher icon."""
    n = size * 2
    im = Image.new("RGBA", (n, n), (14, 14, 22, 255))
    for (cx, cy, r, colour, peak) in ((.37, .35, .6, (124, 92, 255), 95), (.75, .78, .46, (255, 77, 141), 62)):
        mask = Image.radial_gradient("L").resize((int(2 * r * n),) * 2).point(lambda v: max(0, int(peak * (1 - v / 181))))
        glow = Image.new("RGBA", mask.size, colour + (255,))
        glow.putalpha(mask)
        layer = Image.new("RGBA", (n, n))
        layer.paste(glow, (int((cx - r) * n), int((cy - r) * n)))
        im = Image.alpha_composite(im, layer)
    m = load(big / "mark.png", int(n * .8))
    layer = Image.new("RGBA", (n, n))
    layer.paste(m, (int(n * .1), int(n * .1)))
    im = Image.alpha_composite(im, layer)
    if rounded:
        mask = Image.new("L", (n, n))
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, n - 1, n - 1), n * .28, fill=255)
        im.putalpha(mask)
    return im.resize((size, size), Image.LANCZOS)


# App: one small picture per pose. drawable-nodpi keeps Android from rescaling them.
for f in sorted(frames.glob("*.png")):
    if f.stem != "mark":
        webp(load(f, 288), RES / f"drawable-nodpi/zuno_{f.stem}.webp")
webp(load(big / "mark.png", 288), RES / "drawable-nodpi/zuno_mark.webp", 82)

# Launcher icon: 108dp canvas, with the logo inside the 66dp circle no mask ever cuts.
icon = Image.new("RGBA", (432, 432))
icon.paste(load(big / "mark.png", 244), (94, 94))
webp(icon, RES / "drawable-xxxhdpi/ic_launcher_foreground.webp", 90)

def strip(names, path, size=600):
    """Pictures side by side in one file, for the website's Zuno."""
    im = Image.new("RGBA", (size * len(names), size))
    for i, n in enumerate(names):
        im.paste(load(web / f"{n}.png", size), (i * size, 0))
    webp(im, path, 80)


# Website
strip([f"happy_{i}" for i in range(7)] + [f"blink_{i}" for i in range(7)], ASSETS / "zuno-turn.webp")
strip([f"spin_{i:02}" for i in range(12)], ASSETS / "zuno-spin.webp", 480)
webp(load(web / "happy_3.png", 480), ASSETS / "mascot-hero.webp", 80)
webp(load(web / "sleepy_0.png", 480), ASSETS / "mascot-sleepy.webp", 82)
webp(load(big / "happy_3.png", 336), ASSETS / "mascot.webp", 82)
webp(load(web / "excited_2.png", 640), ASSETS / "mascot-excited.webp", 82)
webp(load(big / "wave.png", 640), ASSETS / "mascot-wave.webp", 82)
webp(tile(256), ASSETS / "logo.webp", 85)
tile(192).save(ASSETS / "favicon.png", optimize=True)
tile(512).save(STORE_ICON, optimize=True)
