package com.animepowers;

import com.animepowers.network.ModNetwork;
import com.animepowers.power.ModPowers;
import net.minecraftforge.fml.common.Mod;

/**
 * Hauptklasse der Mod "Anime Powers".
 * Aktuell enthalten: Power-System, Power Wheel und die Powers Fire Wings, Rasengan, Telekinesis und Kamehameha
 * (Kamehameha: Stand siehe KAMEHAMEHA_HANDOFF.md).
 */
@Mod(AnimePowers.MOD_ID)
public class AnimePowers {
    public static final String MOD_ID = "animepowers";

    public AnimePowers() {
        // Powers registrieren (laeuft auf Client und Server, gleiche Reihenfolge)
        ModPowers.register();
        // Netzwerkkanal und Pakete registrieren (laeuft auf Client und Server)
        ModNetwork.register();
    }
}
