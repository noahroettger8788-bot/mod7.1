# Neue Power hinzufügen (Beispiel: Kamehameha; echte Vorbilder: `RasenganPower`, `KamehamehaPower` mit Phasen über `getActiveTicks`)

1. **Klasse anlegen** `src/main/java/com/animepowers/power/KamehamehaPower.java`:
   ```java
   public final class KamehamehaPower extends Power {
       public KamehamehaPower() {
           super("kamehameha", 100 /* Cooldown in Ticks */, false /* false = Einmal-Aktion, true = Toggle */, 0x3AA8FF);
       }
       @Override
       public void onActivate(ServerPlayer player) {
           // Server-Logik: Schaden, Partikel, Sound ... (nur Server-/Common-Klassen importieren!)
       }
   }
   ```
   Bei Toggle-Powers zusätzlich `onDeactivate`, `onServerTick`, `preventsFallDamage` überschreiben.
   Weitere Hooks (alle nur Server, nur während die Toggle-Power aktiv ist):
   - `onAttackEntity(player, target)`: Spieler schlägt ein Lebewesen im Nahkampf. Rückgabe `true` = die Power übernimmt den Angriff
     (Vanilla-Angriff entfällt, kein doppelter Schaden), `false` = Vanilla läuft weiter. Beispiel: `RasenganPower`.
   - `PowerManager.endActive(player, reason)`: die Power beendet sich selbst (Cooldown und Sync laufen wie bei der Taste).
     Gründe: `DeactivationReason.COMPLETED` (Zweck erfüllt) oder `EXPIRED` (abgelaufen).
   - `PowerManager.getActiveTicks(player)`: wie lange die Power schon läuft (für Zeitlimits oder Aufladen).
   - `onActivateKeyReleased(player)`: G wurde losgelassen (Halten/Loslassen, z. B. Kamehameha). Der Client muss das melden: in `ClientForgeEvents`
     `PowerReleasePacket` senden, sobald `ACTIVATE_POWER_KEY.isDown()` falsch wird (wie `kamehamehaKeyDown`).
   - `getCooldownTicksFor(player, reason)`: eigener Cooldown beim Beenden (Standard = fester Cooldown; Kamehameha: kurz beim Abbruch des Aufladens,
     nach Ladegrad nach dem Schuss). Wird vom `PowerManager` vor `onDeactivate` abgefragt.
2. **Registrieren** in `ModPowers.register()`: `PowerRegistry.register(new KamehamehaPower());`
   (vor den Platzhaltern; `PLACEHOLDER_COUNT` ggf. verkleinern oder auf 0 setzen; bei Rasengan 3 → 2, bei Telekinesis 2 → 1, bei Kamehameha 1 → 0).
3. **Texte** in `de_de.json` und `en_us.json`: `"power.animepowers.kamehameha": "Kamehameha"`.
4. **Symbol** `src/main/resources/assets/animepowers/textures/gui/power/kamehameha.png` (32x32 PNG).
5. **Optik (nur nötig, wenn die Power etwas an Spielern zeigt):** Client-Klasse mit Animation schreiben und in
   `ClientSetup.onClientSetup` eine Zeile ergänzen: `ClientPowerVisuals.register(id, handler)`.
   Vorbild: `ClientRasenganState` (Zustand/Animation/Partikel), `RasenganLayer` (Render-Layer an der Hand, in `ClientSetup.onAddLayers`
   anmelden), `RasenganRenderer` (selbst gezeichnete Kugel) und `RasenganFirstPerson` (Ego-Ansicht).

Cooldown, Wheel-Segment, HUD, Speichern, Netzwerk-Sync und Wechsel-Logik sind automatisch dabei.

## Taste halten / loslassen und Server-Tick ohne Toggle (Beispiel: Telekinesis)

Eine Power muss kein Toggle sein: `super(path, 0, false, farbe)` ruft bei G nur `onActivate(player)` auf (kein Cooldown, kein "aktiv"-Zustand).
Der Rest ist eigener Server-Zustand in der Power (Telekinesis: `HOLDS`, Hold-Objekt je Spieler) und wird in einem Forge-Event-Subscriber
getickt (`server/TelekinesisEvents`: `PlayerTickEvent`, Logout, Tod, `ServerStoppingEvent` zum Aufräumen).
Ist zusätzlich "Taste losgelassen" nötig (kurz tippen vs. halten), meldet der Client das mit einem leeren Client→Server-Paket
(`TelekinesisReleasePacket`, gesendet in `ClientForgeEvents`, sobald `ACTIVATE_POWER_KEY.isDown()` falsch wird); die Dauer misst der Server in Spielticks.
Sichtbares am besten mit Vanilla-Entities und Server-Partikeln (`ServerLevel.sendParticles`) lösen: dann braucht es kein Client-Netzwerk.
Wird dabei etwas an Entities geändert (Schwerkraft, KI), per `getPersistentData()` merken und beim Laden zurücksetzen (`EntityJoinLevelEvent`).
Neue Pakete in `ModNetwork.register()` eintragen und `PROTOCOL_VERSION` erhöhen.
