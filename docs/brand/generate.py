"""
Draws the README banner, the picture shown when the website is shared, and the platform badges.

    python docs/brand/generate.py

Writes into docs/assets/ (needs Pillow, and Edge or Chrome). Zuno and the logo come from docs/mascot3d.
Platform icons are read from the app's own drawables (Simple Icons, CC0).
"""
import base64
import functools
import re
import subprocess
import tempfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "assets"
DRAWABLE = ROOT / "app" / "src" / "main" / "res" / "drawable"
SVG = ROOT / "build" / "art"
SVG.mkdir(parents=True, exist_ok=True)

BG, SURFACE, HIGH, OUTLINE = "#0A0A0F", "#13131B", "#1B1B26", "#262633"
TEXT, DIM, FAINT = "#F4F4F8", "#9A9AAE", "#5E5E72"
VIOLET, PINK, AMBER, MINT = "#7C5CFF", "#FF4D8D", "#FFB547", "#3DDC97"
FONT = "Inter, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif"
BROWSER = next(p for p in ["C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe", "C:/Program Files/Google/Chrome/Application/chrome.exe",
                            "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome"] if Path(p).exists())
LILAC, INK, SOFT = "#DDD3FF", "#1B1036", "#5A4E7C"  # the website's colours, from docs/assets/site.css


def icon_paths(name):
    xml = (DRAWABLE / f"ic_brand_{name}.xml").read_text(encoding="utf-8")
    out = []
    for m in re.finditer(r'<path ([^>]*)/>', xml):
        attrs = m.group(1)
        d = re.search(r'android:pathData="([^"]+)"', attrs).group(1)
        rule = "evenodd" if 'fillType="evenOdd"' in attrs else "nonzero"
        out.append((d, rule))
    return out


ICONS = {n: icon_paths(n) for n in ["instagram", "tiktok", "x", "whatsapp", "whatsapp_business", "youtube", "pinterest", "bluesky", "reddit", "facebook", "snapchat"]}


def defs():
    return f"""
  <defs>
    <linearGradient id="brand" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="{VIOLET}"/><stop offset="0.55" stop-color="{PINK}"/><stop offset="1" stop-color="{AMBER}"/>
    </linearGradient>
    <linearGradient id="brandH" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="{VIOLET}"/><stop offset="0.55" stop-color="{PINK}"/><stop offset="1" stop-color="{AMBER}"/>
    </linearGradient>
    <linearGradient id="zgrad" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#8B6BFF"/><stop offset="0.55" stop-color="{PINK}"/><stop offset="1" stop-color="{AMBER}"/>
    </linearGradient>
    <linearGradient id="ig" x1="0" y1="1" x2="1" y2="0">
      <stop offset="0" stop-color="#FEDA75"/><stop offset="0.3" stop-color="#FA7E1E"/><stop offset="0.55" stop-color="#D62976"/>
      <stop offset="0.8" stop-color="#962FBF"/><stop offset="1" stop-color="#4F5BD5"/>
    </linearGradient>
    <radialGradient id="glowV" cx="0.1" cy="0.02" r="0.95"><stop offset="0" stop-color="{VIOLET}" stop-opacity="0.22"/><stop offset="1" stop-color="{VIOLET}" stop-opacity="0"/></radialGradient>
    <radialGradient id="glowP" cx="1" cy="0.12" r="0.75"><stop offset="0" stop-color="{PINK}" stop-opacity="0.12"/><stop offset="1" stop-color="{PINK}" stop-opacity="0"/></radialGradient>
    <radialGradient id="markGlow" cx="0.37" cy="0.35" r="0.6"><stop offset="0" stop-color="{VIOLET}" stop-opacity="0.45"/><stop offset="1" stop-color="{VIOLET}" stop-opacity="0"/></radialGradient>
    <linearGradient id="fade" x1="0" y1="0" x2="0" y2="1"><stop offset="0.55" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity="0.65"/></linearGradient>
    <filter id="shadow" x="-20%" y="-20%" width="140%" height="160%"><feDropShadow dx="0" dy="8" stdDeviation="12" flood-color="{VIOLET}" flood-opacity="0.35"/></filter>
  </defs>"""


def text(x, y, s, size=14, color=TEXT, weight=400, anchor="start", extra=""):
    s = s.replace("&", "&amp;").replace("<", "&lt;")
    return f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{color}" text-anchor="{anchor}" {extra}>{s}</text>'


def card(x, y, w, h, r=22, fill=SURFACE, stroke=OUTLINE):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}" stroke="{stroke}"/>'


def star(cx, cy, r, color=AMBER):
    return (f'<path d="M{cx},{cy-r} Q{cx},{cy} {cx+r},{cy} Q{cx},{cy} {cx},{cy+r} Q{cx},{cy} {cx-r},{cy} '
            f'Q{cx},{cy} {cx},{cy-r} Z" fill="{color}"/>')


def glyph(name, cx, cy, size, color="#fff"):
    s = size / 24
    paths = "".join(f'<path d="{d}" fill="{color}" fill-rule="{rule}"/>' for d, rule in ICONS[name])
    return f'<g transform="translate({cx - size/2},{cy - size/2}) scale({s})">{paths}</g>'


def badge(platform, cx, cy, d=36):
    r = d / 2
    g = d * 0.56
    if platform == "instagram":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="url(#ig)"/>' + glyph("instagram", cx, cy, g)
    if platform == "whatsapp":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#25D366"/>' + glyph("whatsapp", cx, cy, g)
    if platform == "business":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#128C7E"/>' + glyph("whatsapp_business", cx, cy, d * 0.6)
    if platform == "x":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#000" stroke="{OUTLINE}"/>' + glyph("x", cx, cy, g * 0.9)
    if platform == "tiktok":
        o = max(0.6, d * 0.035)
        return (f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#000" stroke="{OUTLINE}"/>'
                + glyph("tiktok", cx - o, cy - o, g, "#25F4EE") + glyph("tiktok", cx + o, cy + o, g, "#FE2C55") + glyph("tiktok", cx, cy, g))
    solid = {"youtube": "#FF0033", "pinterest": "#E60023", "bluesky": "#1185FE", "reddit": "#FF4500"}
    if platform == "facebook":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#0866FF"/>' + glyph("facebook", cx, cy, d * 0.72)
    if platform == "snapchat":
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="#FFFC00"/>' + glyph("snapchat", cx, cy, g, "#000")
    if platform in solid:
        return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="{solid[platform]}"/>' + glyph(platform, cx, cy, g)
    raise ValueError(platform)


@functools.lru_cache
def embed(name):
    """A 3D picture from docs/assets (made by docs/mascot3d) as a data URI, so each SVG stands alone."""
    return "data:image/webp;base64," + base64.b64encode((OUT / f"{name}.webp").read_bytes()).decode()


def mark(x, y, size):
    """The 3D ZUNO logo tile."""
    return f'<image href="{embed("logo")}" x="{x}" y="{y}" width="{size}" height="{size}"/>'


def mascot(x, y, s, mood="happy"):
    """Zuno in 3D, standing on a soft shadow."""
    name = {"happy": "mascot", "excited": "mascot-excited", "wave": "mascot-wave"}[mood]
    return (f'<ellipse cx="{x+0.5*s}" cy="{y+0.955*s}" rx="{0.3*s}" ry="{0.035*s}" fill="#000" fill-opacity="0.45"/>'
            f'<image href="{embed(name)}" x="{x}" y="{y}" width="{s}" height="{s}"/>')


PALETTES = [("#3A1C71", "#D76D77", "#FFAF7B"), ("#0F2027", "#2C5364", "#5DE0E6"), ("#1D2671", "#C33764", "#F7B267"),
            ("#134E5E", "#71B280", "#E8F5C8"), ("#41295A", "#2F0743", "#FF6FD8"), ("#0B486B", "#F56217", "#FFD194"),
            ("#232526", "#414345", "#9D9D9D"), ("#373B44", "#4286F4", "#A8E0FF"), ("#5A3F37", "#2C7744", "#C6EA8D")]
def words(x, y, s, size):
    return f'<text x="{x}" y="{y}" font-family="Unbounded" font-weight="900" font-size="{size}" letter-spacing="{-size * .05}" fill="{INK}">{s}</text>'


def small(x, y, s, size):
    return f'<text x="{x}" y="{y}" font-family="Onest" font-weight="500" font-size="{size}" fill="{INK}">{s}</text>'


def fonts():
    face = lambda n, w: (f"@font-face{{font-family:{n};font-weight:{w};src:url(data:font/woff2;base64,"
                         f"{base64.b64encode((OUT / 'fonts' / f'{n.lower()}.woff2').read_bytes()).decode()})}}")
    return f'<style>{face("Unbounded", "500 900")}{face("Onest", "400 700")}</style>'


def brand():
    """The wide banner for the top of the README, and the picture shown when the website is shared."""
    apps = ["instagram", "tiktok", "x", "facebook", "pinterest", "bluesky", "whatsapp"]
    bw, bh = 1280, 400
    body = [fonts(), f'<rect width="{bw}" height="{bh}" rx="36" fill="{LILAC}"/>',
            words(60, 176, "ZUNO", 136),
            small(66, 240, "See it. Save it. Free for Android.", 34),
            mascot(850, 14, 372, "wave")]
    body += [badge(p, 90 + i * 60, 314, 46) for i, p in enumerate(apps)]
    picture_of(body, "banner.webp", bw, bh, 1.5)

    bw, bh = 1200, 630
    body = [fonts(), f'<rect width="{bw}" height="{bh}" fill="{LILAC}"/>',
            mark(64, 54, 60), words(140, 98, "ZUNO", 34),
            words(58, 266, "See it.", 116), words(58, 384, "Save it.", 116),
            small(64, 452, "Videos and photos, straight to your gallery.", 27),
            mascot(676, 76, 520, "wave")]
    body += [badge(p, 90 + i * 60, 534, 46) for i, p in enumerate(apps)]
    picture_of(body, "og.png", bw, bh, 1)


def picture_of(body, name, w, h, scale):
    svg = SVG / (name.rsplit(".", 1)[0] + ".svg")
    svg.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">{defs()}{"".join(body)}</svg>', encoding="utf-8")
    shoot(svg, OUT / name, w, h, scale)


def shoot(svg, out, w, h, scale=2):
    """Draws an SVG with Edge or Chrome and saves it as a picture. GitHub blocks pictures inside SVGs."""
    png = SVG / f"{out.stem}.png"
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as profile:
        subprocess.run([BROWSER, "--headless=new", f"--user-data-dir={profile}", "--no-first-run", "--hide-scrollbars",
                        "--default-background-color=00000000", f"--force-device-scale-factor={scale}",
                        f"--window-size={w},{h}", f"--screenshot={png}", svg.as_uri()], check=True, capture_output=True, timeout=60)
    im = Image.open(png)
    if out.suffix == ".png":
        im.convert("RGB").save(out, optimize=True)
    else:
        im.save(out, quality=86, method=6)


def platform_icons():
    """One round badge per platform, for the website."""
    (OUT / "icons").mkdir(exist_ok=True)
    for p in ["instagram", "tiktok", "x", "facebook", "youtube", "pinterest", "bluesky", "reddit", "snapchat", "whatsapp"]:
        (OUT / "icons" / f"{p}.svg").write_text(
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48" width="48" height="48">{defs()}{badge(p, 24, 24, 46)}</svg>',
            encoding="utf-8")


if __name__ == "__main__":
    platform_icons()
    brand()
    print("Wrote", ", ".join(sorted(p.name for p in OUT.glob("*.*"))))
