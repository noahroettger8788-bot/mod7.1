package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Zeichnet die Rasengan-Kugel aus selbst berechneter Geometrie (UV-Kugeln) mit der selbst erzeugten Textur
 * rasengan.png (Atlas aus zwei Spiralmustern, erzeugt von tools/gen_rasengan_texture.py).
 *
 * Die Kugel besteht aus 6 ineinander liegenden Schichten, die von aussen nach innen gezeichnet werden:
 * zwei weiche blaue Huellen, zwei hell weiss-blaue Wirbelschichten, ein weisser Kern und ein heller Kernpunkt.
 * Jede Schicht dreht sich mit eigener Geschwindigkeit um wechselnde Achsen (teils gegenlaeufig), dazu kommen
 * leichtes Pulsieren und ein kleines Wackeln des Ganzen. Alles ist leuchtend (fullbright).
 * Wird vom RasenganLayer (3rd Person, alle Spieler) und vom RasenganFirstPerson (eigene Hand) benutzt.
 */
@OnlyIn(Dist.CLIENT)
public final class RasenganRenderer {
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(AnimePowers.MOD_ID, "textures/entity/rasengan.png");

    // ------------------------------------------------------------ Einstellbare Werte
    /** Kugelradius in Bloecken (ohne Huelle) in der 3. Person. Die aeusserste Huelle ist 1.3x so gross. */
    public static final float RADIUS_WORLD = 0.15F;
    /** Kugelradius in der Ego-Ansicht. */
    public static final float RADIUS_FIRST_PERSON = 0.14F;
    /** Staerke des Pulsierens (0.06 = +-6 Prozent Groesse). */
    private static final float PULSE_AMOUNT = 0.06F;
    /** Staerke des Wackelns der ganzen Kugel (Anteil des Radius). */
    private static final float WOBBLE_AMOUNT = 0.06F;

    private static final int STACKS = 10;
    private static final int SLICES = 16;
    /** Einheitskugel: pro Eckpunkt x, y, z, u, v (einmal berechnet). */
    private static final float[][] UNIT = new float[(STACKS + 1) * (SLICES + 1)][5];

    /** Der Atlas hat zwei Haelften (oben = Muster A, unten = Muster B); kleiner Rand gegen Kantenbluten. */
    private static final float ATLAS_INSET = 0.004F;
    private static final float ATLAS_SPAN = 0.492F;

    /**
     * Schichten von aussen nach innen. Spalten: Radius-Faktor, Rot, Gruen, Blau, Alpha, Atlas-Haelfte (0/1),
     * Drehfaktoren fuer Y, X, Z (Grad pro "spin"-Grad), Grundwinkel Y, X, Z.
     */
    private static final float[][] LAYERS = {
            //  scale  r     g     b     a     half  ySpd   xSpd   zSpd   y0    x0     z0
            {1.30F, 0.40F, 0.68F, 1.00F, 0.30F, 1, -0.55F, 0.35F, 0.20F, 0.0F, 20.0F, 0.0F},
            {1.12F, 0.62F, 0.84F, 1.00F, 0.50F, 0, 0.80F, -0.50F, 0.00F, 0.0F, 70.0F, 30.0F},
            {0.90F, 0.85F, 0.95F, 1.00F, 0.85F, 1, -1.50F, 0.00F, 0.90F, 0.0F, 40.0F, 0.0F},
            {0.70F, 1.00F, 1.00F, 1.00F, 0.90F, 0, 1.10F, 1.90F, 0.00F, 0.0F, 0.0F, 0.0F},
            {0.50F, 1.00F, 1.00F, 1.00F, 1.00F, 1, -2.30F, 0.00F, 0.70F, 0.0F, 60.0F, 0.0F},
            {0.30F, 1.00F, 1.00F, 1.00F, 1.00F, 0, 1.70F, 2.60F, 0.00F, 0.0F, 0.0F, 15.0F},
    };

    static {
        for (int i = 0; i <= STACKS; i++) {
            double lat = Math.PI * i / STACKS - Math.PI / 2.0D;
            float y = (float) Math.sin(lat);
            float ring = (float) Math.cos(lat);
            for (int j = 0; j <= SLICES; j++) {
                double lon = 2.0D * Math.PI * j / SLICES;
                float[] v = UNIT[i * (SLICES + 1) + j];
                v[0] = ring * (float) Math.cos(lon);
                v[1] = y;
                v[2] = ring * (float) Math.sin(lon);
                v[3] = j / (float) SLICES;
                v[4] = i / (float) STACKS;
            }
        }
    }

    private RasenganRenderer() {
    }

    /**
     * @param radius   Kugelradius in Bloecken (Mittelpunkt = aktueller Ursprung des PoseStack)
     * @param spinDeg  Drehwinkel in Grad (interpoliert)
     * @param age      fortlaufende Zeit in Ticks fuer Pulsieren und Wackeln
     * @param alpha    0..1, fuer sanftes Ein-/Ausblenden
     */
    public static void render(PoseStack poseStack, MultiBufferSource buffer, float radius, float spinDeg,
                              float age, float alpha) {
        if (radius <= 0.001F || alpha <= 0.01F) {
            return;
        }
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        poseStack.pushPose();
        // leichte Unruhe: die ganze Kugel zittert minimal in alle Richtungen
        float wobble = radius * WOBBLE_AMOUNT;
        poseStack.translate(Mth.sin(age * 1.9F) * wobble, Mth.sin(age * 2.3F + 1.1F) * wobble,
                Mth.sin(age * 1.7F + 2.2F) * wobble);

        for (int l = 0; l < LAYERS.length; l++) {
            float[] layer = LAYERS[l];
            // jede Schicht pulsiert leicht versetzt
            float pulse = 1.0F + PULSE_AMOUNT * Mth.sin(age * (0.9F + 0.17F * l) + l * 1.3F);
            float size = radius * layer[0] * pulse;

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(layer[9] + layer[6] * spinDeg));
            poseStack.mulPose(Axis.XP.rotationDegrees(layer[10] + layer[7] * spinDeg));
            poseStack.mulPose(Axis.ZP.rotationDegrees(layer[11] + layer[8] * spinDeg));
            poseStack.scale(size, size, size);
            sphere(vc, poseStack, layer[1], layer[2], layer[3], layer[4] * alpha, layer[5] > 0.5F ? 0.5F : 0.0F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private static void sphere(VertexConsumer vc, PoseStack poseStack, float r, float g, float b, float a,
                               float atlasOffset) {
        PoseStack.Pose last = poseStack.last();
        Matrix4f matrix = last.pose();
        Matrix3f normal = last.normal();
        for (int i = 0; i < STACKS; i++) {
            for (int j = 0; j < SLICES; j++) {
                float[] p0 = UNIT[i * (SLICES + 1) + j];
                float[] p1 = UNIT[i * (SLICES + 1) + j + 1];
                float[] p2 = UNIT[(i + 1) * (SLICES + 1) + j + 1];
                float[] p3 = UNIT[(i + 1) * (SLICES + 1) + j];
                vertex(vc, matrix, normal, p0, r, g, b, a, atlasOffset);
                vertex(vc, matrix, normal, p1, r, g, b, a, atlasOffset);
                vertex(vc, matrix, normal, p2, r, g, b, a, atlasOffset);
                vertex(vc, matrix, normal, p3, r, g, b, a, atlasOffset);
            }
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, float[] p,
                               float r, float g, float b, float a, float atlasOffset) {
        vc.vertex(matrix, p[0], p[1], p[2])
                .color(r, g, b, a)
                .uv(p[3], atlasOffset + ATLAS_INSET + p[4] * ATLAS_SPAN)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, p[0], p[1], p[2])
                .endVertex();
    }
}
