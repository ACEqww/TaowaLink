from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os

ROOT = r"D:\DSH\TaowaLink\app\src\main\res"
FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"

def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

def rounded_mask(size, radius):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, size - 1, size - 1], radius=radius, fill=255)
    return m

def make_icon(size, adaptive=False):
    S = size * 4  # supersample
    if adaptive:
        img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    else:
        img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        # vertical gradient terracotta
        grad = Image.new("RGB", (1, S))
        top = (232, 145, 106)
        bot = (168, 70, 45)
        px = grad.load()
        for y in range(S):
            t = y / (S - 1)
            # ease
            t = t ** 1.05
            px[0, y] = lerp(top, bot, t)
        grad = grad.resize((S, S))
        img.paste(grad, (0, 0))
        # soft top-left highlight
        hi = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        hd = ImageDraw.Draw(hi)
        hd.ellipse([-S * 0.35, -S * 0.55, S * 0.85, S * 0.35], fill=(255, 255, 255, 26))
        hi = hi.filter(ImageFilter.GaussianBlur(S * 0.06))
        img = Image.alpha_composite(img, hi)
        # subtle bottom vignette
        vg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        vd = ImageDraw.Draw(vg)
        vd.ellipse([-S * 0.3, S * 0.55, S * 1.3, S * 1.5], fill=(60, 20, 10, 60))
        vg = vg.filter(ImageFilter.GaussianBlur(S * 0.08))
        img = Image.alpha_composite(img, vg)
        # mask
        mask = rounded_mask(S, int(S * 0.225))
        img.putalpha(mask)

    d = ImageDraw.Draw(img)
    # glyph 陶
    font_size = int(S * (0.47 if adaptive else 0.52))
    font = ImageFont.truetype(FONT_BOLD, font_size)
    text = "陶"
    bbox = d.textbbox((0, 0), text, font=font)
    tw = bbox[2] - bbox[0]
    th = bbox[3] - bbox[1]
    cx = S / 2
    cy = S * (0.5 if adaptive else 0.485)
    x = cx - tw / 2 - bbox[0]
    y = cy - th / 2 - bbox[1]
    # shadow
    sh = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.text((x, y + S * 0.012), text, font=font, fill=(90, 30, 15, 110))
    sh = sh.filter(ImageFilter.GaussianBlur(S * 0.012))
    img = Image.alpha_composite(img, sh)
    d = ImageDraw.Draw(img)
    d.text((x, y), text, font=font, fill=(255, 250, 246, 255))

    # small link/chain accent under glyph (two interlocking rounded rects)
    if not adaptive:
        lw = int(S * 0.13)
        lh = int(S * 0.052)
        lx = int(S * 0.5 - lw * 0.52)
        ly = int(S * 0.775)
        ring = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        rd = ImageDraw.Draw(ring)
        rd.rounded_rectangle([lx, ly, lx + lw, ly + lh], radius=lh // 2, outline=(255, 245, 238, 210), width=int(S * 0.012))
        rd.rounded_rectangle([lx + int(lw * 0.45), ly + int(lh * 0.32), lx + int(lw * 1.45), ly + int(lh * 1.32)], radius=lh // 2, outline=(255, 245, 238, 210), width=int(S * 0.012))
        ring = ring.rotate(-18, center=(S / 2, S * 0.8), resample=Image.BICUBIC)
        img = Image.alpha_composite(img, ring)

    return img.resize((size, size), Image.LANCZOS)

# legacy mipmaps
for folder, size in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
    out = os.path.join(ROOT, folder)
    os.makedirs(out, exist_ok=True)
    icon = make_icon(size)
    icon.save(os.path.join(out, "ic_launcher.png"))
    icon.save(os.path.join(out, "ic_launcher_round.png"))

# adaptive foreground: 432dp canvas, glyph within safe zone
fg = make_icon(432, adaptive=True)
fg.save(os.path.join(ROOT, "mipmap-xxxhdpi", "ic_launcher_foreground.png"))
# a 432px foreground is also useful at xxhdpi? adaptive uses drawable, place in drawable-nodpi instead
fg.save(os.path.join(ROOT, "drawable", "ic_launcher_foreground.png"))
print("icons generated")
