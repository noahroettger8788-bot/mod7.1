package com.animepowers.client;

import net.minecraft.util.Mth;

/**
 * Rein mathematische Beschreibung der Fire Wings (keine Minecraft-Rendering-Klassen).
 * Wird vom Renderer (Flaechen) und von den Partikeleffekten (Positionen) gemeinsam genutzt,
 * damit Partikel genau an den Federn der Fluegel entstehen.
 *
 * Koordinatensystem "Spieler-Frame": +x = rechts vom Spieler, +y = hoch, +z = nach hinten (Ruecken).
 * Einheit: Bloecke (vor Spieler-Skalierung 0.9375).
 * Fluegel-lokal: +x = vom Koerper weg, +y = hoch, +z = nach hinten.
 */
public final class WingGeometry {
    public static final int FEATHERS = 8;
    public static final int SEGMENTS = 6;
    public static final int ARM_SEGMENTS = 8;
    public static final float WING_SCALE = 0.8F;

    /** Ansatzpunkt der Fluegel am Ruecken (Spieler-Frame, rechte Seite). */
    private static final float ROOT_X = 0.13F;
    private static final float ROOT_Y = 1.30F;
    private static final float ROOT_Z = 0.17F;

    private WingGeometry() {
    }

    /** Pro Frame berechnete Werte (Oeffnung, Flattern, Zeit). */
    public static final class Pose {
        public float scale;
        public float cosRoll;
        public float sinRoll;
        public float cosSweep;
        public float sinSweep;
        public float time;
        public float open;

        public static Pose of(float open, float flight, float phase, float time) {
            Pose p = new Pose();
            float e = Mth.clamp(open, 0.0F, 1.0F);
            e = e * e * (3.0F - 2.0F * e); // smoothstep: weiches Auf- und Zuklappen
            float flap = Mth.sin(phase);
            float amplitude = Mth.lerp(flight, 0.10F, 0.42F);
            float roll = Mth.lerp(e, 0.55F, 0.10F) + amplitude * flap * e;
            float sweep = Mth.lerp(e, 1.25F, 0.40F) + 0.08F * flight * Mth.cos(phase);
            p.scale = WING_SCALE * (0.25F + 0.75F * e);
            p.cosRoll = Mth.cos(roll);
            p.sinRoll = Mth.sin(roll);
            p.cosSweep = Mth.cos(sweep);
            p.sinSweep = Mth.sin(sweep);
            p.time = time;
            p.open = e;
            return p;
        }
    }

    // ------------------------------------------------------------ Federn

    /**
     * Mittellinie einer Feder in Fluegel-lokalen Koordinaten.
     * @param center out[3] Punkt auf der Mittellinie
     * @param perp   out[3] Einheitsvektor quer zur Feder (in der Fluegelebene)
     * @return halbe Breite der Feder an dieser Stelle
     */
    public static float feather(Pose pose, int i, float s, float[] center, float[] perp) {
        float t = i / (float) (FEATHERS - 1);
        float u = 0.12F + 0.88F * t;

        // Fluegelarm: quadratische Bezierkurve (0,0) -> (0.55,0.95) -> (1.35,1.15)
        float ax = 2.0F * u * (1.0F - u) * 0.55F + u * u * 1.35F;
        float ay = 2.0F * u * (1.0F - u) * 0.95F + u * u * 1.15F;

        float beta = Mth.lerp((float) Math.pow(t, 0.85D), -1.30F, 0.10F);
        float dx = Mth.cos(beta);
        float dy = Mth.sin(beta);
        float px = -dy;
        float py = dx;
        float length = Mth.lerp(t, 1.0F, 1.75F);

        float curl = 0.22F * length * s * s;
        float wobble = Mth.sin(pose.time * 0.30F + i * 1.7F + s * 4.2F) * 0.09F * s;
        float wobbleZ = Mth.sin(pose.time * 0.23F + i * 2.3F + s * 3.1F) * 0.07F * s;

        center[0] = ax + dx * length * s + px * (curl + wobble);
        center[1] = ay + dy * length * s + py * (curl + wobble);
        center[2] = 0.03F * i + wobbleZ;
        perp[0] = px;
        perp[1] = py;
        perp[2] = 0.0F;

        float shape = (float) Math.pow(1.0F - s, 0.75D) * (0.4F + 0.6F * Math.min(1.0F, s * 6.0F));
        return (0.16F + 0.05F * t) * shape;
    }

    /** Mittellinie des Fluegelarms (Knochen). u in [0,1]. */
    public static float arm(float u, float[] center, float[] perp) {
        float inv = 1.0F - u;
        center[0] = 2.0F * u * inv * 0.55F + u * u * 1.35F;
        center[1] = 2.0F * u * inv * 0.95F + u * u * 1.15F;
        center[2] = 0.02F;
        float tx = 2.0F * inv * 0.55F + 2.0F * u * 0.80F;
        float ty = 2.0F * inv * 0.95F + 2.0F * u * 0.20F;
        float len = Mth.sqrt(tx * tx + ty * ty);
        perp[0] = -ty / len;
        perp[1] = tx / len;
        perp[2] = 0.0F;
        return 0.10F * (1.0F - 0.5F * u);
    }

    // ------------------------------------------------------------ Transformation

    /**
     * Fluegel-lokal -> Spieler-Frame. side = +1 (rechter Fluegel) oder -1 (linker Fluegel, gespiegelt).
     */
    public static void toPlayerFrame(Pose pose, float side, float lx, float ly, float lz, float[] out) {
        float x = lx * pose.scale;
        float y = ly * pose.scale;
        float z = lz * pose.scale;

        // Schlagbewegung (Drehung um die Z-Achse)
        float rx = x * pose.cosRoll - y * pose.sinRoll;
        float ry = x * pose.sinRoll + y * pose.cosRoll;

        // Zurueckschwenken zum Ruecken (Drehung um die Y-Achse)
        float sx = rx * pose.cosSweep - z * pose.sinSweep;
        float sz = rx * pose.sinSweep + z * pose.cosSweep;

        out[0] = side * (ROOT_X + sx);
        out[1] = ROOT_Y + ry;
        out[2] = ROOT_Z + sz;
    }
}
