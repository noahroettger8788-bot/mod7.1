"""Erzeugt die Strahl-Textur des Kamehameha (selbst gezeichnet, keine externen Quellen):
  textures/entity/kamehameha_beam.png   64x32, vollstaendig deckend (Alpha 255), fast weiss mit hellblauen Energiestreifen.
Aufruf: python3 gen_kamehameha_beam.py <beam_out.png>   (nur Pillow)
Die Farbe des Strahls kommt aus der Vertex-Farbe (KamehamehaRenderer.TUBES), die Textur liefert nur die Helligkeits-Maserung.
u laeuft entlang des Strahls (wiederholt und scrollt), v um die Roehre herum (muss nahtlos sein: Streifen laufen entlang u).
"""
import sys, math
from PIL import Image

W, H = 64, 32


def main(path):
    im = Image.new("RGBA", (W, H), (255, 255, 255, 255))
    px = im.load()
    for y in range(H):
        for x in range(W):
            # Streifen entlang des Strahls (periodisch in v, nahtlos), schraeg versetzt und mit Pulsen entlang u
            vv = y / H
            stripe = 0.5 + 0.5 * math.sin(2 * math.pi * (vv * 3 + x / W * 1.0))
            pulse = 0.5 + 0.5 * math.sin(2 * math.pi * (x / W * 2 - vv * 1))
            k = 0.62 * stripe * 0.5 + 0.38 * pulse * 0.5 + 0.5  # 0.5..1.0
            k = max(0.0, min(1.0, k))
            r = int(190 + 65 * k)
            g = int(215 + 40 * k)
            b = 255
            px[x, y] = (r, g, b, 255)
    im.save(path)


if __name__ == "__main__":
    main(sys.argv[1])
