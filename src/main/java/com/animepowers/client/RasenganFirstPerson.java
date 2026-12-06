package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Ego-Ansicht: Der RenderLayer zeichnet den eigenen Spieler nicht in der 1st Person, daher wird die Kugel hier
 * zusaetzlich gezeichnet. Sie sitzt am Ende der eigenen rechten Hand: Es wird dieselbe Transformation benutzt, mit
 * der Vanilla den leeren Arm in der Ego-Ansicht platziert (inkl. Schlag-Schwung und Heben/Senken), danach geht es
 * im Arm-Modellraum zur Handspitze. Die Kugel geht daher beim Schlagen mit der Hand mit. Der Arm selbst wird nicht
 * ersetzt oder abgebrochen.
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class RasenganFirstPerson {
    // ------------------------------------------------------------ Einstellbare Werte (Arm-Modellraum, Bloecke)
    /** Mitte der Hand: Arm-Gelenk liegt bei x = -5/16, die Hand ist 4/16 breit, ihre Mitte 1/16 weiter aussen. */
    private static final float HAND_X = -0.375F;
    /** Handspitze: Gelenk bei y = 2/16, Arm 12/16 lang. Plus kleiner Versatz, damit die Kugel "in" der Hand sitzt. */
    private static final float HAND_Y = 0.125F + 0.75F + 0.03F;
    private static final float HAND_Z = 0.0F;

    private RasenganFirstPerson() {
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator() || player.isInvisible()) {
            return;
        }
        // Das Rasengan sitzt in der RECHTEN Hand: bei Rechtshaendern ist das die Haupthand, bei Linkshaendern die Nebenhand
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        if (arm != HumanoidArm.RIGHT) {
            return;
        }
        ClientRasenganState.Anim anim = ClientRasenganState.get(player.getUUID());
        if (anim == null) {
            return;
        }
        float partial = event.getPartialTick();
        float grow = Mth.lerp(partial, anim.growO, anim.grow);
        if (grow <= 0.01F) {
            return;
        }
        float spin = Mth.lerp(partial, anim.spinO, anim.spin);
        float eased = 1.0F - (1.0F - grow) * (1.0F - grow);

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        applyVanillaRightArmTransform(poseStack, event.getSwingProgress(), event.getEquipProgress());
        poseStack.translate(HAND_X, HAND_Y, HAND_Z);
        RasenganRenderer.render(poseStack, event.getMultiBufferSource(),
                RasenganRenderer.RADIUS_FIRST_PERSON * eased, spin, player.tickCount + partial, grow);
        poseStack.popPose();
    }

    /**
     * Gleiche Transformation wie ItemInHandRenderer.renderPlayerArm fuer den rechten Arm. Danach liegt der Ursprung
     * im Modellraum des Arms (Bloecke, +y zeigt den Arm entlang nach unten zur Hand).
     */
    private static void applyVanillaRightArmTransform(PoseStack poseStack, float swing, float equip) {
        float root = Mth.sqrt(swing);
        float f2 = -0.3F * Mth.sin(root * (float) Math.PI);
        float f3 = 0.4F * Mth.sin(root * ((float) Math.PI * 2.0F));
        float f4 = -0.4F * Mth.sin(swing * (float) Math.PI);
        poseStack.translate(f2 + 0.64000005F, f3 - 0.6F + equip * -0.6F, f4 - 0.71999997F);
        poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
        float f5 = Mth.sin(swing * swing * (float) Math.PI);
        float f6 = Mth.sin(root * (float) Math.PI);
        poseStack.mulPose(Axis.YP.rotationDegrees(f6 * 70.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(f5 * -20.0F));
        poseStack.translate(-1.0F, 3.6F, 3.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(120.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(-135.0F));
        poseStack.translate(5.6F, 0.0F, 0.0F);
    }
}
