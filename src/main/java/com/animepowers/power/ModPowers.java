package com.animepowers.power;

import com.animepowers.AnimePowers;
import net.minecraft.resources.ResourceLocation;

/**
 * Hier werden alle Powers registriert. Eine neue Power = eine Zeile in register().
 */
public final class ModPowers {
    public static final ResourceLocation FIRE_WINGS_ID = new ResourceLocation(AnimePowers.MOD_ID, "fire_wings");
    public static final ResourceLocation RASENGAN_ID = new ResourceLocation(AnimePowers.MOD_ID, "rasengan");
    public static final ResourceLocation TELEKINESIS_ID = new ResourceLocation(AnimePowers.MOD_ID, "telekinesis");
    public static final ResourceLocation KAMEHAMEHA_ID = new ResourceLocation(AnimePowers.MOD_ID, "kamehameha");

    /**
     * Anzahl gesperrter Platzhalter-Segmente im Power Wheel (nur zum Testen des Layouts, nicht spielbar).
     * 0 = Platzhalter aus. Mit 7 hat das Rad 8 Segmente. Sobald echte Powers hinzukommen, verkleinern bzw. auf 0 setzen.
     */
    public static final int PLACEHOLDER_COUNT = 0;

    private static boolean done = false;

    private ModPowers() {
    }

    public static synchronized void register() {
        if (done) {
            return;
        }
        done = true;

        PowerRegistry.register(new FireWingsPower());
        PowerRegistry.register(new RasenganPower());
        PowerRegistry.register(new TelekinesisPower());
        PowerRegistry.register(new KamehamehaPower());

        for (int i = 1; i <= PLACEHOLDER_COUNT; i++) {
            PowerRegistry.register(new PlaceholderPower(i));
        }
        PowerRegistry.freeze();
    }
}
