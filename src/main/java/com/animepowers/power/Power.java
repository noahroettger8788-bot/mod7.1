package com.animepowers.power;

import com.animepowers.AnimePowers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Basisklasse aller Powers. Diese Klasse (und alles im Paket "power") darf KEINE Client-Klassen
 * importieren, weil sie auch auf dem dedizierten Server geladen wird.
 *
 * Eine neue Power ist eine Unterklasse, die mit einem Pfad (z.B. "rasengan"), Cooldown, Toggle-Flag und
 * Farbe super(...) aufruft und die Hooks ueberschreibt, die sie braucht. Name und Symbol ergeben sich aus dem Pfad:
 * Lang-Key "power.animepowers.<pfad>" und Textur "textures/gui/power/<pfad>.png".
 */
public abstract class Power {
    private final ResourceLocation id;
    private final int cooldownTicks;
    private final boolean toggle;
    private final int color;

    /**
     * @param path          eindeutiger Name, nur a-z, 0-9, _ (wird zur ID "animepowers:<path>")
     * @param cooldownTicks Cooldown in Ticks (20 = 1 Sekunde)
     * @param toggle        true: an/aus (Cooldown beginnt nach dem Ausschalten);
     *                      false: Einmal-Aktion (Cooldown beginnt sofort nach dem Ausloesen)
     * @param color         Themenfarbe als RGB (0xRRGGBB) fuer Power Wheel und HUD
     */
    protected Power(String path, int cooldownTicks, boolean toggle, int color) {
        this.id = new ResourceLocation(AnimePowers.MOD_ID, path);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.toggle = toggle;
        this.color = color & 0xFFFFFF;
    }

    // ------------------------------------------------------------ Eigenschaften

    public final ResourceLocation getId() {
        return id;
    }

    public final int getCooldownTicks() {
        return cooldownTicks;
    }

    public final boolean isToggle() {
        return toggle;
    }

    /** Themenfarbe als RGB ohne Alpha. */
    public final int getColor() {
        return color;
    }

    /** Anzeigename (Lang-Key "power.<namespace>.<pfad>"). */
    public Component getName() {
        return Component.translatable("power." + id.getNamespace() + "." + id.getPath());
    }

    /** Symbol fuer Power Wheel und HUD (quadratische PNG, empfohlen 32x32). */
    public ResourceLocation getIcon() {
        return new ResourceLocation(id.getNamespace(), "textures/gui/power/" + id.getPath() + ".png");
    }

    /** false = nur Platzhalter im Rad, nicht waehlbar und nicht aktivierbar. */
    public boolean isPlayable() {
        return true;
    }

    /** true = solange diese Power aktiv ist, gibt es keinen Fallschaden. */
    public boolean preventsFallDamage() {
        return false;
    }

    // ------------------------------------------------------------ Hooks (nur Server)

    /** Die Power wird ausgeloest. Cooldown-Pruefung und Synchronisation macht der PowerManager. */
    public abstract void onActivate(ServerPlayer player);

    /** Eine aktive Toggle-Power wird beendet. Muss alles zuruecknehmen, was onActivate geaendert hat. */
    public void onDeactivate(ServerPlayer player, DeactivationReason reason) {
    }

    /** Jeden Server-Tick, solange diese Toggle-Power fuer den Spieler aktiv ist. */
    public void onServerTick(ServerPlayer player) {
    }

    /**
     * Der Spieler greift im Nahkampf ein Lebewesen an, waehrend diese Toggle-Power aktiv ist
     * (wird vom PowerManager ueber das Forge-Event AttackEntityEvent ausgeloest, nur auf dem Server).
     *
     * @return true = der Angriff wurde von der Power uebernommen, der normale Vanilla-Angriff entfaellt;
     *         false = der Vanilla-Angriff laeuft normal weiter (Standard)
     */
    public boolean onAttackEntity(ServerPlayer player, LivingEntity target) {
        return false;
    }

    /**
     * Der Spieler hat die Aktivierungstaste losgelassen, waehrend diese Toggle-Power aktiv ist
     * (Client -> Server: PowerReleasePacket; der Client meldet das nur fuer Powers, die es brauchen, z.B. Kamehameha).
     */
    public void onActivateKeyReleased(ServerPlayer player) {
    }

    /**
     * Cooldown in Ticks, der beim Beenden dieser Toggle-Power gilt (nur bei nicht-stillen Gruenden). Wird vom PowerManager
     * VOR onDeactivate abgefragt. Standard: der feste Cooldown aus dem Konstruktor, d.h. fuer alle bestehenden Powers
     * aendert sich nichts. Kamehameha ueberschreibt das (kurzer Cooldown beim Abbruch des Aufladens).
     */
    public int getCooldownTicksFor(ServerPlayer player, DeactivationReason reason) {
        return getCooldownTicks();
    }

    /** Ein Spieler betritt den Server (z.B. um Reste nach einem Absturz zu bereinigen). */
    public void onLogin(ServerPlayer player) {
    }
}
