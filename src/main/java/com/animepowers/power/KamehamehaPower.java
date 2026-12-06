package com.animepowers.power;

import com.animepowers.network.KamehamehaFirePacket;
import com.animepowers.network.ModNetwork;
import com.animepowers.server.PowerManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Kamehameha: Toggle-Power mit HALTEN und LOSLASSEN, alles serverseitig entschieden.
 *
 * <ol>
 *   <li><b>G druecken</b> (PowerManager.onActivateKey) startet das AUFLADEN. Solange G gehalten wird, waechst die Ladung
 *       (Server zaehlt {@link Shot#charge} pro Tick). Der Spieler ist stark verlangsamt, zwischen den Haenden (vor der Huefte)
 *       sammelt sich Energie. Der Client sieht die Kugel (client/KamehamehaRenderer) und einstroemende Partikel (Server).</li>
 *   <li><b>G loslassen</b> (Client -> Server: PowerReleasePacket -> {@link #onActivateKeyReleased}):
 *       Ladung &lt; {@link #MIN_CHARGE_TICKS}: Abbruch ohne Schuss mit kurzem Cooldown ({@link #CANCEL_COOLDOWN_TICKS}).
 *       Sonst Abschuss. Der Ladegrad 0..1 (MIN..FULL) bestimmt Schaden, Laenge, Dicke, Dauer und Cooldown.</li>
 *   <li><b>STRAHL</b>: Raycast von den Haenden in Blickrichtung, folgt dem Blick, endet an der ersten Wand, durchschlaegt
 *       Lebewesen (Schaden alle {@link #DAMAGE_INTERVAL_TICKS} Ticks). Keine Blockzerstoerung, kein Feuer.
 *       Der Strahl wird auf allen Clients gerendert (KamehamehaFirePacket + KamehamehaRenderer), der Server sendet nur
 *       wenige Zusatzpartikel.</li>
 * </ol>
 *
 * Sicherheitsnetz: Wird G nie als losgelassen gemeldet (Paketverlust), feuert die Power nach {@link #MAX_CHARGE_TICKS} selbst.
 * Erneutes G waehrend Aufladen/Strahl bricht ab. Abbruch beim Aufladen (Loslassen zu frueh, G erneut, Powerwechsel,
 * Zuschauermodus) = kurzer Cooldown; Abbruch/Ende des Strahls = Cooldown nach Ladegrad. Tod/Logout = stilles Ende ohne Cooldown.
 *
 * Dieses Paket darf keine Client-Klassen importieren. Die Formeln (Reichweite, Dicke, Dauer, Positionen) sind oeffentlich,
 * damit der Client dasselbe berechnet.
 */
public final class KamehamehaPower extends Power {
    // ------------------------------------------------------------ Einstellbare Werte
    /** Mindestladung in Ticks (20 = 1 Sekunde). Davor loslassen = Abbruch ohne Schuss. */
    public static final int MIN_CHARGE_TICKS = 20;
    /** Volle Ladung in Ticks (80 = 4 Sekunden). Ladegrad 0 bei MIN, 1 bei FULL. */
    public static final int FULL_CHARGE_TICKS = 80;
    /** Nach so vielen Ladeticks feuert die Power von selbst (Sicherheitsnetz, 140 = 7 s; 3 s Halten bei voller Ladung). */
    public static final int MAX_CHARGE_TICKS = 140;

    /** Cooldown nach Abbruch des Aufladens in Ticks (40 = 2 Sekunden). */
    public static final int CANCEL_COOLDOWN_TICKS = 40;
    /** Cooldown nach einem Schuss bei Ladegrad 0 in Ticks (200 = 10 Sekunden). */
    public static final int COOLDOWN_MIN_TICKS = 200;
    /** Cooldown nach einem Schuss bei Ladegrad 1 in Ticks (500 = 25 Sekunden). Wird auch fuer die HUD-Leiste benutzt. */
    public static final int COOLDOWN_MAX_TICKS = 500;

    /** Dauer des Strahls in Ticks bei Ladegrad 0 / 1 (20 = 1 s, 36 = 1,8 s). */
    public static final int BEAM_TICKS_MIN = 20;
    public static final int BEAM_TICKS_MAX = 36;
    /** Maximale Reichweite des Strahls in Bloecken bei Ladegrad 0 / 1. */
    public static final double RANGE_MIN = 18.0D;
    public static final double RANGE_MAX = 40.0D;
    /** Radius des Strahls fuer die Trefferpruefung (zusaetzlich zur Hitbox des Ziels) bei Ladegrad 0 / 1, in Bloecken. */
    public static final double RADIUS_MIN = 0.6D;
    public static final double RADIUS_MAX = 1.1D;
    /** Schaden pro Treffer in halben Herzen bei Ladegrad 0 / 1 (2 = 1 Herz, 4 = 2 Herzen). */
    public static final float DAMAGE_MIN = 2.0F;
    public static final float DAMAGE_MAX = 4.0F;
    /** Abstand zwischen zwei Treffern in Ticks (5 -> 4 bis 8 Treffer pro Strahl, also 8 bis 32 Schaden bei Dauertreffern). */
    public static final int DAMAGE_INTERVAL_TICKS = 5;
    /** Schub des Ziels in Strahlrichtung pro Treffer (Knockback-Resistenz wirkt mit). */
    public static final double PUSH = 0.35D;
    /** Verlangsamung des Spielers waehrend Aufladen und Strahl (Effektstufe, 0 = Slowness I; 4 = Slowness V). */
    public static final int SLOWNESS_AMPLIFIER = 4;
    /** So viele Ticks braucht der Strahl, um seine volle Laenge zu erreichen (schnelles Ausfahren). */
    public static final int BEAM_GROW_TICKS = 4;

    /** Abstand der Ladekugel vor dem Spieler (waagerecht, Bloecke) und ihre Hoehe ueber den Fuessen (Huefthoehe). */
    private static final double CHARGE_FORWARD = 0.5D;
    private static final double CHARGE_HEIGHT = 0.95D;
    private static final double CHARGE_HEIGHT_CROUCHING = 0.75D;

    // ------------------------------------------------------------ Partikel (begrenzt, jedes sendParticles ist ein Paket)
    private static final DustParticleOptions BLUE_DUST = new DustParticleOptions(new Vector3f(0.20F, 0.55F, 1.0F), 2.0F);
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(new Vector3f(0.55F, 0.85F, 1.0F), 1.4F);
    /** Zusatzpartikel entlang des Strahls (der Strahl selbst wird vom Client gezeichnet): Abstand und Intervall. */
    private static final double BEAM_PARTICLE_STEP = 4.0D;
    private static final int BEAM_PARTICLE_INTERVAL = 4;

    /** Zustand pro Spieler, solange die Power aktiv ist (fluechtig, wird in onDeactivate/onLogin entfernt). */
    private static final class Shot {
        int charge;
        boolean firing;
        int beamTick;
        float frac;
        int beamTicks;
        double range;
        double radius;
        float damage;
        int cooldown;
    }

    private static final Map<UUID, Shot> SHOTS = new HashMap<>();

    public KamehamehaPower() {
        super("kamehameha", COOLDOWN_MAX_TICKS, true, 0x2F8CFF);
    }

    // ------------------------------------------------------------ Gemeinsame Formeln (auch vom Client benutzt)

    /** Ladegrad 0..1 aus der Zahl der Ladeticks (0 bei MIN_CHARGE_TICKS, 1 bei FULL_CHARGE_TICKS). */
    public static float chargeFraction(int chargeTicks) {
        return Mth.clamp((chargeTicks - MIN_CHARGE_TICKS) / (float) (FULL_CHARGE_TICKS - MIN_CHARGE_TICKS), 0.0F, 1.0F);
    }

    public static int beamTicksFor(float frac) {
        return Math.round(Mth.lerp(frac, (float) BEAM_TICKS_MIN, (float) BEAM_TICKS_MAX));
    }

    public static double rangeFor(float frac) {
        return Mth.lerp((double) frac, RANGE_MIN, RANGE_MAX);
    }

    public static double radiusFor(float frac) {
        return Mth.lerp((double) frac, RADIUS_MIN, RADIUS_MAX);
    }

    /** Mittelpunkt der Ladekugel: vor der Huefte, in Blickrichtung (waagerecht). feet = Fussposition. */
    public static Vec3 chargeCenter(Vec3 feet, Vec3 look, boolean crouching) {
        double hx = look.x;
        double hz = look.z;
        double len = Math.sqrt(hx * hx + hz * hz);
        if (len < 1.0E-3D) { // Blick fast senkrecht: Richtung egal, nur nicht durch 0 teilen
            hx = 0.0D;
            hz = 1.0D;
            len = 1.0D;
        }
        return new Vec3(feet.x + hx / len * CHARGE_FORWARD,
                feet.y + (crouching ? CHARGE_HEIGHT_CROUCHING : CHARGE_HEIGHT),
                feet.z + hz / len * CHARGE_FORWARD);
    }

    /** Ursprung des Strahls: zwischen den ausgestreckten Haenden (vor der Brust, leicht unter Augenhoehe). */
    public static Vec3 muzzle(Vec3 eye, Vec3 look) {
        return eye.add(look.scale(0.9D)).add(0.0D, -0.3D, 0.0D);
    }

    private static Vec3 chargeCenter(ServerPlayer player) {
        return chargeCenter(player.position(), player.getLookAngle(), player.isCrouching());
    }

    private static Vec3 muzzle(ServerPlayer player) {
        return muzzle(player.getEyePosition(), player.getLookAngle());
    }

    // ------------------------------------------------------------ Hooks

    @Override
    public void onActivate(ServerPlayer player) {
        SHOTS.put(player.getUUID(), new Shot());
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.0F, 1.2F);
    }

    @Override
    public void onLogin(ServerPlayer player) {
        SHOTS.remove(player.getUUID());
    }

    @Override
    public int getCooldownTicksFor(ServerPlayer player, DeactivationReason reason) {
        Shot shot = SHOTS.get(player.getUUID());
        if (shot == null || !shot.firing) {
            return CANCEL_COOLDOWN_TICKS; // Aufladen abgebrochen (oder Zustand verloren): kurzer Cooldown
        }
        return shot.cooldown;
    }

    @Override
    public void onDeactivate(ServerPlayer player, DeactivationReason reason) {
        Shot shot = SHOTS.remove(player.getUUID());
        if (reason.isQuiet()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (reason == DeactivationReason.COMPLETED) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 1.4F);
        } else {
            // Abbruch (Loslassen zu frueh, erneutes G, Powerwechsel, Zuschauermodus): Energie verpufft
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.CONDUIT_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.3F);
            Vec3 pos = (shot != null && shot.firing) ? muzzle(player) : chargeCenter(player);
            level.sendParticles(ParticleTypes.POOF, pos.x, pos.y, pos.z, 8, 0.25D, 0.25D, 0.25D, 0.02D);
        }
    }

    @Override
    public void onActivateKeyReleased(ServerPlayer player) {
        Shot shot = SHOTS.get(player.getUUID());
        if (shot == null || shot.firing) {
            return; // schon gefeuert (z.B. Sicherheitsnetz) oder kein Zustand: ignorieren
        }
        if (shot.charge < MIN_CHARGE_TICKS) {
            player.displayClientMessage(Component.translatable("message.animepowers.kamehameha.too_weak"), true);
            PowerManager.endActive(player, DeactivationReason.PLAYER); // kurzer Cooldown (getCooldownTicksFor, nicht gefeuert)
            return;
        }
        fire(player, shot);
    }

    @Override
    public void onServerTick(ServerPlayer player) {
        Shot shot = SHOTS.get(player.getUUID());
        if (shot == null) {
            PowerManager.endActive(player, DeactivationReason.EXPIRED); // Zustand verloren: sauber beenden
            return;
        }
        ServerLevel level = player.serverLevel();

        // Waehrend der ganzen Power stark verlangsamt (kurze Dauer, laeuft von selbst aus: kein Aufraeumen noetig)
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, SLOWNESS_AMPLIFIER, false, false, false));

        if (!shot.firing) {
            shot.charge++;
            tickCharge(player, level, shot);
            if (shot.charge >= MAX_CHARGE_TICKS) {
                fire(player, shot); // Sicherheitsnetz: G wurde nie als losgelassen gemeldet
            }
            return;
        }

        if (shot.beamTick >= shot.beamTicks) {
            PowerManager.endActive(player, DeactivationReason.COMPLETED);
            return;
        }
        tickBeam(player, level, shot);
        shot.beamTick++;
    }

    // ------------------------------------------------------------ Abschuss

    private static void fire(ServerPlayer player, Shot shot) {
        float f = chargeFraction(shot.charge);
        shot.firing = true;
        shot.beamTick = 0;
        shot.frac = f;
        shot.beamTicks = beamTicksFor(f);
        shot.range = rangeFor(f);
        shot.radius = radiusFor(f);
        shot.damage = Mth.lerp(f, DAMAGE_MIN, DAMAGE_MAX);
        shot.cooldown = Math.round(Mth.lerp(f, (float) COOLDOWN_MIN_TICKS, (float) COOLDOWN_MAX_TICKS));

        // Alle, die den Spieler sehen, zeichnen den Strahl selbst (Laenge/Dicke/Dauer aus dem Ladegrad)
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new KamehamehaFirePacket(player.getUUID(), f));

        ServerLevel level = player.serverLevel();
        Vec3 origin = muzzle(player);
        level.playSound(null, origin.x, origin.y, origin.z,
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.2F + 0.6F * f, 1.0F - 0.2F * f);
        level.playSound(null, origin.x, origin.y, origin.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6F + 0.4F * f, 0.7F - 0.2F * f);
        level.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    // ------------------------------------------------------------ Phase 1: Aufladen

    private static void tickCharge(ServerPlayer player, ServerLevel level, Shot shot) {
        RandomSource rnd = level.random;
        int t = shot.charge;
        double progress = Math.min(1.0D, t / (double) FULL_CHARGE_TICKS); // 0..1 (visuell, ab Tick 0)
        Vec3 c = chargeCenter(player);

        // Kleiner Partikelkern (die eigentliche Kugel zeichnet der Client; das hier ist auch das Fallback ohne Render)
        double radius = 0.1D + 0.3D * progress;
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 1, radius * 0.3D, radius * 0.3D, radius * 0.3D, 0.0D);
        if (t % 2 == 0) {
            level.sendParticles(BLUE_DUST, c.x, c.y, c.z, 2, radius * 0.6D, radius * 0.6D, radius * 0.6D, 0.0D);
        }

        // Energie stroemt aus der Umgebung in die Kugel (count 0 -> dx/dy/dz sind die Geschwindigkeit)
        int inflow = 1 + (int) (progress * 2.0D);
        for (int i = 0; i < inflow; i++) {
            double ax = rnd.nextGaussian();
            double ay = rnd.nextGaussian();
            double az = rnd.nextGaussian();
            double len = Math.sqrt(ax * ax + ay * ay + az * az);
            if (len < 1.0E-4D) {
                continue;
            }
            double dist = 2.0D + rnd.nextDouble() * 1.5D;
            double px = c.x + ax / len * dist;
            double py = c.y + ay / len * dist;
            double pz = c.z + az / len * dist;
            level.sendParticles(ParticleTypes.END_ROD, px, py, pz, 0,
                    (c.x - px) * 0.12D, (c.y - py) * 0.12D, (c.z - pz) * 0.12D, 1.0D);
        }

        // Funken am Boden, werden mit dem Aufladen mehr
        if (t % 3 == 0) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.1D, player.getZ(),
                    1 + (int) (progress * 2.0D), 0.5D, 0.05D, 0.5D, 0.3D);
        }

        // Summen mit steigender Tonhoehe, alle 5 Ticks
        if (t % 5 == 0) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS,
                    0.6F + 0.4F * (float) progress, 0.5F + 1.0F * (float) progress);
        }
        // Rueckmeldung an den Spieler: Mindestladung erreicht (Loslassen feuert) und volle Ladung
        if (t == MIN_CHARGE_TICKS) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        } else if (t == FULL_CHARGE_TICKS) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.5F);
            level.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    // ------------------------------------------------------------ Phase 2: Strahl

    private static void tickBeam(ServerPlayer player, ServerLevel level, Shot shot) {
        int beamTick = shot.beamTick;
        Vec3 look = player.getLookAngle();
        Vec3 origin = muzzle(player);

        if (beamTick > 0 && beamTick % 6 == 0) {
            level.playSound(null, origin.x, origin.y, origin.z,
                    SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 0.7F);
        }

        // Laenge: waechst in BEAM_GROW_TICKS auf die Reichweite, endet an der ersten Wand
        double reach = shot.range * Math.min(1.0D, (beamTick + 1) / (double) BEAM_GROW_TICKS);
        Vec3 target = origin.add(look.scale(reach));
        var hit = level.clip(new ClipContext(origin, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean hitBlock = hit.getType() != HitResult.Type.MISS;
        Vec3 end = hitBlock ? hit.getLocation() : target;

        if (beamTick % BEAM_PARTICLE_INTERVAL == 0) {
            spawnBeamParticles(level, origin, end, look);
        }
        if (hitBlock && beamTick % 3 == 0) {
            spawnImpact(level, end, look, beamTick);
        }
        if (beamTick % DAMAGE_INTERVAL_TICKS == 0) {
            damageAlongBeam(player, level, shot, origin, end, look);
        }
    }

    /** Nur wenige Zusatzpartikel: der Strahl selbst wird auf den Clients gezeichnet. */
    private static void spawnBeamParticles(ServerLevel level, Vec3 origin, Vec3 end, Vec3 look) {
        double length = end.distanceTo(origin);
        int steps = Math.max(1, (int) (length / BEAM_PARTICLE_STEP));
        for (int i = 0; i <= steps; i++) {
            double d = Math.min(length, i * BEAM_PARTICLE_STEP);
            double x = origin.x + look.x * d;
            double y = origin.y + look.y * d;
            double z = origin.z + look.z * d;
            level.sendParticles(CYAN_DUST, x, y, z, 3, 0.35D, 0.35D, 0.35D, 0.0D);
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.3D, 0.3D, 0.3D, 0.02D);
        }
    }

    private static void spawnImpact(ServerLevel level, Vec3 end, Vec3 look, int beamTick) {
        // Leicht vor die Wand ziehen, damit die Partikel nicht im Block verschwinden
        double x = end.x - look.x * 0.3D;
        double y = end.y - look.y * 0.3D;
        double z = end.z - look.z * 0.3D;
        level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.3D, 0.3D, 0.3D, 0.0D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 8, 0.4D, 0.4D, 0.4D, 0.5D);
        level.sendParticles(BLUE_DUST, x, y, z, 6, 0.6D, 0.6D, 0.6D, 0.0D);
        if (beamTick % 6 == 0) {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.4F);
        }
    }

    private static void damageAlongBeam(ServerPlayer player, ServerLevel level, Shot shot, Vec3 origin, Vec3 end, Vec3 look) {
        AABB area = new AABB(origin, end).inflate(shot.radius + 1.0D);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area, e -> isValidTarget(player, e));
        for (LivingEntity target : targets) {
            AABB box = target.getBoundingBox().inflate(shot.radius);
            if (!box.contains(origin) && box.clip(origin, end).isEmpty()) {
                continue;
            }
            // Mehrfachtreffer waehrend des Strahls erlauben (Vanilla-Unverwundbarkeitsphase wuerde sonst fast alles schlucken)
            target.invulnerableTime = 0;
            DamageSource source = player.damageSources().playerAttack(player);
            if (!target.hurt(source, shot.damage)) {
                continue; // PvP aus, unverwundbar, Schutz durch andere Mods ...
            }
            if (target.isAlive()) {
                double resistance = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
                double push = PUSH * (1.0D - resistance);
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(motion.x + look.x * push, Math.max(motion.y, 0.05D * (1.0D - resistance)), motion.z + look.z * push);
                target.hurtMarked = true; // Geschwindigkeit an den Client senden (wichtig bei Spielern)
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.5D), target.getZ(),
                    6, 0.3D, 0.4D, 0.3D, 0.3D);
        }
    }

    private static boolean isValidTarget(ServerPlayer owner, LivingEntity e) {
        if (e == owner || !e.isAlive() || !e.isAttackable() || e.isSpectator()) {
            return false;
        }
        if (e.isPassengerOfSameVehicle(owner)) {
            return false;
        }
        // Eigene gezaehmte Tiere nicht treffen
        return !(e instanceof TamableAnimal tame && tame.isOwnedBy(owner));
    }
}
