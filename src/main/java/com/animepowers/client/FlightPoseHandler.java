package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Flug-Haltung fuer Fire Wings (alle Spieler, auch im Multiplayer):
 * <ul>
 *   <li>Koerperneigung: Der ganze Spieler neigt sich um die Huefte nach vorn (Superhelden-Flug), der Kopf wird
 *       gegengedreht. Die Fluegel haengen am Koerper und kippen mit.</li>
 *   <li>Keine Lauf-Animation: Solange der Spieler in der Luft fliegt, wird die Lauf-Animation
 *       (walkAnimation = limbSwing/limbSwingAmount) NUR waehrend des Render-Aufrufs auf 0 gesetzt. Vanilla
 *       berechnet Arme und Beine dann in Ruhestellung: Beine gestreckt und zusammen, Arme locker am Koerper
 *       (relativ zum geneigten Koerper also nach hinten) mit dem normalen sanften Vanilla-Armwippen.</li>
 *   <li>Schweben: Der Koerper wippt leicht auf und ab (nur Optik, kein Einfluss auf Position oder Hitbox).</li>
 * </ul>
 * Alles wird in RenderPlayerEvent.Pre gesetzt und in RenderPlayerEvent.Post exakt zurueckgesetzt.
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class FlightPoseHandler {
    /** Drehpunkt (Huefte) in Bloecken ueber den Fuessen. */
    private static final float PIVOT_Y = 0.9F;
    /** Schwebe-Wippen: Hub in Bloecken und Geschwindigkeit (Bogenmass pro Tick). */
    private static final float HOVER_AMPLITUDE = 0.035F;
    private static final float HOVER_SPEED = 0.11F;

    // Pre und Post laufen pro Spieler direkt nacheinander, daher reichen statische Zwischenspeicher.
    private static Player activePlayer;
    private static boolean pushed;
    private static boolean headCompensated;
    private static float savedXRot;
    private static float savedXRotO;
    private static WalkAnimationState frozenWalk;
    private static float savedSpeedOld;
    private static float savedSpeed;

    private FlightPoseHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        if (event.isCanceled()) {
            return; // dann gibt es kein Post-Event, wir duerfen nichts veraendern
        }
        // Sicherheitsnetz: falls ein Post-Event einmal ausgeblieben ist, den Spielerzustand wiederherstellen
        if (activePlayer != null) {
            restoreEntityState();
        }

        Player player = event.getEntity();
        ClientWingsState.Anim anim = ClientWingsState.get(player.getUUID());
        if (anim == null) {
            return;
        }
        float partial = event.getPartialTick();
        float tilt = Mth.lerp(partial, anim.tiltO, anim.tilt);
        boolean doTilt = tilt >= 0.5F;
        boolean flying = ClientWingsState.isFlyingPose(player, anim);
        if (!doTilt && !flying) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        pushed = true;
        activePlayer = player;

        if (flying) {
            // sanftes Schweben (ganzer Koerper, Welt-y)
            float flight = Mth.lerp(partial, anim.flightO, anim.flight);
            poseStack.translate(0.0F, Mth.sin((player.tickCount + partial) * HOVER_SPEED) * HOVER_AMPLITUDE * flight, 0.0F);

            // Lauf-Animation neutralisieren: speed (limbSwingAmount) = 0 => Arme/Beine in Ruhestellung
            WalkAnimationState walk = player.walkAnimation;
            savedSpeedOld = walk.speed(0.0F);
            savedSpeed = walk.speed();
            walk.setSpeed(0.0F);
            walk.update(0.0F, 1.0F); // speedOld = 0, speed = 0, position unveraendert (+0)
            frozenWalk = walk;
        }

        if (doTilt) {
            // Drehung um die Querachse des Spielers: erst in den Koerper-Frame drehen, kippen, zurueckdrehen
            float yaw = 180.0F - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
            poseStack.translate(0.0F, PIVOT_Y, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-tilt));
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
            poseStack.translate(0.0F, -PIVOT_Y, 0.0F);

            // Kopfneigung kompensieren (nur waehrend dieses Render-Aufrufs)
            savedXRot = player.getXRot();
            savedXRotO = player.xRotO;
            player.setXRot(savedXRot - tilt);
            player.xRotO = savedXRotO - tilt;
            headCompensated = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        if (activePlayer == null || activePlayer != event.getEntity()) {
            return;
        }
        restoreEntityState();
        if (pushed) {
            pushed = false;
            event.getPoseStack().popPose();
        }
    }

    /** Setzt Kopfneigung und Lauf-Animation des Spielers exakt auf die Vanilla-Werte zurueck. */
    private static void restoreEntityState() {
        if (headCompensated && activePlayer != null) {
            activePlayer.setXRot(savedXRot);
            activePlayer.xRotO = savedXRotO;
        }
        headCompensated = false;

        if (frozenWalk != null) {
            // Zustand war (speedOld = s0, speed = s1, position = P), jetzt (0, 0, P). Zurueck ohne Positionsdrift:
            frozenWalk.update(-savedSpeed, 1.0F); // speed = -s1, position = P - s1
            frozenWalk.setSpeed(savedSpeedOld);   // speed = s0
            frozenWalk.update(savedSpeed, 1.0F);  // speedOld = s0, speed = s1, position = P
            frozenWalk = null;
        }
        activePlayer = null;
    }
}
