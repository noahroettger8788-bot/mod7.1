"""Erzeugt das Kamehameha-Symbol (selbst gezeichnet, keine externen Quellen):
  textures/gui/power/kamehameha.png   32x32 Symbol fuer Power Wheel und HUD
Aufruf: python3 gen_kamehameha_icon.py <icon_out.png>   (Python, numpy-frei, nur Pillow)
Motiv: blau-weisse Energiekugel links, Strahl nach rechts.
"""
import sys, math
from PIL import Image


def clamp(v, lo=0.0, hi=1.0):
    return max(lo, min(hi, v))


def icon(path):
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = im.load()
    bx, by = 9.5, 15.5  # Kugelzentrum
    for y in range(32):
        for x in range(32):
            dx, dy = x - bx, y - by
            d = math.hypot(dx, dy)
            # Kugel: weisser Kern, blaue Huelle, weicher Glow
            ball = clamp(1.0 - d / 9.0)
            # Strahl: waagerechtes Band, nach rechts duenner werdend, leichtes Glow
            half = 4.2 - 0.07 * max(0.0, x - bx)
            beam = 0.0
            if x >= bx:
                beam = clamp(1.0 - abs(y - by) / max(half, 0.5)) * clamp(1.0 - (x - bx) / 26.0 + 0.25)
            glow = max(ball ** 1.5, beam)
            if glow <= 0.03:
                continue
            core = max(clamp(1.0 - d / 4.0), clamp(1.0 - abs(y - by) / 1.6) * (1.0 if x >= bx else 0.0) * clamp(1.0 - (x - bx) / 28.0))
            r = int(40 + 215 * core)
            g = int(130 + 125 * core)
            b = 255
            a = int(255 * clamp(glow * 1.6))
            px[x, y] = (r, g, b, a)
    im.save(path)


if __name__ == "__main__":
    icon(sys.argv[1] if len(sys.argv) > 1 else "kamehameha.png")
