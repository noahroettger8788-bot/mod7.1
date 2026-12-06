package com.animepowers.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Render-Layer, der die Rasengan-Kugel an die rechte Hand jedes Spielers haengt, der sie aktiv hat
 * (auch fremde Spieler im Multiplayer; die eigene Hand in der Ego-Ansicht macht RasenganFirstPerson).
 * Die Kugel haengt am Arm-Modellteil und folgt daher jeder Armbewegung (angehobene Haltung, Schlagen, Laufen).
 * Die angehobene Haltung des Arms setzt RasenganPoseHandler.
 */
@OnlyIn(Dist.CLIENT)
public class RasenganLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    // ------------------------------------------------------------ Einstellbare Werte (Arm-Modellraum, Bloecke)
    // Ursprung nach translateToHand = Schulter-Gelenk des rechten Arms; +y = den Arm entlang nach unten zur Hand,
    // +x = zur Koerpermitte (Handflaeche), -z = nach vorn. Die Hand endet 10/16 = 0.625 unter dem Gelenk.
    /** Mitte der Hand in x: Steve-Arm (4 Pixel breit) -1/16, Alex-Arm (3 Pixel breit) -0.5/16. */
    private static final float HAND_CENTER_X_STEVE = -0.0625F;
    private static final float HAND_CENTER_X_ALEX = -0.03125F;
    /** Versatz zur Handflaeche (Koerpermitte), damit die Kugel in der Handhoehlung liegt statt neben dem Arm. */
    private static final float PALM_SHIFT = 0.07F;
    /** Hoehe entlang des Arms: leicht ueber der Handspitze, damit die Kugel "in" der Hand sitzt (nicht darunter). */
    private static final float HAND_Y = 0.66F;
    /** Leicht nach vorn/oben aus der Handflaeche heraus. */
    private static final float HAND_Z = -0.02F;

    private final boolean slimArms;

    public RasenganLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
                         boolean slimArms) {
        super(parent);
        this.slimArms = slimArms;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (player.isInvisible() || player.isSpectator()) {
            return;
        }
        ClientRasenganState.Anim anim = ClientRasenganState.get(player.getUUID());
        if (anim == null) {
            return;
        }
        float grow = Mth.lerp(partialTick, anim.growO, anim.grow);
        if (grow <= 0.01F) {
            return;
        }
        float spin = Mth.lerp(partialTick, anim.spinO, anim.spin);
        float eased = 1.0F - (1.0F - grow) * (1.0F - grow);

        poseStack.pushPose();
        // Ursprung = Schulter-Gelenk des rechten Arms (inkl. Armdrehung, auch der angehobenen Haltung)
        this.getParentModel().translateToHand(HumanoidArm.RIGHT, poseStack);
        float x = (this.slimArms ? HAND_CENTER_X_ALEX : HAND_CENTER_X_STEVE) + PALM_SHIFT;
        poseStack.translate(x, HAND_Y, HAND_Z);
        RasenganRenderer.render(poseStack, buffer, RasenganRenderer.RADIUS_WORLD * eased, spin, ageInTicks, grow);
        poseStack.popPose();
    }
}
