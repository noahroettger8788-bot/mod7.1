package com.animepowers.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Clientseitiger Zustand des Rasengan: welche Spieler haben gerade eine Kugel in der Hand und wie weit ist sie
 * "aufgegangen" (Wachsen/Schrumpfen). Steuert Rotation und das leise Summen (keine Partikel). Wird jeden Client-Tick
 * aktualisiert. Der Server sagt nur an/aus (PowerStatePacket), alles andere ist reine Optik.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientRasenganState {
    private static final float GROW_STEP = 0.12F;   // ca. 8 Ticks zum Aufbauen
    private static final float SHRINK_STEP = 0.20F; // ca. 5 Ticks zum Verschwinden
    /** Drehung der Kugel in Grad pro Tick. */
    private static final float SPIN_PER_TICK = 34.0F;
    /** Weiter entfernte Spieler bekommen kein Summen (Performance). */
    private static final double EFFECT_RANGE_SQR = 32.0D * 32.0D;
    private static final int HUM_INTERVAL_TICKS = 12;
    /** Lautstaerke des Summens (vorher 0.25: leiser, damit es neben Hit-Sounds und Umgebung nicht nervt). */
    private static final float HUM_VOLUME = 0.18F;

    public static final class Anim {
        public boolean active;
        public float grow;
        public float growO;
        public float spin;
        public float spinO;
        int age;
    }

    private static final Map<UUID, Anim> ANIMS = new HashMap<>();

    private ClientRasenganState() {
    }

    public static Anim get(UUID id) {
        return ANIMS.get(id);
    }

    /** Vom Netzwerkpaket ueber ClientPowerVisuals aufgerufen (Client-Thread). */
    public static void setActive(UUID id, boolean active) {
        Anim anim = ANIMS.get(id);
        if (active) {
            if (anim == null) {
                anim = new Anim();
                ANIMS.put(id, anim);
            }
            anim.active = true;
        } else if (anim != null) {
            anim.active = false;
        }
    }

    public static void clear() {
        ANIMS.clear();
    }

    /** Einmal pro Client-Tick, nicht waehrend der Pause. */
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            ANIMS.clear();
            return;
        }
        Iterator<Map.Entry<UUID, Anim>> it = ANIMS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Anim> entry = it.next();
            Anim anim = entry.getValue();
            Player player = level.getPlayerByUUID(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }

            anim.growO = anim.grow;
            anim.spinO = anim.spin;
            anim.grow = Mth.clamp(anim.grow + (anim.active ? GROW_STEP : -SHRINK_STEP), 0.0F, 1.0F);
            anim.spin += SPIN_PER_TICK;
            anim.age++;

            if (!anim.active && anim.grow <= 0.0F) {
                it.remove();
                continue;
            }

            if (anim.active && anim.grow > 0.5F && !player.isInvisible() && !player.isSpectator()
                    && mc.player != null && player.distanceToSqr(mc.player) <= EFFECT_RANGE_SQR) {
                ambient(level, player, anim);
            }
        }
    }

    /**
     * Leises, tiefes Summen (nur lokal abgespielt, jeder Client hoert es mit Entfernungsabfall). Die Kugel selbst
     * kommt ohne Partikel aus; die Optik entsteht komplett im RasenganRenderer.
     */
    private static void ambient(ClientLevel level, Player player, Anim anim) {
        if (anim.age % HUM_INTERVAL_TICKS != 0) {
            return;
        }
        RandomSource rnd = level.random;
        // Naeherung der rechten Hand (Haltung: Arm vorn angehoben), nur fuer die Schallquelle
        double yaw = Math.toRadians(player.yBodyRot);
        double fx = -Mth.sin((float) yaw);
        double fz = Mth.cos((float) yaw);
        double rx = -Mth.cos((float) yaw);
        double rz = -Mth.sin((float) yaw);
        double hx = player.getX() + rx * 0.35D + fx * 0.45D;
        double hy = player.getY() + (player.isCrouching() ? 0.8D : 0.95D);
        double hz = player.getZ() + rz * 0.35D + fz * 0.45D;
        level.playLocalSound(hx, hy, hz, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS,
                HUM_VOLUME, 0.5F + rnd.nextFloat() * 0.15F, false);
    }
}
