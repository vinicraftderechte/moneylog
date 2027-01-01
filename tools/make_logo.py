"""Das BrokeFriends-Logo: zerbrochene Münze plus Schriftzug."""
import os, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src/main/resources/assets/hugosmp_moneylog")
FONT = os.path.join(HERE, "font", "lilita-one-latin-400-normal.woff2")  # Lilita One, freie OFL-Schrift
INK = (38, 18, 14, 255)


def gradient(size, top, bottom):
    img = Image.new("RGBA", size)
    d = ImageDraw.Draw(img)
    for y in range(size[1]):
        t = y / max(1, size[1] - 1)
        d.line((0, y, size[0], y), fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)) + (255,))
    return img


def outlined(mask, fill, grow):
    """Füllung mit dunklem Rand und leichtem Schatten."""
    big = mask.filter(ImageFilter.GaussianBlur(grow / 2)).point(lambda v: 255 if v > 12 else 0)
    big = big.filter(ImageFilter.GaussianBlur(1.5))
    out = Image.new("RGBA", mask.size, (0, 0, 0, 0))
    shadow = ImageChops.offset(big, 0, grow // 2)
    out.paste(Image.new("RGBA", mask.size, (0, 0, 0, 110)), (0, 0), shadow)
    out.alpha_composite(Image.composite(Image.new("RGBA", mask.size, INK), Image.new("RGBA", mask.size, (0, 0, 0, 0)), big))
    out.alpha_composite(Image.composite(fill, Image.new("RGBA", mask.size, (0, 0, 0, 0)), mask))
    return out


def coin():
    """Goldmünze mit Dollarzeichen, in der Mitte zerbrochen."""
    n = 768
    face = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(face)
    d.ellipse((84, 84, 684, 684), fill=(181, 104, 12, 255))
    d.ellipse((104, 96, 664, 656), fill=(255, 193, 59, 255))
    d.ellipse((160, 152, 608, 600), fill=(232, 150, 24, 255))
    d.ellipse((176, 172, 592, 588), fill=(255, 208, 80, 255))
    font = ImageFont.truetype(FONT, 360)
    d.text((384, 384), "$", font=font, anchor="mm", fill=(255, 244, 200, 255), stroke_width=16, stroke_fill=(150, 82, 8, 255))
    d.arc((130, 122, 638, 630), 200, 260, fill=(255, 240, 190, 255), width=22)
    crack = [(430, 40), (352, 230), (436, 330), (340, 470), (412, 560), (338, 730)]
    left = Image.new("L", (n, n), 0)
    ImageDraw.Draw(left).polygon([(0, 0)] + crack + [(0, n)], fill=255)
    right = ImageChops.invert(left)

    out = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    for part, angle, dx, dy in ((left, 7, -38, 10), (right, -9, 40, -12)):
        half = face.copy()
        half.putalpha(ImageChops.multiply(face.getchannel("A"), part))
        half = half.rotate(angle, resample=Image.BICUBIC, center=(384, 560), translate=(dx, dy))
        out.alpha_composite(outlined(half.getchannel("A"), half, 40))
    return out.crop(out.getbbox())


def word(text, size, top, bottom):
    font = ImageFont.truetype(FONT, size)
    box = font.getbbox(text)
    w, h = box[2] - box[0] + 80, box[3] - box[1] + 90
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).text((40 - box[0], 36 - box[1]), text, font=font, fill=255)
    img = outlined(mask, gradient((w, h), top, bottom), 30)
    return img.crop(img.getbbox())


def wordmark():
    """Münze links, daneben BROKE über FRIENDS."""
    c = coin()
    top = word("BROKE", 250, (255, 255, 255), (214, 204, 210))
    bottom = word("FRIENDS", 250, (255, 226, 110), (255, 150, 30))
    text_h = top.height + bottom.height - 34
    c = c.resize((int(c.width * text_h / c.height), text_h), Image.LANCZOS)
    w = c.width + 24 + max(top.width, bottom.width)
    img = Image.new("RGBA", (w, text_h), (0, 0, 0, 0))
    img.alpha_composite(c, (0, 0))
    img.alpha_composite(top, (c.width + 24, 0))
    img.alpha_composite(bottom, (c.width + 24, top.height - 34))
    return img


def square(img, side):
    scale = side / max(img.size)
    small = img.resize((round(img.width * scale), round(img.height * scale)), Image.LANCZOS)
    out = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    out.alpha_composite(small, ((side - small.width) // 2, (side - small.height) // 2))
    return out


if __name__ == "__main__":
    os.makedirs(ASSETS + "/textures/gui/logo", exist_ok=True)
    mark, c = wordmark(), coin()
    # Höhe 28 Menü-Einheiten, je Pixelgröße k (halbe Schritte)
    height = 28
    width = round(height * mark.width / mark.height)
    for half in range(2, 13):
        k = half / 2
        mark.resize((int(width * k + 0.5), int(height * k + 0.5)), Image.LANCZOS).save(f"{ASSETS}/textures/gui/logo/{half}.png", optimize=True)
    square(c, 128).save(ASSETS + "/icon.png", optimize=True)
    print("WIDTH", width)
    if os.environ.get("SHEET"):
        sheet = Image.new("RGBA", (900, 420), (36, 23, 25, 255))
        big = mark.resize((round(mark.width * 300 / mark.height), 300), Image.LANCZOS)
        sheet.alpha_composite(big if big.width <= 880 else big.resize((880, round(big.height * 880 / big.width))), (10, 10))
        small = mark.resize((width * 2, height * 2), Image.LANCZOS)
        sheet.alpha_composite(small, (20, 340))
        sheet.alpha_composite(square(c, 96), (300, 320))
        sheet.save(os.environ["SHEET"])
