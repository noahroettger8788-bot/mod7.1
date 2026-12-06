package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.animepowers.power.KamehamehaPower;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.UUID;

/**
 * Zeichnet Energiekugel (Aufladen) und Strahl (Abschuss) des Kamehameha fuer ALLE Spieler im Sichtbereich, auch die
 * eigene Figur (3. Person und Ego-Ansicht). Gezeichnet wird in Weltkoordinaten in der Stufe AFTER_PARTICLES von
 * RenderLevelStageEvent, nicht als RenderLayer: so funktioniert dieselbe Zeichnung in beiden Ansichten und der Strahl
 * wird nicht abgeschnitten, wenn die Spielfigur selbst ausserhalb des Bildes ist.
 *
 * Positionen kommen aus denselben Formeln wie auf dem Server (KamehamehaPower.chargeCenter/muzzle), nur mit
 * interpolierten Werten. Die Kugel benutzt den RasenganRenderer (gleiche Textur/Technik), der Strahl besteht aus drei
 * ineinander liegenden, leuchtenden Roehren (selbst berechnete Geometrie) mit der Textur kamehameha_beam.png
 * (tools/gen_kamehameha_beam.py), die entlang des Strahls scrollt.
 *
 * UNGETESTET (nie kompiliert, nie im Spiel gesehen): Matrix-/Kamera-Handhabung der Stufe, Render-Typ-Flush und Optik.
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class KamehamehaRenderer {
    public static final ResourceLocation BEAM_TEXTURE =
            new ResourceLocation(AnimePowers.MOD_ID, "textures/entity/kamehameha_beam.png");

    // ------------------------------------------------------------ Einstellbare Werte
    /** Kugelradius beim Aufladen (Bloecke) bei Ladung 0 und bei voller Ladung. */
    private static final float BALL_RADIUS_START = 0.06F;
    private static final float BALL_RADIUS_FULL = 0.30F;
    /** Kugelradius an der Muendung des Strahls (Faktor auf den Strahlradius). */
    private static final float MUZZLE_BALL_FACTOR = 0.55F;
    /** Sichtbarer Strahlradius als Anteil des Treffer-Radius der Power. */
    private static final double VISUAL_RADIUS_FACTOR = 0.75D;
    /** In der Ego-Ansicht des Schuetzen wird der Strahl duenner, damit er nicht das ganze Bild fuellt. */
    private static final double FIRST_PERSON_RADIUS_FACTOR = 0.5D;
    /** Ticks am Ende des Strahls, in denen er ausblendet. */
    private static final int FADE_TICKS = 4;
    private static final int SEGMENTS = 12;
    /** Textur-Wiederholung pro Block entlang des Strahls und Scrollgeschwindigkeit (Wiederholungen pro Tick). */
    private static final float U_REPEAT_PER_BLOCK = 0.35F;
    private static final float U_SCROLL_PER_TICK = -0.9F;
    /** Weiter entfernte Spieler werden nicht gezeichnet (Performance). */
    private static final double RENDER_RANGE_SQR = 96.0D * 96.0D;

    /** Roehren von aussen nach innen: Radius-Faktor, R, G, B, Alpha. */
    private static final float[][] TUBES = {
            {1.00F, 0.25F, 0.55F, 1.00F, 0.28F},
            {0.68F, 0.45F, 0.80F, 1.00F, 0.55F},
            {0.38F, 0.85F, 0.95F, 1.00F, 0.90F},
            {0.20F, 1.00F, 1.00F, 1.00F, 1.00F},
    };

    private KamehamehaRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (ClientKamehamehaState.entries().isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        float pt = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z); // ab hier gelten Weltkoordinaten

        boolean any = false;
        for (Map.Entry<UUID, ClientKamehamehaState.Anim> entry : ClientKamehamehaState.entries()) {
            Player player = level.getPlayerByUUID(entry.getKey());
            if (player == null || !player.isAlive() || player.isSpectator() || player.isInvisible()) {
                continue;
            }
            if (player.distanceToSqr(cam) > RENDER_RANGE_SQR) {
                continue;
            }
            ClientKamehamehaState.Anim anim = entry.getValue();
            boolean ownFirstPerson = firstPerson && player == mc.player;
            if (anim.firing) {
                renderBeam(poseStack, buffers, level, player, anim, pt, ownFirstPerson);
            } else {
                renderCharge(poseStack, buffers, player, anim, pt);
            }
            any = true;
        }

        poseStack.popPose();
        if (any) {
            // Nur unsere Render-Typen abschliessen, damit nichts anderes vorzeitig gezeichnet wird
            buffers.endBatch(RenderType.entityTranslucentEmissive(RasenganRenderer.TEXTURE));
            buffers.endBatch(RenderType.entityTranslucentEmissive(BEAM_TEXTURE));
        }
    }

    // ------------------------------------------------------------ Aufladen: Kugel vor der Huefte

    private static void renderCharge(PoseStack poseStack, MultiBufferSource buffers, Player player,
                                     ClientKamehamehaState.Anim anim, float pt) {
        float age = anim.age + pt;
        float progress = Mth.clamp(age / KamehamehaPower.FULL_CHARGE_TICKS, 0.0F, 1.0F);
        float fade = Mth.clamp(age / 6.0F, 0.0F, 1.0F); // sanft einblenden
        Vec3 c = KamehamehaPower.chargeCenter(player.getPosition(pt), player.getViewVector(pt), player.isCrouching());
        float radius = Mth.lerp(progress, BALL_RADIUS_START, BALL_RADIUS_FULL);

        poseStack.pushPose();
        poseStack.translate(c.x, c.y, c.z);
        RasenganRenderer.render(poseStack, buffers, radius, age * 34.0F, age, fade);
        poseStack.popPose();
    }

    // ------------------------------------------------------------ Strahl

    private static void renderBeam(PoseStack poseStack, MultiBufferSource buffers, ClientLevel level, Player player,
                                   ClientKamehamehaState.Anim anim, float pt, boolean ownFirstPerson) {
        float f = anim.frac;
        int beamTicks = KamehamehaPower.beamTicksFor(f);
        float fireAge = anim.fireAge + pt;
        float remaining = beamTicks - fireAge;
        float alpha = Mth.clamp(remaining / FADE_TICKS, 0.0F, 1.0F);
        if (alpha <= 0.01F) {
            return;
        }

        Vec3 look = player.getViewVector(pt);
        Vec3 origin = KamehamehaPower.muzzle(player.getEyePosition(pt), look);

        // Laenge: waechst schnell auf die Reichweite, endet an der ersten Wand (gleicher Raycast wie der Server)
        double reach = KamehamehaPower.rangeFor(f)
                * Math.min(1.0D, (fireAge + 1.0D) / KamehamehaPower.BEAM_GROW_TICKS);
        Vec3 target = origin.add(look.scale(reach));
        var hit = level.clip(new ClipContext(origin, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean hitBlock = hit.getType() != HitResult.Type.MISS;
        double length = hitBlock ? hit.getLocation().distanceTo(origin) : reach;
        if (length < 0.05D) {
            return;
        }

        double radius = KamehamehaPower.radiusFor(f) * VISUAL_RADIUS_FACTOR * (ownFirstPerson ? FIRST_PERSON_RADIUS_FACTOR : 1.0D);
        float time = player.tickCount + pt;
        float uScroll = time * U_SCROLL_PER_TICK;
        // leichtes Pulsieren der Dicke
        radius *= 1.0D + 0.05D * Mth.sin(time * 1.7F);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEXTURE));
        PoseStack.Pose last = poseStack.last();
        Matrix4f matrix = last.pose();
        Matrix3f normal = last.normal();
        for (float[] tube : TUBES) {
            tube(vc, matrix, normal, origin, look, length, radius * tube[0],
                    tube[1], tube[2], tube[3], tube[4] * alpha, uScroll * (1.0F + (1.0F - tube[0]) * 0.5F));
        }

        // Kugel an der Muendung und Einschlag-Leuchten an der Wand (RasenganRenderer, gleiche Textur/Technik)
        float spin = time * 40.0F;
        poseStack.pushPose();
        poseStack.translate(origin.x, origin.y, origin.z);
        RasenganRenderer.render(poseStack, buffers, (float) (radius * MUZZLE_BALL_FACTOR * 1.6D), spin, time, alpha);
        poseStack.popPose();
        if (hitBlock) {
            Vec3 p = hit.getLocation().subtract(look.scale(0.2D));
            poseStack.pushPose();
            poseStack.translate(p.x, p.y, p.z);
            RasenganRenderer.render(poseStack, buffers, (float) (radius * 0.9D), -spin, time, alpha);
            poseStack.popPose();
        }
    }

    /**
     * Eine Roehre von {@code start} in Richtung {@code dir} (Einheitsvektor). Alle Koordinaten sind Weltkoordinaten relativ
     * zur Kamera (die Kamera-Verschiebung steckt schon im PoseStack).
     */
    private static void tube(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, Vec3 start, Vec3 dir, double length,
                             double radius, float r, float g, float b, float a, float uOffset) {
        // Zwei Achsen senkrecht zur Strahlrichtung
        Vec3 helper = Math.abs(dir.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 ax = dir.cross(helper).normalize();
        Vec3 ay = dir.cross(ax).normalize();
        Vec3 endPoint = start.add(dir.scale(length));
        float u0 = uOffset;
        float u1 = uOffset + (float) length * U_REPEAT_PER_BLOCK;

        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = 2.0D * Math.PI * i / SEGMENTS;
            double a1 = 2.0D * Math.PI * (i + 1) / SEGMENTS;
            Vec3 d0 = ax.scale(Math.cos(a0)).add(ay.scale(Math.sin(a0)));
            Vec3 d1 = ax.scale(Math.cos(a1)).add(ay.scale(Math.sin(a1)));
            float v0 = i / (float) SEGMENTS;
            float v1 = (i + 1) / (float) SEGMENTS;
            Vec3 s0 = start.add(d0.scale(radius));
            Vec3 s1 = start.add(d1.scale(radius));
            Vec3 e0 = endPoint.add(d0.scale(radius));
            Vec3 e1 = endPoint.add(d1.scale(radius));
            vertex(vc, matrix, normal, s0, d0, r, g, b, a, u0, v0);
            vertex(vc, matrix, normal, e0, d0, r, g, b, a, u1, v0);
            vertex(vc, matrix, normal, e1, d1, r, g, b, a, u1, v1);
            vertex(vc, matrix, normal, s1, d1, r, g, b, a, u0, v1);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, Matrix3f normal, Vec3 p, Vec3 n,
                               float r, float g, float b, float a, float u, float v) {
        vc.vertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(normal, (float) n.x, (float) n.y, (float) n.z)
                .endVertex();
    }
}
