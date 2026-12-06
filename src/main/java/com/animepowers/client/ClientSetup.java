package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.animepowers.power.ModPowers;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/** Client-Registrierungen auf dem Mod-Event-Bus: Tasten, HUD, Render-Layer und Power-Optik. */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    /** Aktiviert bzw. deaktiviert die gewaehlte Power. Standardtaste G, frei aenderbar. */
    public static final KeyMapping ACTIVATE_POWER_KEY = new KeyMapping(
            "key.animepowers.activate_power",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "key.categories.animepowers");

    /** Power Wheel oeffnen (halten, loslassen waehlt). Standardtaste R, frei aenderbar. */
    public static final KeyMapping POWER_WHEEL_KEY = new KeyMapping(
            "key.animepowers.power_wheel",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.animepowers");

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(ACTIVATE_POWER_KEY);
        event.register(POWER_WHEEL_KEY);
    }

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("power_hud", new PowerHud());
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // Optik der Powers anmelden: eine Zeile pro Power mit sichtbarem Effekt
        event.enqueueWork(() -> {
            ClientPowerVisuals.register(ModPowers.FIRE_WINGS_ID, ClientWingsState::setActive);
            ClientPowerVisuals.register(ModPowers.RASENGAN_ID, ClientRasenganState::setActive);
            ClientPowerVisuals.register(ModPowers.KAMEHAMEHA_ID, ClientKamehamehaState::setActive);
        });
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new FireWingsLayer(renderer));
                renderer.addLayer(new RasenganLayer(renderer, "slim".equals(skin)));
            }
        }
    }
}
