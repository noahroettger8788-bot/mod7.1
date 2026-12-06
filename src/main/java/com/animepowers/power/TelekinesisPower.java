package com.animepowers.power;

import com.animepowers.server.PowerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Telekinesis (Taste G, wie alle Powers). Kein Toggle mehr: Die Power ist einfach "gewaehlt" (Power Wheel, R).
 *
 * <ul>
 *   <li><b>G druecken</b> mit nichts in der Hand: Der angepeilte Block oder das angepeilte Lebewesen (Mob) wird
 *       gegriffen und schwebt vor dem Spieler, folgt der Blickrichtung. Nur dieses eine Ziel bewegt sich.</li>
 *   <li><b>G kurz antippen</b> waehrend etwas gehalten wird: loslassen. Ein Block wird direkt dort in die Welt gesetzt,
 *       wo er gerade schwebt; ein Mob faellt einfach.</li>
 *   <li><b>G gedrueckt halten</b> (ab {@link #THROW_HOLD_TICKS} Ticks): Das Ziel wird in Blickrichtung weit weggeschleudert.</li>
 * </ul>
 *
 * Technik: Ein gegriffener Block wird wirklich aus der Welt genommen und als vanilla {@link FallingBlockEntity} ohne
 * Schwerkraft gehalten; beim Loslassen wird er wieder gesetzt, beim Schleudern landet er wie ein fallender Block
 * (und wird dort gesetzt). Mobs werden mit normaler Kollision bewegt. Alles entscheidet der Server (Raycast, Reichweite,
 * Zustand); der Client schickt nur "G gedrueckt" (ActivatePowerPacket) und "G losgelassen" (TelekinesisReleasePacket).
 *
 * Aufraeumen: Gehaltene Entities bekommen ein Merker-Tag. Wird die Welt neu geladen, waehrend etwas gehalten wurde
 * (Absturz), setzt TelekinesisEvents beim Laden alles zurueck (Schwerkraft, KI).
 */
public final class TelekinesisPower extends Power {
    /** Maximale Reichweite zum Greifen in Bloecken. */
    public static final double REACH = 24.0D;
    /** G kuerzer als so viele Ticks = loslassen/platzieren, ab dieser Dauer = wegschleudern (10 Ticks = 0,5 s). */
    public static final int THROW_HOLD_TICKS = 10;

    /** Haltedistanz vor den Augen: mindestens (plus Zielgroesse) und hoechstens so viele Bloecke. */
    private static final double MIN_HOLD_DISTANCE = 2.5D;
    private static final double MAX_HOLD_DISTANCE = 12.0D;
    /** Wie weit unter der Blicklinie das Ziel haengt, damit es nicht die ganze Sicht verdeckt. */
    private static final double HOLD_DROP = 0.35D;
    /** Anteil des Restwegs pro Tick (kleiner = weicher) und maximale Schrittweite pro Tick. */
    private static final double FOLLOW = 0.45D;
    private static final double MAX_STEP = 2.5D;
    /** Wurfgeschwindigkeit (Bloecke pro Tick) und wie lange das Ziel dabei ohne Schwerkraft fliegt. */
    private static final double THROW_SPEED = 3.5D;
    private static final int THROW_FLIGHT_TICKS = 12;
    /** Halbe Kantenlaenge eines Fallenden Blocks (Entity-Position ist die Mitte der Unterseite). */
    private static final double BLOCK_HALF = 0.49D;

    // Merker im persistenten Entity-Tag (siehe Klassenkommentar)
    private static final String TAG_HELD = "animepowers_tk_held";
    private static final String TAG_PREV_NO_AI = "animepowers_tk_prev_noai";
    private static final String TAG_PREV_NO_GRAVITY = "animepowers_tk_prev_nograv";

    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.62F, 0.25F, 1.0F), 1.0F);
    private static final DustParticleOptions LILAC = new DustParticleOptions(new Vector3f(0.85F, 0.55F, 1.0F), 0.8F);

    /** Was ein Spieler gerade haelt. */
    private static final class Hold {
        final Entity entity;
        final boolean block;
        final double radius;
        final double distance;
        /** Spielzeit, zu der G waehrend des Haltens gedrueckt wurde (-1 = nicht gedrueckt). */
        long pressTick = -1L;

        Hold(Entity entity, boolean block, double radius, double distance) {
            this.entity = entity;
            this.block = block;
            this.radius = radius;
            this.distance = distance;
        }
    }

    /** Ein weggeschleudertes Ziel, das noch kurz ohne Schwerkraft fliegt. */
    private static final class Flight {
        final Entity entity;
        int ticksLeft = THROW_FLIGHT_TICKS;

        Flight(Entity entity) {
            this.entity = entity;
        }
    }

    // Nur Server-Thread.
    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    private static final Set<UUID> HELD_ENTITIES = new HashSet<>();
    private static final List<Flight> FLIGHTS = new ArrayList<>();

    public TelekinesisPower() {
        // Kein Toggle, kein Cooldown: G steuert Greifen / Loslassen / Schleudern selbst.
        super("telekinesis", 0, false, 0xA45CFF);
    }

    // ------------------------------------------------------------ Power-Hook: G wurde gedrueckt

    @Override
    public void onActivate(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold != null) {
            // Es wird schon etwas gehalten: Dauer des Drucks entscheidet (Tick-Hook bzw. onKeyRelease)
            hold.pressTick = player.level().getGameTime();
            return;
        }
        tryGrab(player);
    }

    /** Client -> Server: G wurde losgelassen. War es ein kurzer Druck, wird das Gehaltene losgelassen. */
    public static void onKeyRelease(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold == null || hold.pressTick < 0L) {
            return; // nichts gehalten, oder der Druck war das Greifen selbst bzw. wurde schon zum Wurf
        }
        long duration = player.level().getGameTime() - hold.pressTick;
        hold.pressTick = -1L;
        if (duration < THROW_HOLD_TICKS) {
            drop(player, hold);
        } else {
            throwHeld(player, hold);
        }
    }

    // ------------------------------------------------------------ Greifen

    private static void tryGrab(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        boolean hasBlock = blockHit.getType() == HitResult.Type.BLOCK;
        double blockDist = hasBlock ? eye.distanceTo(blockHit.getLocation()) : REACH;

        // Zuerst ein Lebewesen, das naeher ist als der getroffene Block (nichts durch Waende greifen)
        double[] mobDist = new double[1];
        LivingEntity mob = findMob(level, player, eye, end, blockDist, mobDist);
        if (mob != null) {
            grabMob(player, mob, mobDist[0]);
            return;
        }
        if (!hasBlock) {
            player.displayClientMessage(Component.translatable("message.animepowers.telekinesis.no_target"), true);
            return;
        }
        grabBlock(player, level, blockHit.getBlockPos(), blockDist);
    }

    private static LivingEntity findMob(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 end,
                                        double maxDist, double[] outDist) {
        AABB search = new AABB(eye, end).inflate(1.0D);
        LivingEntity best = null;
        double bestDist = maxDist;
        for (Entity e : level.getEntities(player, search, TelekinesisPower::canGrabEntity)) {
            AABB box = e.getBoundingBox().inflate(e.getPickRadius());
            double d;
            if (box.contains(eye)) {
                d = 0.0D;
            } else {
                Optional<Vec3> hit = box.clip(eye, end);
                if (hit.isEmpty()) {
                    continue;
                }
                d = eye.distanceTo(hit.get());
            }
            if (d < bestDist) {
                best = (LivingEntity) e;
                bestDist = d;
            }
        }
        outDist[0] = bestDist;
        return best;
    }

    private static boolean canGrabEntity(Entity e) {
        return e instanceof LivingEntity && !(e instanceof Player) && !(e instanceof EnderDragon)
                && e.isAlive() && !e.isSpectator() && !e.isPassenger() && !e.isVehicle()
                && !HELD_ENTITIES.contains(e.getUUID());
    }

    private static void grabMob(ServerPlayer player, LivingEntity mob, double hitDistance) {
        double radius = Math.max(mob.getBbWidth(), mob.getBbHeight()) * 0.5D + 0.2D;
        double distance = Mth.clamp(hitDistance + mob.getBbWidth() * 0.5D, MIN_HOLD_DISTANCE + radius, MAX_HOLD_DISTANCE);

        boolean prevNoAi = mob instanceof Mob m && m.isNoAi();
        mark(mob, prevNoAi, mob.isNoGravity());
        if (mob instanceof Mob m) {
            m.setNoAi(true);
            m.getNavigation().stop();
            m.setTarget(null);
        }
        mob.setNoGravity(true);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();

        startHold(player, new Hold(mob, false, radius, distance));
    }

    private static void grabBlock(ServerPlayer player, ServerLevel level, BlockPos pos, double hitDistance) {
        BlockState state = level.getBlockState(pos);
        if (!canGrabBlock(player, level, pos, state)) {
            player.displayClientMessage(Component.translatable("message.animepowers.telekinesis.not_possible"), true);
            return;
        }
        // Vanilla: entfernt den Block aus der Welt und erzeugt einen Fallenden Block an seiner Stelle
        FallingBlockEntity fall = FallingBlockEntity.fall(level, pos, state);
        mark(fall, false, fall.isNoGravity());
        fall.setNoGravity(true);
        fall.setDeltaMovement(Vec3.ZERO);
        fall.blocksBuilding = false; // damit der gehaltene Block das Platzieren nicht selbst blockiert
        fall.time = 1;

        double distance = Mth.clamp(hitDistance, MIN_HOLD_DISTANCE + 0.5D, MAX_HOLD_DISTANCE);
        startHold(player, new Hold(fall, true, 0.6D, distance));
    }

    /** Nur normale, sichtbare, abbaubare Bloecke ohne Block-Entity; nichts, was nur halb existiert (Tueren, Betten ...). */
    private static boolean canGrabBlock(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity()) {
            return false;
        }
        if (state.getDestroySpeed(level, pos) < 0.0F) {
            return false; // Bedrock & Co.
        }
        if (!player.mayBuild() || !level.mayInteract(player, pos)) {
            return false; // Abenteuermodus, Spawnschutz
        }
        net.minecraft.world.level.block.Block b = state.getBlock();
        return !(b instanceof DoorBlock || b instanceof DoublePlantBlock || b instanceof BedBlock
                || b instanceof PistonHeadBlock || b instanceof MovingPistonBlock || b instanceof BaseFireBlock);
    }

    private static void startHold(ServerPlayer player, Hold hold) {
        HOLDS.put(player.getUUID(), hold);
        HELD_ENTITIES.add(hold.entity.getUUID());
        ServerLevel level = player.serverLevel();
        level.playSound(null, hold.entity.blockPosition(), SoundEvents.AMETHYST_CLUSTER_PLACE,
                SoundSource.PLAYERS, 0.9F, 0.7F);
        burst(level, hold.entity);
        player.displayClientMessage(Component.translatable("message.animepowers.telekinesis.hint",
                Component.keybind("key.animepowers.activate_power")), true);
    }

    // ------------------------------------------------------------ Halten (jeden Tick)

    /** Jeden Server-Tick pro Spieler (TelekinesisEvents). Haelt das Ziel vor dem Spieler und prueft den Zustand. */
    public static void tickPlayer(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold == null) {
            return;
        }
        Entity e = hold.entity;
        if (e.isRemoved() || !e.isAlive()) {
            forget(player.getUUID(), hold); // Ziel ist weg (getoetet, aufgeloest): nichts mehr zu tun
            return;
        }
        if (!player.isAlive() || player.isSpectator() || e.level() != player.level()
                || !(PowerManager.getSelected(player) instanceof TelekinesisPower)) {
            // Tod, Zuschauermodus, anderes Level oder andere Power gewaehlt: sauber fallen lassen
            forget(player.getUUID(), hold);
            restore(e);
            return;
        }

        long now = player.level().getGameTime();
        if (hold.pressTick >= 0L && now - hold.pressTick >= THROW_HOLD_TICKS) {
            hold.pressTick = -1L;
            throwHeld(player, hold);
            return;
        }

        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();

        // Wand vor dem Spieler: Ziel bleibt davor stehen, statt in den Block zu rutschen
        double dist = hold.distance;
        BlockHitResult wall = level.clip(new ClipContext(eye, eye.add(look.scale(dist + hold.radius)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() == HitResult.Type.BLOCK) {
            dist = Math.max(1.0D, eye.distanceTo(wall.getLocation()) - hold.radius);
        }
        Vec3 center = eye.add(look.scale(dist)).add(0.0D, -HOLD_DROP, 0.0D);
        double halfHeight = hold.block ? BLOCK_HALF : e.getBbHeight() * 0.5D;
        Vec3 targetFeet = center.subtract(0.0D, halfHeight, 0.0D);

        Vec3 pos = e.position();
        Vec3 step = targetFeet.subtract(pos).scale(FOLLOW);
        double len = step.length();
        if (len > MAX_STEP) {
            step = step.scale(MAX_STEP / len);
        }
        e.setDeltaMovement(Vec3.ZERO);
        if (hold.block) {
            e.setPos(pos.x + step.x, pos.y + step.y, pos.z + step.z);
            ((FallingBlockEntity) e).time = 1; // sonst loest sich ein Fallender Block nach 30 s auf
        } else {
            e.move(MoverType.SELF, step); // mit Kollision
            e.resetFallDistance();
        }
        e.hasImpulse = true; // jeden Tick an die Clients melden, damit die Bewegung fluessig ist

        if (player.tickCount % 2 == 0) {
            Vec3 c = e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D);
            level.sendParticles(player.tickCount % 4 == 0 ? VIOLET : LILAC, c.x, c.y, c.z, 2,
                    e.getBbWidth() * 0.4D, e.getBbHeight() * 0.4D, e.getBbWidth() * 0.4D, 0.0D);
        }
        if (hold.pressTick >= 0L) {
            // G wird gehalten: Wurf wird aufgeladen
            Vec3 c = e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D);
            level.sendParticles(ParticleTypes.WITCH, c.x, c.y, c.z, 1,
                    e.getBbWidth() * 0.5D, e.getBbHeight() * 0.5D, e.getBbWidth() * 0.5D, 0.0D);
        }
    }

    // ------------------------------------------------------------ Loslassen und Schleudern

    private static void drop(ServerPlayer player, Hold hold) {
        forget(player.getUUID(), hold);
        Entity e = hold.entity;
        ServerLevel level = player.serverLevel();
        if (e.isRemoved() || e.level() != level) {
            return;
        }
        if (hold.block) {
            FallingBlockEntity fall = (FallingBlockEntity) e;
            BlockState state = fall.getBlockState();
            BlockPos target = findPlacement(level, state, e.position().add(0.0D, BLOCK_HALF, 0.0D), player.getEyePosition());
            if (target != null) {
                clearMark(e);
                fall.discard();
                level.setBlock(target, state, 3);
                level.playSound(null, target, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
                burst(level, target);
                return;
            }
            // Kein freier Platz gefunden: Block faellt ganz normal (und wird beim Landen gesetzt)
        }
        restore(e);
        level.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
    }

    private static void throwHeld(ServerPlayer player, Hold hold) {
        forget(player.getUUID(), hold);
        Entity e = hold.entity;
        ServerLevel level = player.serverLevel();
        if (e.isRemoved() || e.level() != level) {
            return;
        }
        // KI und Kollision zurueck, die Schwerkraft bleibt fuer die ersten Ticks aus (Merker bleibt bis zum Ende des Flugs)
        if (e instanceof Mob m) {
            m.setNoAi(e.getPersistentData().getBoolean(TAG_PREV_NO_AI));
        }
        e.blocksBuilding = true;
        e.setNoGravity(true);
        Vec3 dir = player.getLookAngle().add(0.0D, 0.06D, 0.0D).normalize();
        e.setDeltaMovement(dir.scale(THROW_SPEED));
        e.hurtMarked = true;
        e.hasImpulse = true;
        FLIGHTS.add(new Flight(e));

        level.playSound(null, e.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.5F, 1.6F);
        burst(level, e);
    }

    /** Server-Tick: schleudert Ziele nach kurzer Flugzeit wieder der Schwerkraft ueberlassen. */
    public static void tickFlights() {
        if (FLIGHTS.isEmpty()) {
            return;
        }
        Iterator<Flight> it = FLIGHTS.iterator();
        while (it.hasNext()) {
            Flight f = it.next();
            if (f.entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (--f.ticksLeft <= 0) {
                restore(f.entity);
                it.remove();
            }
        }
    }

    /** Ein freier Platz fuer den Block: erst dort, wo er schwebt, sonst Schritt fuer Schritt zum Spieler hin. */
    private static BlockPos findPlacement(ServerLevel level, BlockState state, Vec3 center, Vec3 eye) {
        int steps = Math.max(1, (int) Math.ceil(center.distanceTo(eye) * 2.0D));
        for (int i = 0; i <= steps; i++) {
            Vec3 p = center.add(eye.subtract(center).scale(i / (double) steps));
            BlockPos pos = BlockPos.containing(p);
            if (canPlaceAt(level, state, pos)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean canPlaceAt(ServerLevel level, BlockState state, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        if (!current.isAir() && !current.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP))) {
            return false;
        }
        return state.canSurvive(level, pos) && level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    // ------------------------------------------------------------ Merker, Aufraeumen

    private static void mark(Entity e, boolean prevNoAi, boolean prevNoGravity) {
        CompoundTag data = e.getPersistentData();
        data.putBoolean(TAG_HELD, true);
        data.putBoolean(TAG_PREV_NO_AI, prevNoAi);
        data.putBoolean(TAG_PREV_NO_GRAVITY, prevNoGravity);
    }

    private static void clearMark(Entity e) {
        CompoundTag data = e.getPersistentData();
        data.remove(TAG_HELD);
        data.remove(TAG_PREV_NO_AI);
        data.remove(TAG_PREV_NO_GRAVITY);
    }

    /** Macht aus einem gehaltenen Ziel wieder ein normales: Schwerkraft, KI und Kollision wie vorher, Merker weg. */
    private static void restore(Entity e) {
        CompoundTag data = e.getPersistentData();
        if (!data.getBoolean(TAG_HELD)) {
            return;
        }
        boolean prevNoAi = data.getBoolean(TAG_PREV_NO_AI);
        boolean prevNoGravity = data.getBoolean(TAG_PREV_NO_GRAVITY);
        clearMark(e);
        e.setNoGravity(prevNoGravity);
        e.blocksBuilding = true;
        if (e instanceof Mob m) {
            m.setNoAi(prevNoAi);
        }
    }

    /** Nach dem Laden (Chunk/Welt): Reste eines nicht sauber beendeten Haltens zuruecksetzen (siehe TelekinesisEvents). */
    public static void restoreAfterLoad(Entity e) {
        if (!HELD_ENTITIES.contains(e.getUUID())) {
            restore(e);
        }
    }

    private static void forget(UUID playerId, Hold hold) {
        HOLDS.remove(playerId, hold);
        HELD_ENTITIES.remove(hold.entity.getUUID());
    }

    /** Spieler verlaesst den Server oder stirbt: gehaltenes Ziel sauber freigeben. */
    public static void releaseFor(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold != null) {
            forget(player.getUUID(), hold);
            restore(hold.entity);
        }
    }

    /** Serverstopp: alles Gehaltene und Fliegende freigeben und alles vergessen (im Einzelspieler lebt die JVM weiter). */
    public static void releaseAll() {
        for (Hold hold : HOLDS.values()) {
            restore(hold.entity);
        }
        for (Flight flight : FLIGHTS) {
            restore(flight.entity);
        }
        HOLDS.clear();
        HELD_ENTITIES.clear();
        FLIGHTS.clear();
    }

    // ------------------------------------------------------------ Optik (Server-Partikel, fuer alle sichtbar)

    private static void burst(ServerLevel level, Entity e) {
        Vec3 c = e.position().add(0.0D, e.getBbHeight() * 0.5D, 0.0D);
        burst(level, c, e.getBbWidth(), e.getBbHeight());
    }

    private static void burst(ServerLevel level, BlockPos pos) {
        burst(level, Vec3.atCenterOf(pos), 1.0F, 1.0F);
    }

    private static void burst(ServerLevel level, Vec3 c, float width, float height) {
        level.sendParticles(VIOLET, c.x, c.y, c.z, 12, width * 0.5D, height * 0.5D, width * 0.5D, 0.0D);
        level.sendParticles(ParticleTypes.WITCH, c.x, c.y, c.z, 6, width * 0.4D, height * 0.4D, width * 0.4D, 0.0D);
    }
}
