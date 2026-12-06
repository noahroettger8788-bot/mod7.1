package com.animepowers.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Clientseitiger Zustand: welche Spieler haben gerade Fire Wings und wie weit sind die Fluegel geoeffnet.
 * Steuert die Auf-/Zuklapp-Animation, das Flattern und die Partikel. Wird jeden Client-Tick aktualisiert.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientWingsState {
    private static final float OPEN_STEP = 0.08F;  // ca. 12 Ticks zum Oeffnen
    private static final float CLOSE_STEP = 0.10F; // ca. 10 Ticks zum Schliessen

    public static final class Anim {
        public boolean active;
        public float open;
        public float openO;
        public float flight;
        public float flightO;
        public float phase;
        public float phaseO;
        /** Neigung des Koerpers nach vorn in Grad (0 = aufrecht). */
        public float tilt;
        public float tiltO;
    }

    private static final Map<UUID, Anim> ANIMS = new HashMap<>();

    private ClientWingsState() {
    }

    public static Anim get(UUID id) {
        return ANIMS.get(id);
    }

    /** Vom Netzwerkpaket aufgerufen (Client-Thread). */
    public static void setActive(UUID id, boolean active) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = level == null ? null : level.getPlayerByUUID(id);

        Anim anim = ANIMS.get(id);
        if (active) {
            if (anim == null) {
                anim = new Anim();
                ANIMS.put(id, anim);
            }
            if (!anim.active) {
                anim.active = true;
                if (player != null) {
                    WingEffects.activationBurst(level, player);
                }
            }
        } else if (anim != null && anim.active) {
            anim.active = false;
            if (player != null) {
                WingEffects.deactivationBurst(level, player, anim);
            }
        }
    }

    public static void clear() {
        ANIMS.clear();
    }

    /** Zustaende, in denen weder Koerperneigung noch Flug-Haltung gelten (Vanilla-Verhalten). */
    public static boolean isPoseBlocked(Player player) {
        return player.isFallFlying() || player.isSwimming() || player.isSleeping()
                || player.isPassenger() || player.isCrouching() || player.isAutoSpinAttack()
                || !player.isAlive();
    }

    /**
     * true, solange der Spieler mit aktiven Fire Wings wirklich in der Luft fliegt: dann gilt die Flug-Haltung
     * (keine Lauf-Animation). Am Boden, im Wasser, mit Elytra, beim Schwimmen/Schleichen/Schlafen: false.
     */
    public static boolean isFlyingPose(Player player, Anim anim) {
        return anim.active && anim.flight > 0.5F && !player.onGround() && !player.isInWater()
                && !player.isInLava() && !isPoseBlocked(player);
    }

    /** Einmal pro Client-Tick. */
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

            anim.openO = anim.open;
            anim.flightO = anim.flight;
            anim.phaseO = anim.phase;
            anim.tiltO = anim.tilt;

            anim.open = Mth.clamp(anim.open + (anim.active ? OPEN_STEP : -CLOSE_STEP), 0.0F, 1.0F);

            // Flug-Intensitaet: in der Luft = kraeftiges Flattern, am Boden = ruhig
            float flightTarget = (!player.onGround() && !player.isInWater()) ? 1.0F : 0.0F;
            anim.flight += (flightTarget - anim.flight) * 0.15F;
            anim.phase += 0.12F + 0.38F * anim.flight;

            // Koerperneigung: Schwebe ca. 8 Grad, bei vollem Tempo bis ca. 65 Grad
            boolean blocked = isPoseBlocked(player);
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            float speed = Mth.sqrt((float) (dx * dx + dz * dz));
            float tiltTarget = (anim.active && !blocked)
                    ? anim.flight * (8.0F + 57.0F * Mth.clamp(speed / 0.7F, 0.0F, 1.0F))
                    : 0.0F;
            anim.tilt += (tiltTarget - anim.tilt) * 0.2F;

            if (!anim.active && anim.open <= 0.0F) {
                it.remove();
                continue;
            }

            if (anim.open > 0.15F && !player.isInvisible() && !player.isSpectator()) {
                if (anim.active) {
                    WingEffects.ambient(level, player, anim);
                } else {
                    WingEffects.fading(level, player, anim);
                }
            }
        }
    }
}
