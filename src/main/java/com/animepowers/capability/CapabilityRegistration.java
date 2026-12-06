package com.animepowers.capability;

import com.animepowers.AnimePowers;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Mod-Event-Bus: meldet die Capability-Klasse bei Forge an. */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CapabilityRegistration {
    private CapabilityRegistration() {
    }

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(PlayerPowerData.class);
    }
}
