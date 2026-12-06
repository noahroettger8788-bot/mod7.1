"""Erzeugt textures/entity/rasengan.png (256x256, selbst berechnet, keine externen Quellen).

Atlas aus zwei Haelften (jeweils 256 x 128, u = Laengengrad, v = Breitengrad der UV-Kugel):
  oben  (v 0.0 - 0.5): Muster A - dichte, feine Spiralarme, eine Drehrichtung, helles Weiss-Blau
  unten (v 0.5 - 1.0): Muster B - gegenlaeufige, leicht verwirbelte Arme, kuehleres Blau
Alle Linien laufen nahtlos um die Kugel (ganzzahlige Armzahl) und treffen sich an den Polen (Wirbel-Zentrum).
Die Farbe ist hell (Weiss in den Linien); der Renderer faerbt pro Schicht weiter ein (Kern weiss, Huelle blau).
"""
import sys
import numpy as np
from PIL import Image

W, HALF = 256, 128


def line(phase, sigma):
    """Duenne Linie bei ganzzahliger Phase (Gauss-Profil, Breite sigma in Zyklen)."""
    d = phase - np.round(phase)
    return np.exp(-(d / sigma) ** 2)


def pattern(kind):
    u = (np.arange(W)[None, :] + 0.5) / W
    v = (np.arange(HALF)[:, None] + 0.5) / HALF
    # Breite der Linien nimmt zu den Polen hin nicht ab: dort werden sie durch die Konvergenz ohnehin dichter
    if kind == "A":
        i = line(16 * u + 3.2 * v, 0.055)
        i = np.maximum(i, 0.85 * line(9 * u - 2.4 * v + 0.3, 0.050))
        i = np.maximum(i, 0.55 * line(34 * u + 5.0 * v + 0.1, 0.085))
        bg_alpha = 135 + 35 * np.sin(2 * np.pi * (3 * u + 1.5 * v))
        bg = np.array([185, 225, 255], dtype=float)
    else:
        warp = 0.12 * np.sin(2 * np.pi * (3 * u + 2 * v)) + 0.06 * np.sin(2 * np.pi * (7 * u - 3 * v))
        i = line(12 * u - 4.2 * v + warp, 0.055)
        i = np.maximum(i, 0.80 * line(21 * u + 1.6 * v + 0.5 * warp, 0.050))
        i = np.maximum(i, 0.50 * line(7 * u + 2.8 * v + 0.2, 0.070))
        bg_alpha = 105 + 35 * np.sin(2 * np.pi * (4 * u - 2 * v) + 1.0)
        bg = np.array([150, 205, 255], dtype=float)
    # Im Aequatorbereich etwas heller (Wirbel wirkt dort am dichtesten), an den Polen ruhiger
    lat = np.sin(np.pi * v)
    i = np.clip(i * (0.75 + 0.25 * lat), 0.0, 1.0)
    white = np.array([255, 255, 255], dtype=float)
    rgb = bg[None, None, :] * (1 - i[..., None]) + white[None, None, :] * i[..., None]
    a = bg_alpha * (1 - i) + 255.0 * i
    return np.dstack([rgb, a]).clip(0, 255).astype(np.uint8)


def main(out):
    atlas = np.vstack([pattern("A"), pattern("B")])
    Image.fromarray(atlas, "RGBA").save(out)


if __name__ == "__main__":
    main(sys.argv[1])
