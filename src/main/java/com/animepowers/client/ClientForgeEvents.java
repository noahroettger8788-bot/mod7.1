package com.animepowers.client;

import com.animepowers.AnimePowers;
import com.animepowers.network.ActivatePowerPacket;
import com.animepowers.network.ModNetwork;
import com.animepowers.network.PowerReleasePacket;
import com.animepowers.network.TelekinesisReleasePacket;
import com.animepowers.power.ModPowers;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-Events auf dem Forge-Event-Bus: Tastendruck, Animations-Tick, Aufraeumen. */
@Mod.EventBusSubscriber(modid = AnimePowers.MOD_ID, value = Dist.CLIENT)
public final class ClientForgeEvents {
    /** true, solange eine mit Telekinesis begonnene G-Taste noch nicht losgelassen gemeldet wurde. */
    private static boolean telekinesisKeyDown;
    /** true, solange eine mit Kamehameha begonnene G-Taste noch nicht losgelassen gemeldet wurde (Halten = Aufladen). */
    private static boolean kamehamehaKeyDown;

    private ClientForgeEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();

        // Aktivierungstaste: der Server entscheidet anhand der bei ihm gespeicherten Auswahl
        while (ClientSetup.ACTIVATE_POWER_KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                // Kamehameha: Die Tasten-Wiederholung des Betriebssystems (nach ca. 0,5 s) loest weitere "Klicks" aus.
                // Jeder davon wuerde die aktive Power per Toggle wieder abbrechen. Solange die Taste seit dem letzten
                // gemeldeten Druck nicht losgelassen wurde, werden solche Wiederholungen ignoriert.
                if (kamehamehaKeyDown) {
                    continue;
                }
                ModNetwork.CHANNEL.sendToServer(new ActivatePowerPacket());
                // Telekinesis unterscheidet kurzes Tippen (loslassen) und Halten (schleudern): dafuer das Loslassen melden
                if (ModPowers.TELEKINESIS_ID.equals(ClientPowerState.getSelectedId())) {
                    telekinesisKeyDown = true;
                }
                // Kamehameha: G halten = aufladen, loslassen = abfeuern (der Server entscheidet, ob es zaehlt)
                if (ModPowers.KAMEHAMEHA_ID.equals(ClientPowerState.getSelectedId())) {
                    kamehamehaKeyDown = true;
                }
            }
        }
        if (telekinesisKeyDown && !ClientSetup.ACTIVATE_POWER_KEY.isDown()) {
            telekinesisKeyDown = false;
            if (mc.player != null) {
                ModNetwork.CHANNEL.sendToServer(new TelekinesisReleasePacket());
            }
        }

        if (kamehamehaKeyDown && !ClientSetup.ACTIVATE_POWER_KEY.isDown()) {
            kamehamehaKeyDown = false;
            if (mc.player != null) {
                ModNetwork.CHANNEL.sendToServer(new PowerReleasePacket());
            }
        }

        // Power Wheel oeffnen
        while (ClientSetup.POWER_WHEEL_KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                mc.setScreen(new PowerWheelScreen());
            }
        }

        if (!mc.isPaused()) {
            ClientPowerState.tick();
            ClientWingsState.tick(mc);
            ClientRasenganState.tick(mc);
            ClientKamehamehaState.tick(mc);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientWingsState.clear();
        ClientRasenganState.clear();
        ClientKamehamehaState.clear();
        telekinesisKeyDown = false;
        kamehamehaKeyDown = false;
        ClientPowerState.clear();
    }
}
