package com.animepowers.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client-Register fuer die Optik von Toggle-Powers. Eine Power, die etwas Sichtbares an Spielern zeigt
 * (Fluegel, Aura, ...), meldet hier einen Handler an (siehe ClientSetup). Der Server sagt nur "Power X ist bei
 * Spieler Y an/aus", der Handler startet die passende Animation.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientPowerVisuals {
    @FunctionalInterface
    public interface Visual {
        void setActive(UUID player, boolean active);
    }

    private static final Map<ResourceLocation, Visual> VISUALS = new HashMap<>();

    private ClientPowerVisuals() {
    }

    public static void register(ResourceLocation powerId, Visual visual) {
        VISUALS.put(powerId, visual);
    }

    public static Visual get(ResourceLocation powerId) {
        return VISUALS.get(powerId);
    }
}
