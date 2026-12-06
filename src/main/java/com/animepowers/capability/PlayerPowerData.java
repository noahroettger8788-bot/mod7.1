package com.animepowers.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;

/**
 * Dauerhaft gespeicherte Power-Daten eines Spielers (Forge-Capability, wird mit dem Spieler in NBT gespeichert).
 * Aktuell nur: welche Power ist gewaehlt. Fluechtiger Zustand (aktiv, Cooldown) liegt im PowerManager.
 */
public final class PlayerPowerData {
    public static final Capability<PlayerPowerData> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {
    });

    private static final String TAG_SELECTED = "Selected";

    /** null = keine Power gewaehlt. */
    private ResourceLocation selected;

    /** Liefert die Daten des Spielers oder null, falls die Capability nicht verfuegbar ist. */
    public static PlayerPowerData get(Player player) {
        return player.getCapability(CAPABILITY).orElse(null);
    }

    public ResourceLocation getSelected() {
        return selected;
    }

    public void setSelected(ResourceLocation id) {
        this.selected = id;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (selected != null) {
            tag.putString(TAG_SELECTED, selected.toString());
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        selected = tag.contains(TAG_SELECTED, Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString(TAG_SELECTED))
                : null;
    }

    public void copyFrom(PlayerPowerData other) {
        this.selected = other.selected;
    }
}
