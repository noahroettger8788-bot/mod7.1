package com.animepowers.capability;

import com.animepowers.AnimePowers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge-Event-Bus: Capability an Spieler haengen und beim Respawn/Klonen uebernehmen. */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID)
public final class CapabilityEvents {
    private static final ResourceLocation KEY = new ResourceLocation(AnimePowers.MOD_ID, "player_powers");

    private CapabilityEvents() {
    }

    @SubscribeEvent
    public static void onAttach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            PlayerPowerDataProvider provider = new PlayerPowerDataProvider();
            event.addCapability(KEY, provider);
            event.addListener(provider::invalidate);
        }
    }

    /** Tod und Rueckkehr aus dem End erzeugen einen neuen Spieler: die gewaehlte Power wird uebernommen. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        // Beim Tod sind die Capabilities des alten Spielers schon invalidiert: kurz wiederbeleben
        original.reviveCaps();
        try {
            PlayerPowerData oldData = PlayerPowerData.get(original);
            PlayerPowerData newData = PlayerPowerData.get(event.getEntity());
            if (oldData != null && newData != null) {
                newData.copyFrom(oldData);
            }
        } finally {
            original.invalidateCaps();
        }
    }
}
