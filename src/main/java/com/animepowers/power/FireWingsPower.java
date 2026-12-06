package com.animepowers.power;

import com.animepowers.server.PowerManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

/**
 * Fire Wings: Flug ueber die Spieler-Abilities (mayfly), 3 Sekunden Cooldown nach dem Ausschalten,
 * kein Fallschaden waehrend des Flugs und bis zur Landung danach.
 * Die Optik (Fluegel, Partikel, Koerperneigung) liegt unveraendert im Client-Paket.
 */
public final class FireWingsPower extends Power {
    /** 3 Sekunden Cooldown nach dem Deaktivieren. */
    public static final int COOLDOWN_TICKS = 60;
    /** Fluggeschwindigkeit mit Fluegeln (Vanilla-Creative: 0.05). */
    public static final float FLY_SPEED = 0.07F;
    public static final float DEFAULT_FLY_SPEED = 0.05F;

    public FireWingsPower() {
        super("fire_wings", COOLDOWN_TICKS, true, 0xFF7A1A);
    }

    @Override
    public boolean preventsFallDamage() {
        return true;
    }

    @Override
    public void onActivate(ServerPlayer player) {
        Abilities abilities = player.getAbilities();
        if (!player.isCreative()) {
            abilities.mayfly = true;
            abilities.flying = true;
        }
        abilities.setFlyingSpeed(FLY_SPEED);
        player.onUpdateAbilities();

        // kleiner Startimpuls, wenn der Spieler am Boden steht
        if (player.onGround()) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, 0.45D, motion.z);
            player.hurtMarked = true;
        }
        player.fallDistance = 0.0F;

        player.level().playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT,
                SoundSource.PLAYERS, 1.0F, 0.8F);
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE,
                SoundSource.PLAYERS, 1.0F, 0.9F);
    }

    @Override
    public void onDeactivate(ServerPlayer player, DeactivationReason reason) {
        if (!reason.isQuiet()) {
            // Kein Fallschaden, bis der Spieler nach dem Ausschalten wieder landet
            PowerManager.setSafeLanding(player, !player.onGround());
        }
        restoreAbilities(player);
        if (!reason.isQuiet()) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    @Override
    public void onServerTick(ServerPlayer player) {
        // Falls etwas anderes (z.B. Gamemode-Wechsel) die Flugrechte zurueckgesetzt hat
        Abilities abilities = player.getAbilities();
        if (!player.isCreative() && !abilities.mayfly) {
            abilities.mayfly = true;
            abilities.flying = true;
            player.onUpdateAbilities();
        }
        if (abilities.getFlyingSpeed() != FLY_SPEED) {
            abilities.setFlyingSpeed(FLY_SPEED);
            player.onUpdateAbilities();
        }
        player.fallDistance = 0.0F;
    }

    @Override
    public void onLogin(ServerPlayer player) {
        // Nach einem Absturz koennten noch Fluegel-Werte gespeichert sein: bereinigen
        if (Math.abs(player.getAbilities().getFlyingSpeed() - FLY_SPEED) < 0.0001F) {
            restoreAbilities(player);
        }
    }

    /** Nimmt Flugrechte und Geschwindigkeit zurueck (Creative/Spectator behalten ihre Rechte). */
    private static void restoreAbilities(ServerPlayer player) {
        Abilities abilities = player.getAbilities();
        abilities.setFlyingSpeed(DEFAULT_FLY_SPEED);
        if (!player.isCreative() && !player.isSpectator()) {
            abilities.mayfly = false;
            abilities.flying = false;
        }
        player.onUpdateAbilities();
    }
}
