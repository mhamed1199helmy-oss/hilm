#!/usr/bin/env python3
"""Adaptive launcher icon pipeline for Hilm (حلم).

One input: an RGBA PNG where the alpha channel is the ink (colour in RGB,
shape in A). The script emits every asset Android needs for an adaptive
launcher icon, plus a verification sheet so the result can be judged by eye
before anything is installed.

    python3 tools/make_adaptive_icon.py ART.png                  # dry run -> tools/icon-staging/
    python3 tools/make_adaptive_icon.py ART.png --install        # write into app/src/main/res/

What it produces
----------------
res/drawable-{m,h,xh,xxh,xxxh}dpi/ic_launcher_foreground.png   108dp canvas, art inside the 66dp safe circle
res/drawable-{m,h,xh,xxh,xxxh}dpi/ic_launcher_monochrome.png   same geometry, single-colour silhouette (themed icons)
res/values/ic_launcher_background.xml                          background colour resource
res/mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml   foreground + monochrome + background
play-store-icon-512.png                                        512x512, opaque, full bleed
verification-sheet.png                                         raw / circle / squircle / rounded-square masks,
                                                               safe-zone overlay, true 48px row

Geometry (Android adaptive icon spec)
-------------------------------------
108dp layer canvas; the outer 18dp on each side is mask bleed; the guaranteed
visible area is a 66dp circle in the centre. The art is fitted to a 60dp box
centred on the canvas, so it clears the safe circle on every mask.

Nothing here touches the app unless --install is passed.
"""
import argparse
import os
import sys

from PIL import Image, ImageDraw, ImageFont

DENSITIES = [("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)]
CANVAS_DP = 108
SAFE_DP = 66
ART_DP = 60          # art fits inside this box, itself inside the 66dp safe circle
VISIBLE_DP = 72      # what most launcher masks actually show
STORE_PX = 512
HERE = os.path.dirname(os.path.abspath(__file__))
APP_RES = os.path.normpath(os.path.join(HERE, "..", "app", "src", "main", "res"))


def load_ink(path):
    """Open the art and return (rgba, bbox) trimmed to its alpha."""
    art = Image.open(path).convert("RGBA")
    bbox = art.getbbox()  # getbbox on RGBA ignores fully transparent pixels
    if bbox is None:
        sys.exit(f"error: {path} is fully transparent, there is no ink to use")
    return art.crop(bbox), bbox


def fit(ink, box_px):
    """Scale the trimmed art so its longest side is box_px, keeping aspect."""
    w, h = ink.size
    scale = box_px / max(w, h)
    return ink.resize((max(1, round(w * scale)), max(1, round(h * scale))), Image.LANCZOS)


def layer(ink, canvas_px, box_px, colour=None):
    """Centre the fitted art on a transparent canvas. colour=RGB replaces the ink colour."""
    out = Image.new("RGBA", (canvas_px, canvas_px), (0, 0, 0, 0))
    art = fit(ink, box_px)
    if colour is not None:
        solid = Image.new("RGBA", art.size, colour + (255,))
        solid.putalpha(art.getchannel("A"))
        art = solid
    out.paste(art, ((canvas_px - art.width) // 2, (canvas_px - art.height) // 2), art)
    return out


def hex_rgb(value):
    v = value.strip().lstrip("#")
    if len(v) == 3:
        v = "".join(c * 2 for c in v)
    if len(v) != 6:
        sys.exit(f"error: --bg wants a hex colour like #0A3524, got {value!r}")
    return tuple(int(v[i:i + 2], 16) for i in (0, 2, 4))


def mask_circle(size, d):
    m = Image.new("L", (size, size), 0)
    o = (size - d) // 2
    ImageDraw.Draw(m).ellipse((o, o, o + d, o + d), fill=255)
    return m


def mask_squircle(size, d):
    """Superellipse |x|^n + |y|^n = 1, the shape Pixel launchers use."""
    m = Image.new("L", (size, size), 0)
    n = 4.0
    steps = 720
    import math
    pts = []
    c = size / 2
    for i in range(steps):
        t = 2 * math.pi * i / steps
        ct, st = math.cos(t), math.sin(t)
        x = math.copysign(abs(ct) ** (2 / n), ct) * d / 2
        y = math.copysign(abs(st) ** (2 / n), st) * d / 2
        pts.append((c + x, c + y))
    ImageDraw.Draw(m).polygon(pts, fill=255)
    return m


def mask_rounded_square(size, d, radius):
    m = Image.new("L", (size, size), 0)
    o = (size - d) // 2
    ImageDraw.Draw(m).rounded_rectangle((o, o, o + d, o + d), radius=radius, fill=255)
    return m


def label_font(px):
    for candidate in (
        "/downloads/mockups/fonts/Almarai-Regular.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
    ):
        if os.path.exists(candidate):
            try:
                return ImageFont.truetype(candidate, px)
            except OSError:
                pass
    return ImageFont.load_default()


def verification_sheet(fg_px, bg_rgb, out_path, bg_img=None):
    """Draw the icon through the real launcher masks, with a safe-zone check."""
    size = fg_px.size[0]
    if bg_img is not None:
        flat = bg_img.resize((size, size), Image.LANCZOS).convert("RGBA")
    else:
        flat = Image.new("RGBA", (size, size), bg_rgb + (255,))
    flat.alpha_composite(fg_px)

    d = round(VISIBLE_DP / CANVAS_DP * size)      # 72dp of visible area
    masks = {
        "circle mask": mask_circle(size, d),
        "squircle mask": mask_squircle(size, d),
        "rounded square": mask_rounded_square(size, d, round(d * 0.22)),
    }

    def masked(mask):
        tile = Image.new("RGBA", (size, size), (236, 236, 236, 255))
        cut = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        cut.paste(flat, (0, 0), mask)
        tile.alpha_composite(cut)
        return tile

    panels = [("full bleed (108dp)", flat)] + [(name, masked(m)) for name, m in masks.items()]

    # safe-zone overlay: 66dp circle + the 60dp art box, on the raw layer
    overlay = flat.copy()
    od = ImageDraw.Draw(overlay)
    sd = round(SAFE_DP / CANVAS_DP * size)
    o = (size - sd) // 2
    od.ellipse((o, o, o + sd, o + sd), outline=(255, 0, 110, 255), width=max(2, size // 200))
    ad = round(ART_DP / CANVAS_DP * size)
    ao = (size - ad) // 2
    od.rectangle((ao, ao, ao + ad, ao + ad), outline=(0, 200, 255, 255), width=max(2, size // 240))

    thumb = 216
    pad = 18
    head = 46
    label_h = 26
    row_w = 4 * thumb + 5 * pad
    sheet_h = head + thumb + label_h + pad + thumb + label_h + pad + 120
    sheet = Image.new("RGB", (row_w, sheet_h), (250, 249, 246))
    dr = ImageDraw.Draw(sheet)
    f_head = label_font(22)
    f_lab = label_font(15)
    dr.text((pad, 14), "Hilm adaptive icon - mask check (108dp layer, 72dp visible)", font=f_head, fill=(30, 30, 30))

    x = pad
    for name, tile in panels:
        sheet.paste(tile.convert("RGB").resize((thumb, thumb), Image.LANCZOS), (x, head))
        dr.text((x, head + thumb + 6), name, font=f_lab, fill=(80, 80, 80))
        x += thumb + pad

    y2 = head + thumb + label_h + pad
    sheet.paste(overlay.convert("RGB").resize((thumb, thumb), Image.LANCZOS), (pad, y2))
    dr.text((pad, y2 + thumb + 6), "safe zone 66dp (pink) / art box 60dp (blue)", font=f_lab, fill=(80, 80, 80))

    # true 48px: the size the launcher actually draws on a mid-density phone
    x = pad + thumb + pad
    for px in (48, 72, 96):
        small = masked(masks["circle mask"])
        sheet.paste(small.convert("RGB").resize((px, px), Image.LANCZOS), (x, y2 + (thumb - px) // 2))
        dr.text((x, y2 + thumb + 6), f"{px}px", font=f_lab, fill=(80, 80, 80))
        x += px + pad

    sheet.save(out_path)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)


def main():
    ap = argparse.ArgumentParser(description="Build the Hilm adaptive launcher icon from one art PNG.")
    ap.add_argument("art", help="RGBA PNG where alpha is the ink")
    ap.add_argument("--bg", default="#0A3524", help="background colour (default: Hilm green #0A3524)")
    ap.add_argument("--mono", default="#FFFFFF", help="colour of the monochrome/themed layer")
    ap.add_argument("--bg-image", default=None,
                    help="full-bleed PNG used as the background layer instead of a flat colour")
    ap.add_argument("--out", default=os.path.join(HERE, "icon-staging"), help="where a dry run writes")
    ap.add_argument("--install", action="store_true", help="write straight into app/src/main/res/")
    args = ap.parse_args()

    bg_rgb = hex_rgb(args.bg)
    bg_img = None
    if args.bg_image:
        bg_img = Image.open(args.bg_image).convert("RGB")
        bg_rgb = bg_img.getpixel((bg_img.width // 2, bg_img.height // 2))
    ink, bbox = load_ink(args.art)
    root = APP_RES if args.install else args.out
    print(f"art      {args.art}  ink bbox {bbox}  trimmed {ink.size[0]}x{ink.size[1]}")
    print(f"output   {root}  ({'installed into the app' if args.install else 'dry run, app untouched'})")

    made = []
    for name, scale in DENSITIES:
        canvas = round(CANVAS_DP * scale)
        box = round(ART_DP * scale)

        fg = layer(ink, canvas, box)
        p = os.path.join(root, f"drawable-{name}", "ic_launcher_foreground.png")
        os.makedirs(os.path.dirname(p), exist_ok=True)
        fg.save(p)
        made.append(p)

        mono = layer(ink, canvas, box, colour=hex_rgb(args.mono))
        p = os.path.join(root, f"drawable-{name}", "ic_launcher_monochrome.png")
        mono.save(p)
        made.append(p)

        if bg_img is not None:
            p = os.path.join(root, f"drawable-{name}", "ic_launcher_background.png")
            bg_img.resize((canvas, canvas), Image.LANCZOS).save(p)
            made.append(p)

        if name == "xxxhdpi":
            fg_hi = fg

    if bg_img is None:
        write(os.path.join(root, "values", "ic_launcher_background.xml"),
              '<?xml version="1.0" encoding="utf-8"?>\n'
              '<resources>\n'
              f'    <color name="ic_launcher_background">{args.bg.upper()}</color>\n'
              '</resources>\n')
        bg_ref = "@color/ic_launcher_background"
    else:
        bg_ref = "@drawable/ic_launcher_background"

    adaptive = ('<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                f'    <background android:drawable="{bg_ref}" />\n'
                '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
                '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
                '</adaptive-icon>\n')
    for fname in ("ic_launcher.xml", "ic_launcher_round.xml"):
        write(os.path.join(root, "mipmap-anydpi-v26", fname), adaptive)

    preview = os.path.join(HERE, "icon-preview") if args.install else root
    os.makedirs(preview, exist_ok=True)

    store = Image.new("RGBA", (STORE_PX, STORE_PX), bg_rgb + (255,))
    if bg_img is not None:
        store = bg_img.resize((STORE_PX, STORE_PX), Image.LANCZOS).convert("RGBA")
    store.alpha_composite(layer(ink, STORE_PX, round(ART_DP / CANVAS_DP * STORE_PX)))
    p = os.path.join(preview, "play-store-icon-512.png")
    store.convert("RGB").save(p)
    made.append(p)

    sheet_path = os.path.join(preview, "verification-sheet.png")
    verification_sheet(fg_hi, bg_rgb, sheet_path, bg_img)
    made.append(sheet_path)

    for p in made:
        print("  wrote", p)
    if args.install:
        legacy = os.path.join(APP_RES, "drawable", "ic_launcher_foreground.xml")
        if os.path.exists(legacy):
            os.remove(legacy)
            print("  removed the old vector", legacy, "(the PNG layers replace it)")
        print("now rebuild: ./gradlew assembleDebug")


if __name__ == "__main__":
    main()
