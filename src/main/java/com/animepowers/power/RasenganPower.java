package com.animepowers.power;

import com.animepowers.server.PowerManager;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Rasengan: Toggle-Power. Taste G formt eine Energiekugel in der rechten Hand (Optik: client/RasenganLayer).
 * Der naechste Nahkampf-Treffer auf ein Lebewesen entlaedt sie (hoher Schaden, starker Rueckstoss, Partikel, Sound),
 * danach endet die Power und der Cooldown beginnt. Trifft der Spieler nicht, verschwindet sie nach MAX_DURATION_TICKS
 * und der Cooldown beginnt trotzdem. Keine Blockzerstoerung, kein Feuer.
 *
 * Alles wird auf dem Server entschieden. Der Schaden laeuft ueber die normale Vanilla-Schadenslogik
 * (DamageSource.playerAttack), damit Ruestung, Kreativmodus, PvP-Einstellung und andere Mods normal greifen.
 */
public final class RasenganPower extends Power {
    // ------------------------------------------------------------ Einstellbare Werte
    /** Schaden beim Treffer in halben Herzen (12 = 6 Herzen). */
    public static final float DAMAGE = 12.0F;
    /** Staerke des Rueckstosses in Blickrichtung (Vanilla-Schlag ca. 0.4 bis 1.0; Knockback-Resistenz wirkt mit). */
    public static final double KNOCKBACK_STRENGTH = 1.8D;
    /** Zusaetzlicher Schub nach oben beim Treffer (Bloecke pro Tick), damit das Ziel nach hinten "fliegt". */
    public static final double KNOCKBACK_LIFT = 0.30D;
    /** Maximale Dauer ohne Treffer in Ticks (200 = 10 Sekunden). */
    public static final int MAX_DURATION_TICKS = 200;
    /** Cooldown nach Treffer, Ablauf oder Abbruch in Ticks (160 = 8 Sekunden). */
    public static final int COOLDOWN_TICKS = 160;

    // ------------------------------------------------------------ Partikel beim Treffer (begrenzt)
    private static final int SPIRAL_POINTS = 24;
    private static final int RING_POINTS = 20;
    private static final double SPIRAL_LENGTH = 2.2D;
    private static final double RING_RADIUS = 0.9D;

    public RasenganPower() {
        super("rasengan", COOLDOWN_TICKS, true, 0x3AA8FF);
    }

    @Override
    public void onActivate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.6F, 1.2F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 0.4F, 1.8F);
    }

    @Override
    public void onDeactivate(ServerPlayer player, DeactivationReason reason) {
        // Stilles Ende (Tod, Logout) und Treffer (hat eigenen Sound) bleiben leise, sonst verpufft die Kugel mit Geraeusch.
        if (reason.isQuiet() || reason == DeactivationReason.COMPLETED) {
            return;
        }
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CONDUIT_DEACTIVATE, SoundSource.PLAYERS, 0.4F, 1.6F);
    }

    @Override
    public void onServerTick(ServerPlayer player) {
        if (PowerManager.getActiveTicks(player) >= MAX_DURATION_TICKS) {
            PowerManager.endActive(player, DeactivationReason.EXPIRED);
        }
    }

    @Override
    public boolean onAttackEntity(ServerPlayer player, LivingEntity target) {
        // Nur echte, angreifbare Lebewesen; Sonderfaelle (z.B. Rueststaender-Interaktion) behandelt Vanilla
        if (!target.isAlive() || !target.isAttackable() || target.skipAttackInteraction(player)) {
            return false;
        }

        DamageSource source = player.damageSources().playerAttack(player);
        if (!target.hurt(source, DAMAGE)) {
            // Kein Schaden moeglich (unverwundbar, PvP aus, Schutz durch andere Mods, Unverwundbarkeitsphase):
            // das Rasengan bleibt bestehen, der Spieler kann es nochmal versuchen.
            return false;
        }

        // Rueckstoss in Blickrichtung (gleiche Formel wie der Vanilla-Schlag; beachtet Knockback-Resistenz)
        float yaw = player.getYRot() * ((float) Math.PI / 180.0F);
        double dirX = Mth.sin(yaw);
        double dirZ = -Mth.cos(yaw);
        target.knockback(KNOCKBACK_STRENGTH, dirX, dirZ);
        if (target.isAlive()) {
            double resistance = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, Math.max(motion.y, KNOCKBACK_LIFT * (1.0D - resistance)), motion.z);
            target.hurtMarked = true; // Geschwindigkeit an den Client senden (wichtig, wenn das Ziel ein Spieler ist)
        }

        spawnHitEffects(player.serverLevel(), target, dirX, dirZ);

        // Rasengan ist verbraucht: Power endet, Cooldown beginnt (macht der PowerManager)
        PowerManager.endActive(player, DeactivationReason.COMPLETED);
        return true; // normaler Vanilla-Angriff entfaellt, sonst gaebe es doppelten Schaden
    }

    /** Spiral- und Ring-Partikel (nur weisse/helle Vanilla-Partikel) plus Sound am Ziel. Ein einmaliger, kleiner Burst. */
    private static void spawnHitEffects(ServerLevel level, LivingEntity target, double dirX, double dirZ) {
        double cx = target.getX();
        double cy = target.getY(0.5D);
        double cz = target.getZ();

        // Seitenachse (waagerecht, senkrecht zur Stossrichtung); die zweite Achse ist "oben"
        double sideX = -dirZ;
        double sideZ = dirX;

        // Spirale entlang der Stossrichtung, nach aussen laufend
        for (int i = 0; i < SPIRAL_POINTS; i++) {
            double t = i / (double) (SPIRAL_POINTS - 1);
            double angle = t * Math.PI * 4.0D;
            double radius = 0.15D + 0.55D * t;
            double along = -0.3D + SPIRAL_LENGTH * t;
            double cos = Math.cos(angle) * radius;
            double sin = Math.sin(angle) * radius;
            ParticleOptions type = (i % 2 == 0) ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK; // weiss/hell, keine blauen Flammen
            level.sendParticles(type,
                    cx + dirX * along + sideX * cos,
                    cy + sin,
                    cz + dirZ * along + sideZ * cos,
                    0, dirX * 0.25D, 0.0D, dirZ * 0.25D, 1.0D);
        }

        // Ring senkrecht zur Stossrichtung, expandiert nach aussen
        for (int i = 0; i < RING_POINTS; i++) {
            double angle = i * (Math.PI * 2.0D / RING_POINTS);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            level.sendParticles(ParticleTypes.END_ROD,
                    cx + sideX * cos * 0.3D,
                    cy + sin * 0.3D,
                    cz + sideZ * cos * 0.3D,
                    0, sideX * cos * RING_RADIUS * 0.3D, sin * RING_RADIUS * 0.3D, sideZ * cos * RING_RADIUS * 0.3D, 1.0D);
        }

        // kleiner Funken-Burst am Treffpunkt
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz, 12, 0.3D, 0.3D, 0.3D, 0.4D);

        level.playSound(null, cx, cy, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.5F);
        level.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9F, 0.8F);
        level.playSound(null, cx, cy, cz, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F, 0.7F);
    }
}
