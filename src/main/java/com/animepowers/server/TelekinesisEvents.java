package com.animepowers.server;

import com.animepowers.AnimePowers;
import com.animepowers.power.TelekinesisPower;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-Events fuer Telekinesis: das gehaltene Ziel jeden Tick nachfuehren, Wuerfe beenden und alles sauber
 * freigeben (Logout, Tod, Serverstopp, Neuladen nach einem Absturz).
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID)
public final class TelekinesisEvents {
    private TelekinesisEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            TelekinesisPower.tickPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            TelekinesisPower.tickFlights();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TelekinesisPower.releaseFor(player);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TelekinesisPower.releaseFor(player);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        TelekinesisPower.releaseAll();
    }

    /** Ein Ziel wird aus dem Speicher geladen: war es beim Speichern noch "gehalten" (Absturz), wieder normal machen. */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk()) {
            TelekinesisPower.restoreAfterLoad(event.getEntity());
        }
    }
}
