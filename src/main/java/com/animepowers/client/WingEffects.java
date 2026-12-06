package com.animepowers.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Partikeleffekte der Fire Wings (nur Client). */
@OnlyIn(Dist.CLIENT)
public final class WingEffects {
    private static final float PLAYER_SCALE = 0.9375F;

    private WingEffects() {
    }

    /** Stetige Flammen entlang der Fluegel, solange sie aktiv sind. */
    public static void ambient(ClientLevel level, Player player, ClientWingsState.Anim anim) {
        RandomSource rnd = level.random;
        double[] pos = new double[3];
        int count = 3 + (int) (anim.flight * 3.0F);
        for (int n = 0; n < count; n++) {
            wingPoint(player, anim, rnd, pos);
            ParticleOptions type = rnd.nextInt(3) == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME;
            level.addParticle(type, pos[0], pos[1], pos[2],
                    (rnd.nextDouble() - 0.5D) * 0.02D, 0.01D + rnd.nextDouble() * 0.03D, (rnd.nextDouble() - 0.5D) * 0.02D);
        }
        if (rnd.nextInt(6) == 0) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(ParticleTypes.LAVA, pos[0], pos[1], pos[2], 0.0D, 0.0D, 0.0D);
        }
        if (rnd.nextInt(5) == 0) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(ParticleTypes.SMOKE, pos[0], pos[1], pos[2], 0.0D, 0.03D, 0.0D);
        }
    }

    /** Waehrend die Fluegel sich schliessen: dichter Flammen- und Rauchregen. */
    public static void fading(ClientLevel level, Player player, ClientWingsState.Anim anim) {
        RandomSource rnd = level.random;
        double[] pos = new double[3];
        for (int n = 0; n < 8; n++) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(rnd.nextBoolean() ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME,
                    pos[0], pos[1], pos[2],
                    (rnd.nextDouble() - 0.5D) * 0.08D, 0.02D + rnd.nextDouble() * 0.06D, (rnd.nextDouble() - 0.5D) * 0.08D);
        }
        for (int n = 0; n < 3; n++) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(ParticleTypes.LARGE_SMOKE, pos[0], pos[1], pos[2], 0.0D, 0.04D, 0.0D);
        }
    }

    /** Feuerring beim Aktivieren. */
    public static void activationBurst(ClientLevel level, Player player) {
        RandomSource rnd = level.random;
        double cx = player.getX();
        double cy = player.getY() + player.getBbHeight() * 0.55D;
        double cz = player.getZ();
        for (int n = 0; n < 60; n++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0D;
            double speed = 0.12D + rnd.nextDouble() * 0.22D;
            double vy = (rnd.nextDouble() - 0.35D) * 0.18D;
            level.addParticle(ParticleTypes.FLAME,
                    cx + Math.cos(angle) * 0.4D, cy, cz + Math.sin(angle) * 0.4D,
                    Math.cos(angle) * speed, vy, Math.sin(angle) * speed);
        }
        for (int n = 0; n < 16; n++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0D;
            level.addParticle(ParticleTypes.LAVA, cx + Math.cos(angle) * 0.8D, cy, cz + Math.sin(angle) * 0.8D, 0.0D, 0.0D, 0.0D);
        }
        for (int n = 0; n < 10; n++) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, cx + (rnd.nextDouble() - 0.5D), cy - 0.4D, cz + (rnd.nextDouble() - 0.5D),
                    0.0D, 0.05D, 0.0D);
        }
    }

    /** Funken- und Rauchexplosion entlang der Fluegel beim Deaktivieren. */
    public static void deactivationBurst(ClientLevel level, Player player, ClientWingsState.Anim anim) {
        RandomSource rnd = level.random;
        double[] pos = new double[3];
        for (int n = 0; n < 70; n++) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(rnd.nextInt(3) == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME,
                    pos[0], pos[1], pos[2],
                    (rnd.nextDouble() - 0.5D) * 0.2D, rnd.nextDouble() * 0.12D, (rnd.nextDouble() - 0.5D) * 0.2D);
        }
        for (int n = 0; n < 20; n++) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(ParticleTypes.POOF, pos[0], pos[1], pos[2], 0.0D, 0.03D, 0.0D);
        }
        for (int n = 0; n < 10; n++) {
            wingPoint(player, anim, rnd, pos);
            level.addParticle(ParticleTypes.LAVA, pos[0], pos[1], pos[2], 0.0D, 0.0D, 0.0D);
        }
    }

    /** Zufaelliger Punkt auf einer Feder in Weltkoordinaten. */
    private static void wingPoint(Player player, ClientWingsState.Anim anim, RandomSource rnd, double[] outWorld) {
        WingGeometry.Pose pose = WingGeometry.Pose.of(anim.open, anim.flight, anim.phase, player.tickCount);
        float[] center = new float[3];
        float[] perp = new float[3];
        float[] local = new float[3];

        float side = rnd.nextBoolean() ? 1.0F : -1.0F;
        int feather = rnd.nextInt(WingGeometry.FEATHERS);
        float s = 0.25F + rnd.nextFloat() * 0.75F;
        float halfWidth = WingGeometry.feather(pose, feather, s, center, perp);
        float lateral = (rnd.nextFloat() * 2.0F - 1.0F) * halfWidth * 0.8F;

        WingGeometry.toPlayerFrame(pose, side,
                center[0] + perp[0] * lateral, center[1] + perp[1] * lateral, center[2], local);

        // Spieler-Frame -> Welt (gleiche Konvention wie der Renderer)
        double yaw = Math.toRadians(player.yBodyRot);
        double fx = -Mth.sin((float) yaw);
        double fz = Mth.cos((float) yaw);
        double rx = -Mth.cos((float) yaw);
        double rz = -Mth.sin((float) yaw);
        outWorld[0] = player.getX() + (rx * local[0] - fx * local[2]) * PLAYER_SCALE;
        outWorld[1] = player.getY() + local[1] * PLAYER_SCALE;
        outWorld[2] = player.getZ() + (rz * local[0] - fz * local[2]) * PLAYER_SCALE;
    }
}
