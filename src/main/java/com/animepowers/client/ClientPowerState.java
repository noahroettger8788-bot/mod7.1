package com.animepowers.client;

import com.animepowers.power.Power;
import com.animepowers.power.PowerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Clientseitiger Spiegel des Power-Zustands (nur zur Anzeige, der Server entscheidet):
 * gewaehlte Power und Cooldown des eigenen Spielers, aktive Power aller sichtbaren Spieler.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientPowerState {
    private static ResourceLocation selected;
    private static long cooldownEnd;
    /** Eigener Tick-Zaehler (steht im Pausenmenue still, wie der Server im Einzelspieler). */
    private static long ticks;
    private static final Map<UUID, ResourceLocation> ACTIVE = new HashMap<>();

    private ClientPowerState() {
    }

    /** Vom PowerSyncPacket aufgerufen (Client-Thread). */
    public static void applySync(ResourceLocation selectedId, int cooldownTicks) {
        selected = selectedId;
        cooldownEnd = ticks + Math.max(0, cooldownTicks);
    }

    /** Vom PowerStatePacket aufgerufen (Client-Thread). */
    public static void setActive(UUID player, ResourceLocation powerId, boolean active) {
        if (powerId == null) {
            return;
        }
        if (active) {
            ACTIVE.put(player, powerId);
        } else if (powerId.equals(ACTIVE.get(player))) {
            ACTIVE.remove(player);
        }
        ClientPowerVisuals.Visual visual = ClientPowerVisuals.get(powerId);
        if (visual != null) {
            visual.setActive(player, active);
        }
    }

    /** Einmal pro Client-Tick, nicht waehrend der Pause. */
    public static void tick() {
        ticks++;
    }

    public static void clear() {
        selected = null;
        cooldownEnd = 0;
        ACTIVE.clear();
    }

    /** Die gewaehlte Power oder null (auch null, wenn die ID unbekannt ist). */
    public static Power getSelectedPower() {
        return PowerRegistry.get(selected);
    }

    public static ResourceLocation getSelectedId() {
        return selected;
    }

    /** Verbleibender Cooldown der gewaehlten Power in Ticks. */
    public static int getCooldownRemaining() {
        return (int) Math.max(0L, cooldownEnd - ticks);
    }

    /** Aktive Power des Spielers oder null. */
    public static Power getActivePower(UUID player) {
        return PowerRegistry.get(ACTIVE.get(player));
    }

    public static boolean isLocalPowerActive() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && ACTIVE.containsKey(mc.player.getUUID());
    }
}
