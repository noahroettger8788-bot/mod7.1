package com.animepowers.power;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Einfache eigene Registry aller Powers. Die Reihenfolge der Registrierung ist die Reihenfolge im Power Wheel.
 * Wird im Mod-Konstruktor (Client UND Server identisch) befuellt und danach eingefroren, ist also zur Laufzeit
 * nur lesbar und damit thread-sicher.
 */
public final class PowerRegistry {
    private static final Map<ResourceLocation, Power> POWERS = new LinkedHashMap<>();
    private static volatile List<Power> view = Collections.emptyList();
    private static boolean frozen = false;

    private PowerRegistry() {
    }

    public static synchronized void register(Power power) {
        if (frozen) {
            throw new IllegalStateException("PowerRegistry ist bereits eingefroren: " + power.getId());
        }
        if (POWERS.putIfAbsent(power.getId(), power) != null) {
            throw new IllegalStateException("Power doppelt registriert: " + power.getId());
        }
    }

    /** Beendet die Registrierung. Wird von ModPowers.register() aufgerufen. */
    public static synchronized void freeze() {
        frozen = true;
        view = Collections.unmodifiableList(new ArrayList<>(POWERS.values()));
    }

    /** Liefert null, wenn die ID null oder unbekannt ist. */
    public static Power get(ResourceLocation id) {
        return id == null ? null : POWERS.get(id);
    }

    /** Alle Powers in Registrierungsreihenfolge (unveraenderlich, nach freeze()). */
    public static List<Power> all() {
        return view;
    }
}
