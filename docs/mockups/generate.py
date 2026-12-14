"""
Draws the ZUNO phone mockups and brand art used by the README and the website.

    python docs/mockups/generate.py

Writes SVG files into docs/assets/. The mockups follow the app's real layout and colours but use
placeholder pictures, so they contain no real people or posts. Platform icons are read from the
app's own drawables (Simple Icons, CC0).
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "assets"
DRAWABLE = ROOT / "app" / "src" / "main" / "res" / "drawable"
OUT.mkdir(parents=True, exist_ok=True)

BG, SURFACE, HIGH, OUTLINE = "#0A0A0F", "#13131B", "#1B1B26", "#262633"
TEXT, DIM, FAINT = "#F4F4F8", "#9A9AAE", "#5E5E72"
VIOLET, PINK, AMBER, MINT = "#7C5CFF", "#FF4D8D", "#FFB547", "#3DDC97"
FONT = "Inter, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif"
W, H = 390, 844  # screen size in the mockup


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
    <clipPath id="screen"><rect width="{W}" height="{H}" rx="44"/></clipPath>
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


def mark(x, y, size, frame=True):
    """The ZUNO logo tile (same geometry as the launcher icon, zoomed like the in-app mark)."""
    u = size / 108
    k = 1.35
    def p(v):  # zoom around the centre
        return 54 + (v - 54) * k
    z = f"M{p(39)*u},{p(40)*u} L{p(69)*u},{p(40)*u} L{p(39)*u},{p(68)*u} L{p(69)*u},{p(68)*u}"
    e = f"M{p(35.5)*u},{p(43.5)*u} L{p(65.5)*u},{p(43.5)*u} L{p(35.5)*u},{p(71.5)*u} L{p(65.5)*u},{p(71.5)*u}"
    sw = 9 * u * k
    tile = (f'<rect width="{size}" height="{size}" rx="{size*0.3}" fill="#0E0E16" stroke="{OUTLINE}"/>'
            f'<rect width="{size}" height="{size}" rx="{size*0.3}" fill="url(#markGlow)"/>') if frame else ""
    return (f'<g transform="translate({x},{y})">{tile}'
            f'<path d="{e}" stroke="{VIOLET}" stroke-opacity="0.35" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round" fill="none"/>'
            f'<path d="{z}" stroke="url(#zgrad)" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round" fill="none"/>'
            + star(p(74) * u, p(31) * u, 6 * u * k, "#FFC56B") + star(p(80.5) * u, p(40.5) * u, 2.6 * u * k, "#FFC56BCC") + "</g>")


def mascot(x, y, s, mood="happy"):
    """Zuno the mascot, drawn like the app's Canvas version."""
    bl, bt, bw, bh = x + 0.11 * s, y + 0.24 * s, 0.78 * s, 0.7 * s
    out = [f'<ellipse cx="{x+0.5*s}" cy="{y+0.965*s}" rx="{0.26*s}" ry="{0.025*s}" fill="#000" fill-opacity="0.35"/>',
           f'<line x1="{x+0.56*s}" y1="{bt+0.01*s}" x2="{x+0.62*s}" y2="{y+0.1*s}" stroke="{DIM}" stroke-opacity="0.7" stroke-width="{0.025*s}" stroke-linecap="round"/>',
           star(x + 0.62 * s, y + 0.1 * s, 0.075 * s, "#FFC56B"),
           f'<rect x="{bl}" y="{bt}" width="{bw}" height="{bh}" rx="{0.3*s}" fill="url(#zgrad)"/>',
           f'<rect x="{bl+0.07*s}" y="{bt+0.05*s}" width="{bw*0.5}" height="{0.1*s}" rx="{0.05*s}" fill="#fff" fill-opacity="0.14"/>']
    ey, er = bt + 0.28 * s, 0.1 * s
    for ex in (0.37, 0.63):
        cx = x + ex * s
        if mood == "excited":
            out.append(f'<path d="M{cx-0.8*er},{ey+0.2*er} Q{cx},{ey-0.9*er} {cx+0.8*er},{ey+0.2*er}" stroke="#fff" stroke-width="{0.035*s}" fill="none" stroke-linecap="round"/>')
        else:
            out.append(f'<ellipse cx="{cx}" cy="{ey}" rx="{er}" ry="{er}" fill="#fff"/>')
            out.append(f'<circle cx="{cx+0.15*er}" cy="{ey}" r="{er*0.5}" fill="#1A1030"/>')
            out.append(f'<circle cx="{cx+0.33*er}" cy="{ey-0.2*er}" r="{er*0.16}" fill="#fff"/>')
    for cxr in (0.27, 0.73):
        out.append(f'<ellipse cx="{x+cxr*s}" cy="{ey+0.125*s}" rx="{0.05*s}" ry="{0.025*s}" fill="#FF8FB8" fill-opacity="0.6"/>')
    my = ey + 0.16 * s
    if mood == "excited":
        out.append(f'<path d="M{x+0.41*s},{my} A{0.09*s},{0.07*s} 0 0 0 {x+0.59*s},{my} Z" fill="#1A1030"/>')
    else:
        out.append(f'<path d="M{x+0.43*s},{my-0.02*s} Q{x+0.5*s},{my+0.05*s} {x+0.57*s},{my-0.02*s}" stroke="#1A1030" stroke-width="{0.03*s}" fill="none" stroke-linecap="round"/>')
    return "".join(out)


PALETTES = [("#3A1C71", "#D76D77", "#FFAF7B"), ("#0F2027", "#2C5364", "#5DE0E6"), ("#1D2671", "#C33764", "#F7B267"),
            ("#134E5E", "#71B280", "#E8F5C8"), ("#41295A", "#2F0743", "#FF6FD8"), ("#0B486B", "#F56217", "#FFD194"),
            ("#232526", "#414345", "#9D9D9D"), ("#373B44", "#4286F4", "#A8E0FF"), ("#5A3F37", "#2C7744", "#C6EA8D")]
_pic = [0]


def picture(x, y, w, h, r=16, i=None):
    """A placeholder photo: a gradient sky, a sun and two hills, clipped to a rounded box."""
    i = _pic[0] if i is None else i
    _pic[0] += 1
    a, b, c = PALETTES[i % len(PALETTES)]
    gid, cid = f"pg{i}_{x}_{y}", f"pc{i}_{x}_{y}"
    return (f'<defs><linearGradient id="{gid}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{a}"/>'
            f'<stop offset="0.65" stop-color="{b}"/><stop offset="1" stop-color="{c}"/></linearGradient>'
            f'<clipPath id="{cid}"><rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}"/></clipPath></defs>'
            f'<g clip-path="url(#{cid})"><rect x="{x}" y="{y}" width="{w}" height="{h}" fill="url(#{gid})"/>'
            f'<circle cx="{x+w*0.7}" cy="{y+h*0.38}" r="{min(w,h)*0.13}" fill="{c}" fill-opacity="0.85"/>'
            f'<path d="M{x},{y+h*0.78} Q{x+w*0.28},{y+h*0.5} {x+w*0.55},{y+h*0.74} T{x+w},{y+h*0.66} V{y+h} H{x} Z" fill="#000" fill-opacity="0.28"/>'
            f'<path d="M{x},{y+h*0.9} Q{x+w*0.4},{y+h*0.7} {x+w},{y+h*0.86} V{y+h} H{x} Z" fill="#000" fill-opacity="0.35"/></g>')


def status_bar():
    return (text(28, 34, "9:41", 15, TEXT, 600)
            + f'<rect x="{W-74}" y="24" width="22" height="11" rx="3" fill="none" stroke="{TEXT}" stroke-opacity="0.8"/>'
            + f'<rect x="{W-72}" y="26" width="15" height="7" rx="1.5" fill="{TEXT}"/>'
            + "".join(f'<rect x="{W-106+i*5}" y="{33-i*3}" width="3" height="{3+i*3}" rx="1" fill="{TEXT}"/>' for i in range(4)))


ICON_PATHS = {  # tiny outline icons for the nav bar (Material-like, 24 grid)
    "home": "M4 11 L12 4 L20 11 V20 H14 V14 H10 V20 H4 Z",
    "status": "M12 3 A9 9 0 1 1 3 12",
    "library": "M4 6 H16 V18 H4 Z M8 3 H20 V15",
    "settings": "M4 7 H20 M4 12 H20 M4 17 H20 M9 5 V9 M15 10 V14 M7 15 V19",
}


def nav(active):
    tabs = [("home", "Home"), ("status", "Status"), ("library", "Library"), ("settings", "Settings")]
    y, h = H - 92, 60
    out = [f'<rect x="30" y="{y}" width="{W-60}" height="{h}" rx="30" fill="{HIGH}" stroke="{OUTLINE}" filter="url(#shadow)"/>']
    x = 38
    for key, label in tabs:
        if key == active:
            w = 128
            out.append(f'<rect x="{x}" y="{y+7}" width="{w}" height="{h-14}" rx="23" fill="url(#brandH)"/>')
            out.append(f'<g transform="translate({x+20},{y+18}) scale(1)"><path d="{ICON_PATHS[key]}" stroke="#fff" stroke-width="2.2" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g>')
            out.append(text(x + 52, y + 35, label, 14, "#fff", 600))
        else:
            w = 58
            out.append(f'<g transform="translate({x+17},{y+18})"><path d="{ICON_PATHS[key]}" stroke="{DIM}" stroke-width="2.2" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g>')
        x += w + 4
    return "".join(out)


def chip(x, y, label, selected=False, w=None, color=VIOLET):
    w = w or (len(label) * 7.6 + 26)
    fill = f'{color}38' if selected else HIGH
    stroke = color if selected else OUTLINE
    return f'<rect x="{x}" y="{y}" width="{w}" height="32" rx="11" fill="{fill}" stroke="{stroke}"/>' + text(x + w / 2, y + 21, label, 13, TEXT if selected else DIM, 500, "middle"), w


def button(x, y, w, label, h=50):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="17" fill="url(#brandH)"/>' + text(x + w / 2, y + h / 2 + 6, label, 16, "#fff", 600, "middle")


def phone(body, name):
    svg = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W+24} {H+24}" width="{W+24}" height="{H+24}">{defs()}
  <rect x="2" y="2" width="{W+20}" height="{H+20}" rx="54" fill="#050507" stroke="#2A2A36" stroke-width="2"/>
  <g transform="translate(12,12)">
    <g clip-path="url(#screen)">
      <rect width="{W}" height="{H}" fill="{BG}"/>
      <rect width="{W}" height="{H}" fill="url(#glowV)"/><rect width="{W}" height="{H}" fill="url(#glowP)"/>
      {status_bar()}
      {body}
    </g>
    <rect x="{W/2-48}" y="10" width="96" height="26" rx="13" fill="#000"/>
  </g>
</svg>"""
    (OUT / f"{name}.svg").write_text(svg, encoding="utf-8")


# ---------------------------------------------------------------------------------------------
# Screens
# ---------------------------------------------------------------------------------------------

def home():
    b = [mark(20, 62, 50),
         text(84, 90, "ZUNO", 27, "url(#brandH)", 900, extra='letter-spacing="3"'),
         text(84, 111, "Your media. Your way.", 14, DIM),
         mascot(W - 86, 52, 66, "excited")]
    # speech bubble
    b.append(f'<path d="M{W-62},131 l9,-10 l9,10 Z" fill="{HIGH}"/>')
    b.append(card(118, 130, W - 138, 40, 16, HIGH))
    b.append(text(132, 155, "Ooh, an Instagram link! Tap Fetch.", 13, TEXT))
    # input card
    y = 186
    b.append(card(20, y, W - 40, 196))
    b.append(text(38, y + 32, "Paste a link", 17, TEXT, 600))
    b.append(f'<rect x="38" y="{y+48}" width="{W-76}" height="50" rx="16" fill="{HIGH}" stroke="#E1306C99" stroke-width="1.5"/>')
    b.append(badge("instagram", 62, y + 73, 28))
    b.append(text(86, y + 78, "instagram.com/reel/C9xYp2Lr…", 14, TEXT))
    b.append(f'<path d="M{W-64},{y+67} l12,12 M{W-52},{y+67} l-12,12" stroke="{DIM}" stroke-width="2" stroke-linecap="round"/>')
    plats = ["instagram", "tiktok", "x", "facebook", "youtube", "pinterest", "bluesky", "reddit", "snapchat", "whatsapp"]
    for i, p in enumerate(plats):
        cx = 38 + i * ((W - 76) / 10) + (W - 76) / 20
        active = p == "instagram"
        b.append(f'<rect x="{cx-15}" y="{y+108}" width="30" height="30" rx="10" fill="{"#E1306C24" if active else HIGH}" stroke="{"#E1306C80" if active else "none"}"/>')
        b.append(f'<g opacity="{1 if active else 0.45}">' + badge(p, cx, y + 123, 20) + '</g>')
    b.append(button(38, y + 146, W - 76, "Fetch media", 40))
    # result card
    y = 396
    b.append(card(20, y, W - 40, 340))
    b.append(picture(21, y + 1, W - 42, 170, 21, 0))
    b.append(f'<circle cx="{W/2}" cy="{y+86}" r="24" fill="#000" fill-opacity="0.45"/><path d="M{W/2-7},{y+74} l18,12 l-18,12 Z" fill="#fff"/>')
    b.append(badge("instagram", 52, y + 198, 30))
    b.append(text(76, y + 194, "Sunset ride along the coast 🌅", 15, TEXT, 600))
    b.append(text(76, y + 212, "Video · via Instagram", 12, DIM))
    b.append(text(38, y + 244, "Save as", 12, DIM, 600))
    c1, w1 = chip(38, y + 252, "🎬 Video", True)
    c2, _ = chip(38 + w1 + 8, y + 252, "♪ Audio only")
    b += [c1, c2]
    b.append(button(38, y + 296, W - 76, "Download", 34))
    b.append(nav("home"))
    phone("".join(b), "mockup-home")


def status():
    b = [text(24, 96, "Status", 30, TEXT, 700), text(24, 120, "Save statuses you've already viewed", 14, DIM),
         f'<circle cx="{W-40}" cy="92" r="14" fill="none" stroke="{DIM}" stroke-width="2"/>']
    cw = (W - 58) / 2
    for i, (key, label, sub, color, sel) in enumerate([("whatsapp", "WhatsApp", "12 statuses", "#25D366", True),
                                                        ("business", "Business", "5 statuses", "#128C7E", False)]):
        x = 24 + i * (cw + 10)
        b.append(f'<rect x="{x}" y="140" width="{cw}" height="62" rx="18" fill="{color + "1F" if sel else SURFACE}" stroke="{color if sel else OUTLINE}" stroke-width="{1.5 if sel else 1}"/>')
        b.append(badge(key, x + 30, 171, 34))
        b.append(text(x + 56, 167, label, 14, TEXT, 600))
        b.append(text(x + 56, 186, sub, 12, color))
    x = 24
    for label, sel in [("All", True), ("Photos", False), ("Videos", False)]:
        c, w = chip(x, 216, label, sel, color="#25D366")
        b.append(c)
        x += w + 8
    tw, th = (W - 48 - 16) / 3, ((W - 48 - 16) / 3) / 0.72
    ages = ["2h", "3h", "3h", "5h", "6h", "8h", "11h", "14h", "20h"]
    for i in range(9):
        r, c = divmod(i, 3)
        tx, ty = 24 + c * (tw + 8), 262 + r * (th + 8)
        b.append(picture(tx, ty, tw, th, 16, i + 3))
        b.append(f'<rect x="{tx}" y="{ty}" width="{tw}" height="{th}" rx="16" fill="url(#fade)"/>')
        b.append(text(tx + 9, ty + th - 12, ages[i], 12, "#fff", 500))
        saved = i == 4
        b.append(f'<circle cx="{tx+tw-20}" cy="{ty+th-20}" r="15" fill="{MINT if saved else "url(#brand)"}"/>')
        if saved:
            b.append(f'<path d="M{tx+tw-27},{ty+th-20} l5,5 l9,-9" stroke="#fff" stroke-width="2.2" fill="none" stroke-linecap="round"/>')
        else:
            b.append(f'<path d="M{tx+tw-20},{ty+th-27} v11 M{tx+tw-25},{ty+th-21} l5,5 l5,-5 M{tx+tw-26},{ty+th-12} h12" stroke="#fff" stroke-width="2" fill="none" stroke-linecap="round"/>')
        if i in (1, 5, 7):
            b.append(f'<circle cx="{tx+16}" cy="{ty+16}" r="10" fill="#000" fill-opacity="0.45"/><path d="M{tx+13},{ty+11} l8,5 l-8,5 Z" fill="#fff"/>')
    b.append(nav("status"))
    phone("".join(b), "mockup-status")


def library():
    b = [text(24, 96, "Library", 30, TEXT, 700), text(24, 120, "24 saved · 186 MB", 14, DIM), mascot(W - 96, 62, 52)]
    b.append(f'<rect x="24" y="140" width="{W-48}" height="42" rx="14" fill="{SURFACE}" stroke="{OUTLINE}"/>')
    b.append(f'<rect x="28" y="144" width="{(W-56)/2}" height="34" rx="11" fill="{HIGH}"/>')
    b.append(text(24 + (W - 48) / 4, 166, "Gallery", 14, TEXT, 600, "middle"))
    b.append(text(24 + 3 * (W - 48) / 4, 166, "History", 14, DIM, 500, "middle"))
    # a download in progress
    b.append(card(20, 196, W - 40, 72, 18))
    b.append(picture(32, 206, 52, 52, 12, 2))
    b.append(badge("tiktok", 104, 218, 18))
    b.append(text(118, 223, "Street dance session", 14, TEXT, 500))
    b.append(text(96, 243, "64% · 5.1 MB of 8.0 MB", 12, DIM))
    b.append(f'<rect x="96" y="252" width="{W-170}" height="5" rx="2.5" fill="{HIGH}"/><rect x="96" y="252" width="{(W-170)*0.64}" height="5" rx="2.5" fill="{VIOLET}"/>')
    b.append(f'<path d="M{W-52},{224} l10,10 M{W-42},{224} l-10,10" stroke="{DIM}" stroke-width="2" stroke-linecap="round"/>')
    size = (W - 40 - 12) / 3
    plats = ["instagram", "x", "tiktok", "whatsapp", "instagram", "business", "x", "instagram", "tiktok"]
    for i in range(9):
        r, c = divmod(i, 3)
        tx, ty = 20 + c * (size + 6), 282 + r * (size + 6)
        b.append(picture(tx, ty, size, size, 14, i + 1))
        b.append(badge(plats[i], tx + 16, ty + 16, 20))
        if i in (0, 2, 6):
            b.append(f'<circle cx="{tx+size/2}" cy="{ty+size/2}" r="16" fill="#000" fill-opacity="0.4"/><path d="M{tx+size/2-5},{ty+size/2-8} l13,8 l-13,8 Z" fill="#fff"/>')
        if i == 4:
            b.append(f'<rect x="{tx}" y="{ty}" width="{size}" height="{size}" rx="14" fill="{HIGH}"/>')
            b.append(text(tx + size / 2, ty + size / 2 + 12, "♪", 34, VIOLET, 700, "middle"))
            b.append(badge(plats[i], tx + 16, ty + 16, 20))
    b.append(nav("library"))
    phone("".join(b), "mockup-library")


def settings():
    b = [text(24, 96, "Settings", 30, TEXT, 700), text(24, 120, "No account needed. Everything stays on this device.", 13, DIM)]
    y = 140
    b.append(card(20, y, W - 40, 150))
    b.append(text(38, y + 30, "Media server (optional)", 15, TEXT, 600))
    b.append(text(38, y + 52, "A fallback for when a platform blocks direct requests.", 12, DIM))
    b.append(f'<rect x="38" y="{y+66}" width="{W-76}" height="38" rx="13" fill="{HIGH}" stroke="{OUTLINE}"/>')
    b.append(text(52, y + 90, "https://your-server.example", 13, FAINT))
    b.append(f'<rect x="38" y="{y+112}" width="{W-76}" height="26" rx="10" fill="none"/>')
    b.append(text(38, y + 130, "Leave empty to use ZUNO's built-in readers.", 12, DIM))
    y = 304
    b.append(card(20, y, W - 40, 150))
    b.append(text(38, y + 30, "Updates", 15, TEXT, 600))
    b.append(text(38, y + 54, "You're on ZUNO 1.3.0. You have the latest version.", 12, DIM))
    b.append(f'<rect x="38" y="{y+66}" width="{W-76}" height="36" rx="13" fill="none" stroke="{OUTLINE}"/>')
    b.append(text(W / 2, y + 89, "Check for updates", 14, TEXT, 500, "middle"))
    b.append(text(38, y + 128, "Check automatically", 14, TEXT, 500))
    b.append(f'<rect x="{W-88}" y="{y+112}" width="46" height="26" rx="13" fill="{VIOLET}"/><circle cx="{W-55}" cy="{y+125}" r="10" fill="#fff"/>')
    y = 468
    b.append(card(20, y, W - 40, 100))
    b.append(text(38, y + 30, "Default video quality", 15, TEXT, 600))
    x = 38
    for label, sel in [("Best", False), ("1080p", True), ("720p", False), ("480p", False)]:
        c, w = chip(x, y + 48, label, sel)
        b.append(c)
        x += w + 8
    y = 582
    b.append(card(20, y, W - 40, 130))
    b.append(text(38, y + 30, "About", 15, TEXT, 600))
    b.append(mark(38, y + 46, 54))
    b.append(text(104, y + 70, "ZUNO 1.3.0", 15, TEXT, 600))
    b.append(text(104, y + 90, "Your media. Your way.", 13, "url(#brandH)", 500))
    b.append(mascot(W - 100, y + 42, 60))
    b.append(nav("settings"))
    phone("".join(b), "mockup-settings")


def brand():
    (OUT / "logo.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">{defs()}{mark(0, 0, 512)}</svg>',
        encoding="utf-8")
    (OUT / "mascot.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" width="200" height="200">{defs()}{mascot(0, 0, 200)}</svg>',
        encoding="utf-8")
    (OUT / "mascot-excited.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" width="200" height="200">{defs()}{mascot(0, 0, 200, "excited")}</svg>',
        encoding="utf-8")
    # Wide banner for the top of the README.
    bw, bh = 1280, 400
    body = [f'<rect width="{bw}" height="{bh}" fill="{BG}"/>',
            f'<rect width="{bw}" height="{bh}" fill="url(#glowV)"/><rect width="{bw}" height="{bh}" fill="url(#glowP)"/>',
            mark(110, 110, 180),
            text(330, 205, "ZUNO", 110, "url(#brandH)", 900, extra='letter-spacing="10"'),
            text(336, 262, "Your media. Your way.", 34, DIM),
            mascot(1010, 90, 200, "excited")]
    for i, p in enumerate(["instagram", "tiktok", "x", "facebook", "youtube", "pinterest", "bluesky", "reddit", "snapchat", "whatsapp"]):
        body.append(badge(p, 356 + i * 52, 320, 38))
    (OUT / "banner.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {bw} {bh}" width="{bw}" height="{bh}">{defs()}{"".join(body)}</svg>',
        encoding="utf-8")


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
    home()
    status()
    library()
    settings()
    print("Wrote", ", ".join(sorted(p.name for p in OUT.glob("*.svg"))))
