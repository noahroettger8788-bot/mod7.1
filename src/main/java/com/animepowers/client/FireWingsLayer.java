package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Render-Layer, der die Fire Wings an jeden Spieler haengt, der sie aktiv hat
 * (auch fremde Spieler im Multiplayer). Die Fluegel bestehen aus 8 flammenfoermigen Federn je Seite
 * plus einem leuchtenden Fluegelarm und werden leuchtend (fullbright) gezeichnet.
 */
@OnlyIn(Dist.CLIENT)
public class FireWingsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(AnimePowers.MOD_ID, "textures/entity/fire_wings.png");

    private final float[][] leftPts = new float[WingGeometry.SEGMENTS + 1][3];
    private final float[][] rightPts = new float[WingGeometry.SEGMENTS + 1][3];
    private final float[] center = new float[3];
    private final float[] perp = new float[3];
    private final float[] tmp = new float[3];

    public FireWingsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (player.isInvisible() || player.isSpectator()) {
            return;
        }
        ClientWingsState.Anim anim = ClientWingsState.get(player.getUUID());
        if (anim == null) {
            return;
        }
        float open = Mth.lerp(partialTick, anim.openO, anim.open);
        if (open <= 0.01F) {
            return;
        }
        float flight = Mth.lerp(partialTick, anim.flightO, anim.flight);
        float phase = Mth.lerp(partialTick, anim.phaseO, anim.phase);
        WingGeometry.Pose pose = WingGeometry.Pose.of(open, flight, phase, ageInTicks);
        float alpha = Mth.clamp(open * 1.4F, 0.0F, 1.0F);

        poseStack.pushPose();
        // Den von Vanilla gespiegelten Modell-Raum zurueckdrehen: danach gilt der "Spieler-Frame"
        // aus WingGeometry (+x rechts, +y hoch, +z hinten).
        poseStack.translate(0.0F, 1.501F, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);

        if (player.isCrouching()) {
            // Oberkoerper beugt sich nach vorn: Fluegel um den Nacken mitkippen
            poseStack.translate(0.0F, 1.3F, 0.0F);
            poseStack.mulPose(Axis.XP.rotation(-0.5F));
            poseStack.translate(0.0F, -1.5F, 0.0F);
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        PoseStack.Pose last = poseStack.last();
        Matrix4f matrix = last.pose();
        Matrix3f normal = last.normal();

        for (int side = -1; side <= 1; side += 2) {
            drawArm(vc, matrix, normal, pose, side, alpha);
            for (int i = 0; i < WingGeometry.FEATHERS; i++) {
                float t = i / (float) (WingGeometry.FEATHERS - 1);
                // innen gelb, aussen rot-orange
                float g = 1.0F - 0.40F * t;
                float b = 1.0F - 0.70F * t;
                drawFeather(vc, matrix, normal, pose, side, i, false, alpha, g, b);
                drawFeather(vc, matrix, normal, pose, side, i, true, alpha * 0.65F, g, b);
            }
        }
        poseStack.popPose();
    }

    private void drawFeather(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, WingGeometry.Pose pose,
                             float side, int feather, boolean cross, float alpha, float g, float b) {
        for (int k = 0; k <= WingGeometry.SEGMENTS; k++) {
            float s = k / (float) WingGeometry.SEGMENTS;
            float halfWidth = WingGeometry.feather(pose, feather, s, center, perp);
            float ox;
            float oy;
            float oz;
            if (cross) {
                // zweites Band senkrecht zur Fluegelebene: sichtbar auch von der Seite
                halfWidth *= 0.7F;
                ox = 0.0F;
                oy = 0.0F;
                oz = halfWidth;
            } else {
                ox = perp[0] * halfWidth;
                oy = perp[1] * halfWidth;
                oz = 0.0F;
            }
            WingGeometry.toPlayerFrame(pose, side, center[0] - ox, center[1] - oy, center[2] - oz, tmp);
            set(leftPts[k], tmp);
            WingGeometry.toPlayerFrame(pose, side, center[0] + ox, center[1] + oy, center[2] + oz, tmp);
            set(rightPts[k], tmp);
        }
        emitStrip(vc, matrix, normal, alpha, g, b, 0.0F, 1.0F);
    }

    private void drawArm(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, WingGeometry.Pose pose,
                         float side, float alpha) {
        int n = WingGeometry.ARM_SEGMENTS;
        float[][] left = new float[n + 1][3];
        float[][] right = new float[n + 1][3];
        for (int k = 0; k <= n; k++) {
            float u = k / (float) n;
            float halfWidth = WingGeometry.arm(u, center, perp);
            WingGeometry.toPlayerFrame(pose, side, center[0] - perp[0] * halfWidth, center[1] - perp[1] * halfWidth, center[2], left[k]);
            WingGeometry.toPlayerFrame(pose, side, center[0] + perp[0] * halfWidth, center[1] + perp[1] * halfWidth, center[2], right[k]);
        }
        // Der Arm nutzt nur den hellen oberen Teil der Textur (v 0.02 .. 0.22)
        for (int k = 0; k < n; k++) {
            float v0 = 0.02F + 0.20F * (k / (float) n);
            float v1 = 0.02F + 0.20F * ((k + 1) / (float) n);
            quad(vc, matrix, normal, left[k], right[k], right[k + 1], left[k + 1], v0, v1, alpha, 1.0F, 0.85F);
        }
    }

    private void emitStrip(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, float alpha, float g, float b,
                           float vStart, float vEnd) {
        for (int k = 0; k < WingGeometry.SEGMENTS; k++) {
            float v0 = Mth.lerp(k / (float) WingGeometry.SEGMENTS, vStart, vEnd);
            float v1 = Mth.lerp((k + 1) / (float) WingGeometry.SEGMENTS, vStart, vEnd);
            quad(vc, matrix, normal, leftPts[k], rightPts[k], rightPts[k + 1], leftPts[k + 1], v0, v1, alpha, g, b);
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f matrix, Matrix3f normal,
                             float[] a, float[] b, float[] c, float[] d,
                             float v0, float v1, float alpha, float g, float bl) {
        vertex(vc, matrix, normal, a, 0.0F, v0, alpha, g, bl);
        vertex(vc, matrix, normal, b, 1.0F, v0, alpha, g, bl);
        vertex(vc, matrix, normal, c, 1.0F, v1, alpha, g, bl);
        vertex(vc, matrix, normal, d, 0.0F, v1, alpha, g, bl);
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, float[] p,
                               float u, float v, float alpha, float g, float b) {
        vc.vertex(matrix, p[0], p[1], p[2])
                .color(1.0F, g, b, alpha)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static void set(float[] target, float[] source) {
        target[0] = source[0];
        target[1] = source[1];
        target[2] = source[2];
    }
}
