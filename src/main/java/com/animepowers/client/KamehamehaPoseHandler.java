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
 * Arm-Pose fuer das Kamehameha (alle Spieler, auch im Multiplayer), je nach Phase:
 * <ul>
 *   <li>AUFLADEN: beide Arme {@code BRUSH} (leicht nach vorn angehoben, Haende vor der Huefte; dort sitzt die Energiekugel).</li>
 *   <li>STRAHL: beide Arme {@code CROSSBOW_HOLD} (beidhaendig nach vorn in Blickrichtung/Kopfneigung).</li>
 * </ul>
 * Gleiche Methode wie RasenganPoseHandler: In RenderPlayerEvent.Pre werden die Vanilla-Posen gesetzt, in Post
 * zurueckgesetzt. Nur oeffentliche API, kein Reflection, kein Mixin. Das sind Vanilla-Posen und KEINE eigenen Winkel
 * (siehe KAMEHAMEHA_HANDOFF.md: eigene Winkel braeuchten Mixin/Access Transformer o.ae.).
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class KamehamehaPoseHandler {
    private static final HumanoidModel.ArmPose CHARGE_POSE = HumanoidModel.ArmPose.BRUSH;
    private static final HumanoidModel.ArmPose BEAM_POSE = HumanoidModel.ArmPose.CROSSBOW_HOLD;

    private static PlayerModel<AbstractClientPlayer> changedModel;
    private static HumanoidModel.ArmPose savedRight;
    private static HumanoidModel.ArmPose savedLeft;

    private KamehamehaPoseHandler() {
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
        ClientKamehamehaState.Anim anim = ClientKamehamehaState.get(player.getUUID());
        if (anim == null) {
            return;
        }
        if (player.isSwimming() || player.isFallFlying() || player.isSleeping() || player.isUsingItem()
                || player.isAutoSpinAttack() || !player.isAlive()) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
        HumanoidModel.ArmPose right = model.rightArmPose;
        HumanoidModel.ArmPose left = model.leftArmPose;
        // Nur leere Haende oder normale Items ueberschreiben; Spezialposen (Bogen, Armbrust, ...) bleiben
        if ((right != HumanoidModel.ArmPose.EMPTY && right != HumanoidModel.ArmPose.ITEM)
                || (left != HumanoidModel.ArmPose.EMPTY && left != HumanoidModel.ArmPose.ITEM)) {
            return;
        }
        changedModel = model;
        savedRight = right;
        savedLeft = left;
        HumanoidModel.ArmPose pose = anim.firing ? BEAM_POSE : CHARGE_POSE;
        model.rightArmPose = pose;
        model.leftArmPose = pose;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        if (changedModel != null) {
            restore();
        }
    }

    private static void restore() {
        changedModel.rightArmPose = savedRight;
        changedModel.leftArmPose = savedLeft;
        changedModel = null;
        savedRight = null;
        savedLeft = null;
    }
}
