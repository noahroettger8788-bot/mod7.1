package com.animepowers.server;

import com.animepowers.AnimePowers;
import com.animepowers.capability.PlayerPowerData;
import com.animepowers.network.ModNetwork;
import com.animepowers.network.PowerStatePacket;
import com.animepowers.network.PowerSyncPacket;
import com.animepowers.power.DeactivationReason;
import com.animepowers.power.Power;
import com.animepowers.power.PowerRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Zentrale Server-Logik des Power-Systems: Auswahl (validiert), Aktivieren/Deaktivieren, Cooldowns,
 * Fallschaden-Schutz und Synchronisation. Der Client schickt nur Wuensche, entschieden wird hier.
 *
 * Dauerhaft gespeichert ist nur die gewaehlte Power (Capability PlayerPowerData).
 * Aktive Power und Cooldowns sind bewusst fluechtig (wie vorher bei den Fire Wings) und liegen in RUNTIME.
 */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID)
public final class PowerManager {

    private static final Map<UUID, Runtime> RUNTIME = new HashMap<>();

    /** Fluechtiger Zustand eines Spielers. */
    private static final class Runtime {
        Power active;
        /** Spielzeit (getGameTime), zu der die aktive Power gestartet wurde. */
        long activeSince;
        boolean safeLanding;
        final Map<ResourceLocation, Long> cooldownUntil = new HashMap<>();
    }

    private PowerManager() {
    }

    // ------------------------------------------------------------------ Auswahl

    /** Die gewaehlte Power des Spielers oder null. */
    public static Power getSelected(ServerPlayer player) {
        PlayerPowerData data = PlayerPowerData.get(player);
        if (data == null) {
            return null;
        }
        return PowerRegistry.get(data.getSelected());
    }

    /**
     * Client moechte eine Power waehlen. Wird validiert: unbekannte oder nicht spielbare IDs werden abgelehnt,
     * der Client bekommt dann den echten Zustand zurueck. Ist gerade eine andere Power aktiv, wird sie sauber beendet.
     */
    public static void select(ServerPlayer player, ResourceLocation id) {
        Power power = PowerRegistry.get(id);
        if (power == null) {
            sendSync(player);
            return;
        }
        if (!power.isPlayable()) {
            player.displayClientMessage(Component.translatable("message.animepowers.locked"), true);
            sendSync(player);
            return;
        }
        PlayerPowerData data = PlayerPowerData.get(player);
        if (data == null) {
            return;
        }
        if (power.getId().equals(data.getSelected())) {
            sendSync(player);
            return;
        }

        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null && rt.active != null) {
            deactivate(player, rt, DeactivationReason.SWITCH);
        }
        data.setSelected(power.getId());
        sendSync(player);
    }

    // ------------------------------------------------------------------ Aktivieren

    /** Aktivierungstaste: schaltet eine aktive Toggle-Power aus, sonst wird die gewaehlte Power ausgeloest. */
    public static void onActivateKey(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null && rt.active != null) {
            deactivate(player, rt, DeactivationReason.PLAYER);
            return;
        }

        Power power = getSelected(player);
        if (power == null) {
            player.displayClientMessage(Component.translatable("message.animepowers.no_power",
                    Component.keybind("key.animepowers.power_wheel")), true);
            return;
        }
        if (!power.isPlayable()) {
            player.displayClientMessage(Component.translatable("message.animepowers.locked"), true);
            return;
        }

        if (rt == null) {
            rt = new Runtime();
            RUNTIME.put(player.getUUID(), rt);
        }
        long now = player.level().getGameTime();
        Long until = rt.cooldownUntil.get(power.getId());
        if (until != null && now < until) {
            int seconds = (int) Math.ceil((until - now) / 20.0D);
            player.displayClientMessage(
                    Component.translatable("message.animepowers.cooldown", power.getName(), seconds), true);
            return;
        }

        if (power.isToggle()) {
            rt.active = power;
            rt.activeSince = now;
            rt.safeLanding = false;
            power.onActivate(player);
            sendActive(player, power, true);
        } else {
            power.onActivate(player);
            rt.cooldownUntil.put(power.getId(), now + power.getCooldownTicks());
            sendSync(player);
        }
    }

    /**
     * Aktivierungstaste losgelassen (Client -> Server, PowerReleasePacket). Wird an die aktive Power weitergereicht
     * (Hook Power.onActivateKeyReleased); ohne aktive Power passiert nichts.
     */
    public static void onReleaseKey(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null && rt.active != null) {
            rt.active.onActivateKeyReleased(player);
        }
    }

    /**
     * Fuer Powers: beendet die aktive Power des Spielers von innen (z.B. Rasengan nach dem Treffer oder bei Ablauf).
     * Nutzt denselben Weg wie die Taste: Cooldown, onDeactivate und Sync laufen normal. Ohne aktive Power passiert nichts.
     * Darf aus Power-Hooks (onServerTick, onAttackEntity) aufgerufen werden.
     */
    public static void endActive(ServerPlayer player, DeactivationReason reason) {
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null && rt.active != null) {
            deactivate(player, rt, reason);
        }
    }

    /** Die aktuell aktive (Toggle-)Power des Spielers oder null. Nur Server. */
    public static Power getActivePower(ServerPlayer player) {
        Runtime rt = RUNTIME.get(player.getUUID());
        return rt == null ? null : rt.active;
    }

    /** Fuer Powers: wie viele Ticks die aktive Power des Spielers schon laeuft (0, wenn keine aktiv ist). */
    public static long getActiveTicks(ServerPlayer player) {
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt == null || rt.active == null) {
            return 0L;
        }
        return Math.max(0L, player.level().getGameTime() - rt.activeSince);
    }

    private static void deactivate(ServerPlayer player, Runtime rt, DeactivationReason reason) {
        Power power = rt.active;
        if (power == null) {
            return;
        }
        rt.active = null;
        if (!reason.isQuiet()) {
            // VOR onDeactivate abfragen: die Power darf ihren Zustand dort aufraeumen (Standard: fester Cooldown)
            int cooldown = Math.max(0, power.getCooldownTicksFor(player, reason));
            rt.cooldownUntil.put(power.getId(), player.level().getGameTime() + cooldown);
        }
        power.onDeactivate(player, reason);
        sendActive(player, power, false);
        if (!reason.isQuiet()) {
            sendSync(player);
        }
    }

    /** Fuer Powers: Fallschaden bis zur naechsten Landung verhindern (z.B. nach dem Ausschalten in der Luft). */
    public static void setSafeLanding(ServerPlayer player, boolean value) {
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null) {
            rt.safeLanding = value;
        }
    }

    // ------------------------------------------------------------------ Netzwerk

    private static void sendActive(ServerPlayer player, Power power, boolean active) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new PowerStatePacket(player.getUUID(), power.getId(), active));
    }

    /** Schickt dem Spieler die gewaehlte Power und deren Restcooldown. */
    public static void sendSync(ServerPlayer player) {
        Power selected = getSelected(player);
        int remaining = 0;
        if (selected != null) {
            Runtime rt = RUNTIME.get(player.getUUID());
            if (rt != null) {
                Long until = rt.cooldownUntil.get(selected.getId());
                if (until != null) {
                    remaining = (int) Math.max(0L, until - player.level().getGameTime());
                }
            }
        }
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new PowerSyncPacket(selected == null ? null : selected.getId(), remaining));
    }

    // ------------------------------------------------------------------ Events

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt == null) {
            return;
        }

        if (rt.active != null) {
            if (player.isSpectator()) {
                deactivate(player, rt, DeactivationReason.SPECTATOR);
                return;
            }
            rt.active.onServerTick(player);
        } else {
            if (rt.safeLanding && player.onGround()) {
                rt.safeLanding = false;
            }
            // Eintrag nur einmal pro Sekunde aufraeumen, wenn nichts mehr offen ist
            if (!rt.safeLanding && player.tickCount % 20 == 0) {
                long now = player.level().getGameTime();
                rt.cooldownUntil.values().removeIf(until -> now >= until);
                if (rt.cooldownUntil.isEmpty()) {
                    RUNTIME.remove(player.getUUID());
                }
            }
        }
    }

    /**
     * Hook "Spieler greift ein Lebewesen an": Ist eine Power aktiv, darf sie den Angriff uebernehmen.
     * Laeuft nur auf dem Server; Entscheidung und Schaden liegen komplett dort. Uebernimmt die Power den Angriff,
     * wird der Vanilla-Angriff abgebrochen (kein doppelter Schaden).
     */
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        if (player.isSpectator() || target == player) {
            return;
        }
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt == null || rt.active == null) {
            return;
        }
        if (rt.active.onAttackEntity(player, target)) {
            event.setCanceled(true);
        }
    }

    /** Kein Fallschaden mit aktiver Flug-Power und bis zur Landung nach dem Deaktivieren in der Luft. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Runtime rt = RUNTIME.get(player.getUUID());
        if (rt != null && ((rt.active != null && rt.active.preventsFallDamage()) || rt.safeLanding)) {
            event.setCanceled(true);
            rt.safeLanding = false;
        }
    }

    /** LOWEST: wenn ein anderer Mod den Tod verhindert (z.B. Totem), bleibt die Power aktiv. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Runtime rt = RUNTIME.remove(player.getUUID());
            if (rt != null && rt.active != null) {
                Power power = rt.active;
                rt.active = null;
                power.onDeactivate(player, DeactivationReason.DEATH);
                sendActive(player, power, false);
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RUNTIME.remove(player.getUUID());
            // Die Auswahl wurde in PlayerEvent.Clone uebernommen, der Client bekommt sie neu
            sendSync(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Runtime rt = RUNTIME.remove(player.getUUID());
            if (rt != null && rt.active != null) {
                // Flugrechte u.a. zuruecksetzen, bevor der Spieler gespeichert wird
                rt.active.onDeactivate(player, DeactivationReason.LOGOUT);
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        RUNTIME.remove(player.getUUID());
        for (Power power : PowerRegistry.all()) {
            power.onLogin(player);
        }
        sendSync(player);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Runtime rt = RUNTIME.get(player.getUUID());
            if (rt != null && rt.active != null) {
                sendActive(player, rt.active, true);
            }
            sendSync(player);
        }
    }

    /** Ein Spieler sieht einen anderen Spieler neu: Status der aktiven Power mitschicken. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            Runtime rt = RUNTIME.get(target.getUUID());
            if (rt != null && rt.active != null) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                        new PowerStatePacket(target.getUUID(), rt.active.getId(), true));
            }
        }
    }
}
