package com.animepowers.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Clientseitiger Zustand des Kamehameha: welche Spieler laden gerade auf bzw. feuern und wie weit.
 * Der Server sagt "Power an/aus" (PowerStatePacket -> ClientPowerVisuals) und "gefeuert mit Ladegrad f"
 * (KamehamehaFirePacket). Aufladen zaehlt der Client selbst mit (ein Tick pro Client-Tick, wie der Server).
 * Gezeichnet wird in {@link KamehamehaRenderer} (Kugel + Strahl), die Arm-Pose setzt {@link KamehamehaPoseHandler}.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientKamehamehaState {
    public static final class Anim {
        /** Ticks seit Start der Power (Aufladen). */
        public int age;
        /** true ab dem KamehamehaFirePacket. */
        public boolean firing;
        /** Ladegrad 0..1 beim Abschuss. */
        public float frac;
        /** Ticks seit dem Abschuss. */
        public int fireAge;
    }

    private static final Map<UUID, Anim> ANIMS = new HashMap<>();

    private ClientKamehamehaState() {
    }

    /** Vom Netzwerkpaket ueber ClientPowerVisuals aufgerufen (Client-Thread). */
    public static void setActive(UUID id, boolean active) {
        if (active) {
            // Bereits bekannt (z.B. erneut gesendet beim Dimensionswechsel/StartTracking): Zustand behalten
            ANIMS.computeIfAbsent(id, k -> new Anim());
        } else {
            ANIMS.remove(id);
        }
    }

    /** Vom KamehamehaFirePacket aufgerufen (Client-Thread). */
    public static void onFire(UUID id, float frac) {
        Anim anim = ANIMS.computeIfAbsent(id, k -> new Anim());
        anim.firing = true;
        anim.frac = Math.max(0.0F, Math.min(1.0F, frac));
        anim.fireAge = 0;
    }

    public static Anim get(UUID id) {
        return ANIMS.get(id);
    }

    public static boolean isActive(UUID id) {
        return ANIMS.containsKey(id);
    }

    public static Collection<Map.Entry<UUID, Anim>> entries() {
        return ANIMS.entrySet();
    }

    public static void clear() {
        ANIMS.clear();
    }

    /** Einmal pro Client-Tick: Zaehler hochzaehlen, Eintraege von Spielern entfernen, die nicht mehr geladen sind. */
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            ANIMS.clear();
            return;
        }
        Iterator<Map.Entry<UUID, Anim>> it = ANIMS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Anim> entry = it.next();
            if (level.getPlayerByUUID(entry.getKey()) == null) {
                it.remove();
                continue;
            }
            Anim anim = entry.getValue();
            anim.age++;
            if (anim.firing) {
                anim.fireAge++;
            }
        }
    }
}
