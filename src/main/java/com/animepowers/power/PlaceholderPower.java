package com.animepowers.power;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Gesperrter Platzhalter-Slot im Power Wheel (zum Testen des Layouts). Nicht waehlbar, nicht spielbar. */
public final class PlaceholderPower extends Power {
    public PlaceholderPower(int index) {
        super("locked_" + index, 0, false, 0x6E6E7C);
    }

    @Override
    public Component getName() {
        return Component.translatable("power.animepowers.locked");
    }

    @Override
    public ResourceLocation getIcon() {
        return new ResourceLocation(getId().getNamespace(), "textures/gui/power/locked.png");
    }

    @Override
    public boolean isPlayable() {
        return false;
    }

    @Override
    public void onActivate(ServerPlayer player) {
        // absichtlich leer: Platzhalter tun nichts
    }
}
