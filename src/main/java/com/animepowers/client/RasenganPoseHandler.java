package com.animepowers.client;

import com.animepowers.AnimePowers;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Arm-Pose fuer das Rasengan (alle Spieler, auch im Multiplayer): Solange die Kugel aktiv ist, haelt der Spieler den
 * rechten Arm angehoben nach vorn, die Hand vor dem Koerper.
 *
 * Methode: RenderPlayerEvent.Pre wird NACH PlayerRenderer.setModelProperties und VOR dem Berechnen der Modellwinkel
 * ausgeloest. Dort setzen wir model.rightArmPose auf die Vanilla-Pose BRUSH (Arm vorn angehoben); Vanilla berechnet
 * daraus den Arm. Der normale Schlag-Schwung (attackTime) wird von Vanilla ohnehin auf die Pose aufaddiert, der Arm
 * schwingt also beim Schlagen normal. In RenderPlayerEvent.Post wird die urspruengliche Pose zurueckgesetzt.
 * Es werden nur oeffentliche API-Felder benutzt (kein Reflection, kein Mixin).
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class RasenganPoseHandler {
    /** Vanilla-Pose fuer den angehobenen Arm. Alternativen: ITEM (nur leicht angehoben), SPYGLASS (hoch zum Gesicht). */
    private static final HumanoidModel.ArmPose RAISED_POSE = HumanoidModel.ArmPose.BRUSH;

    private static PlayerModel<AbstractClientPlayer> changedModel;
    private static HumanoidModel.ArmPose savedPose;

    private RasenganPoseHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        if (event.isCanceled()) {
            return;
        }
        if (changedModel != null) { // Sicherheitsnetz, falls ein Post-Event ausgeblieben ist
            restore();
        }
        Player player = event.getEntity();
        ClientRasenganState.Anim anim = ClientRasenganState.get(player.getUUID());
        if (anim == null || (!anim.active && anim.grow <= 0.01F)) {
            return;
        }
        // In diesen Zustaenden gilt Vanilla (Schwimmen, Elytra, Schlafen, Item benutzen, Riptide, tot)
        if (player.isSwimming() || player.isFallFlying() || player.isSleeping() || player.isUsingItem()
                || player.isAutoSpinAttack() || !player.isAlive()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        HumanoidModel.ArmPose current = model.rightArmPose;
        // Nur leere Hand oder normales Item in der rechten Hand ueberschreiben; Spezialposen (Bogen, Armbrust, ...) bleiben
        if (current != HumanoidModel.ArmPose.EMPTY && current != HumanoidModel.ArmPose.ITEM) {
            return;
        }
        changedModel = model;
        savedPose = current;
        model.rightArmPose = RAISED_POSE;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        if (changedModel != null) {
            restore();
        }
    }

    private static void restore() {
        changedModel.rightArmPose = savedPose;
        changedModel = null;
        savedPose = null;
    }
}
