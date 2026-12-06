package com.animepowers.client;

/**
 * Reine Mathematik des Power Wheels (keine Minecraft-Klassen, deshalb einzeln testbar).
 * Segment 0 liegt oben in der Mitte, die Segmente laufen im Uhrzeigersinn.
 * Bildschirm-Koordinaten: x nach rechts, y nach unten.
 */
public final class WheelMath {
    public static final double TWO_PI = Math.PI * 2.0D;
    /** Mittelpunkt von Segment 0: oben (-90 Grad). */
    public static final double START_ANGLE = -Math.PI / 2.0D;

    private WheelMath() {
    }

    /** Winkel der Segmentmitte in Radiant (Bildschirm-Winkel, atan2(dy, dx)). */
    public static double centerAngle(int index, int count) {
        return START_ANGLE + index * (TWO_PI / count);
    }

    /**
     * Welches Segment liegt in Richtung (dx, dy) vom Radmittelpunkt?
     *
     * @return Segmentindex oder -1, wenn der Mauszeiger in der Totzone (Radius <= deadZone) liegt oder es keine Segmente gibt
     */
    public static int segmentAt(int count, double dx, double dy, double deadZone) {
        if (count <= 0) {
            return -1;
        }
        if (dx * dx + dy * dy <= deadZone * deadZone) {
            return -1;
        }
        double seg = TWO_PI / count;
        double rel = Math.atan2(dy, dx) - START_ANGLE + seg / 2.0D;
        rel = rel % TWO_PI;
        if (rel < 0) {
            rel += TWO_PI;
        }
        int idx = (int) (rel / seg);
        return Math.min(idx, count - 1);
    }
}
