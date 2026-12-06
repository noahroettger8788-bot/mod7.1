# KAMEHAMEHA – Übergabe (Durchgang 2)

**Update 1.7.1 (Bugfix nach Nutzermeldung, ebenfalls ungetestet/unkompiliert):** Beim Halten von G brach das Aufladen nach ca. 0,5 s ab. Vermutete Ursache
(aus Wissen über Minecraft, nicht im Spiel verifiziert): Die Tasten-Wiederholung des Betriebssystems löst weitere `consumeClick()`-Klicks aus, jeder sendete
ein `ActivatePowerPacket`, und der `PowerManager` schaltete die aktive Toggle-Power per Toggle wieder aus (Abbruch). Fix in `ClientForgeEvents`: Solange
`kamehamehaKeyDown` gesetzt ist (Taste seit dem gemeldeten Druck nicht losgelassen), werden weitere Klicks ignoriert. Betrifft nur Kamehameha. Bitte testen:
G halten > 1 s muss aufladen, ohne abzubrechen.

Stand: Version 1.7.1 (Durchgang 2 Basis: 1.7.0) (`gradle.properties`). Basis war `AnimePowers-Forge-1_20_1-v1_6_0-kamehameha-wip.zip` (Durchgang 1).

## ⚠ Was tatsächlich geprüft wurde (und was NICHT)

| Prüfung | Ergebnis |
|---|---|
| `gradle build` / Kompilierung gegen Forge 47.4.10 | **NICHT möglich und NICHT gemacht.** Die Arbeitsumgebung hat nur einen Proxy; `maven.minecraftforge.net`, `repo.maven.apache.org`, `services.gradle.org`, `libraries.minecraft.net`, `maven.parchmentmc.org` u.a. antworten mit 403 (verifiziert mit curl). Installiert sind Java 21 und Gradle 8.14.3, nicht Java 17 / Gradle 8.1.1. Es gibt keine Minecraft-/Forge-Jars auf dem Rechner. |
| `javac` ohne Minecraft-Klassen | Gemacht: gefiltert auf Fehler, die NICHT „cannot find symbol / package does not exist“ sind. Dabei wurde ein **echter Fehler gefunden und behoben**: `TelekinesisPower` hat schon eine *statische* Methode `onKeyRelease(ServerPlayer)`, die mit einer neuen Instanzmethode gleichen Namens in `Power` kollidiert hätte. Der neue Hook heißt deshalb `onActivateKeyReleased`. Danach keine weiteren Nicht-Symbol-Fehler. Das beweist **keine** Typ-/API-Korrektheit (875+ „cannot find symbol“ wegen fehlender Minecraft-Klassen sind erwartet). |
| Prüfung aller Kamehameha-APIs gegen 1.20.1 (Mojang-Mappings) | Nur **aus dem Gedächtnis** gegen mein Wissen geprüft, nicht gegen echte Jars. Ergebnis siehe unten („API-Review“). |
| Im Spiel getestet (Einzelspieler, Server, Multiplayer) | **Nein.** Nichts davon wurde je gestartet. |
| Optik (Renderer, Posen, Partikel) gesehen | **Nein.** |

**Schritt 1 des nächsten Claude / des Entwicklers: `gradle build` mit Java 17 (Gradle 8.1.1, siehe `.github/workflows/build.yml`; der GitHub-Workflow baut bei jedem Push) und Compilerfehler beheben.**

### API-Review (aus dem Gedächtnis, ungeprüft gegen echte Jars)
Folgende Aufrufe halte ich für 1.20.1/Mojang korrekt, **sicher bin ich nicht**:
- `DustParticleOptions(org.joml.Vector3f, float)` (JOML seit 1.19.3), `ServerLevel.sendParticles(ParticleOptions, x,y,z, count, dx,dy,dz, speed)`.
- `SoundEvents.WARDEN_SONIC_CHARGE / WARDEN_SONIC_BOOM / BEACON_AMBIENT / BEACON_DEACTIVATE / BEACON_POWER_SELECT / CONDUIT_DEACTIVATE / GENERIC_EXPLODE / EXPERIENCE_ORB_PICKUP / PLAYER_LEVELUP`.
- `ParticleTypes.FLASH / POOF / EXPLOSION / END_ROD / ELECTRIC_SPARK`.
- `AABB.clip(Vec3, Vec3)` → `Optional<Vec3>`, `AABB.contains(Vec3)`, `Entity.isPassengerOfSameVehicle(Entity)`, `MobEffects.MOVEMENT_SLOWDOWN`, `ServerPlayer.serverLevel()` (in 1.20.1 vorhanden, ab 1.20.2 nicht mehr), `DamageSources.playerAttack`.
- Neu in Durchgang 2 (**höheres Risiko, bitte zuerst prüfen**):
  - `RenderLevelStageEvent` (`Stage.AFTER_PARTICLES`, `getPoseStack()`, `getCamera()`, `getPartialTick()`) in Forge 47.4.10.
  - `Minecraft.renderBuffers().bufferSource()` + `BufferSource.endBatch(RenderType)`.
  - `mc.options.getCameraType().isFirstPerson()`, `Entity.getPosition(float)`, `getViewVector(float)`, `getEyePosition(float)`.
  - `VertexConsumer.normal(Matrix3f, float, float, float)` und `PoseStack.Pose.normal()` (Matrix3f) – derselbe Aufruf wie in `RasenganRenderer`.
- Falls ein Name nicht stimmt, ist die Korrektur sehr wahrscheinlich eine Zeile.

## Was jetzt implementiert ist (Code existiert, ungetestet)

**Halten/Loslassen (Aufgabe 2a):**
- **G drücken** → `PowerManager.onActivateKey` (unverändert) startet die Toggle-Power → Aufladen. `KamehamehaPower` zählt pro Server-Tick `Shot.charge` hoch.
- **G loslassen** → `ClientForgeEvents` sendet neues `PowerReleasePacket` (Client→Server, ohne Daten) → `PowerManager.onReleaseKey` → neuer Hook `Power.onActivateKeyReleased` → `KamehamehaPower`:
  - Ladung < `MIN_CHARGE_TICKS` (20): Abbruch ohne Schuss, Actionbar-Meldung, kurzer Cooldown.
  - sonst Abschuss; Ladegrad `f = (charge-20)/(80-20)` auf 0..1 begrenzt.
- Ladegrad bestimmt (Linear zwischen Min/Max, alles Konstanten oben in `KamehamehaPower`): Strahldauer 20→36 Ticks, Reichweite 18→40 Blöcke, Treffer-Radius 0,6→1,1, Schaden pro Treffer 2→4, Cooldown 200→500 Ticks (10→25 s).
- Sicherheitsnetz: wird G nie als losgelassen gemeldet (Paketverlust), feuert die Power nach `MAX_CHARGE_TICKS` (140) selbst.
- Erneutes G während Aufladen/Strahl bricht ab (Verhalten des PowerManager, `PLAYER`).
- Rückmeldung: Ton bei Mindestladung (Tick 20), Ton + Flash bei voller Ladung (Tick 80).
- `ModNetwork.PROTOCOL_VERSION` 5 → **6**.

**Abbruch mit kürzerem Cooldown (2b):** Ging **ohne Umbau des bestehenden Verhaltens**: `Power` bekam eine Methode `getCooldownTicksFor(player, reason)` mit Standard = `getCooldownTicks()`; `PowerManager.deactivate` fragt sie vor `onDeactivate` ab. Für Fire Wings, Rasengan, Telekinesis ergibt sich dadurch exakt derselbe Wert wie vorher. Kamehameha liefert 40 Ticks (2 s), wenn nicht gefeuert wurde (Loslassen zu früh, G erneut beim Laden, Powerwechsel, Zuschauermodus), sonst den ladegradabhängigen Wert. Tod/Logout bleiben still (kein Cooldown), wie zuvor.

**Optik (2c) – teilweise:**
- **Energiekugel** und **Strahl** werden jetzt auf dem Client gezeichnet (`client/KamehamehaRenderer`): Kugel vor der Hüfte beim Aufladen (wächst mit der Ladung, nutzt `RasenganRenderer`), beim Schuss drei ineinander liegende, scrollende, leuchtende Röhren mit Textur `kamehameha_beam.png` plus Kugel an der Mündung und Leuchten am Einschlagpunkt. Der Client macht denselben Raycast wie der Server (Strahl endet an Wänden), Länge/Dicke/Dauer kommen aus dem Ladegrad.
- **Multiplayer:** Neues Paket `KamehamehaFirePacket` (Server→Client, UUID + Ladegrad, `TRACKING_ENTITY_AND_SELF`). Das Aufladen selbst braucht kein Paket (Beginn über das vorhandene `PowerStatePacket`, der Client zählt Ticks selbst).
- **Ego-Ansicht:** Dieselbe Weltzeichnung funktioniert auch in der 1. Person (Kugel auf Hüfthöhe vor dem Spieler, Strahl auf 50 % Dicke, damit er nicht das ganze Bild füllt). Die Vanilla-Hand in der Ego-Ansicht ändert sich nicht.
- **Arm-Pose:** weiterhin Vanilla-Posen (`KamehamehaPoseHandler`), aber jetzt je Phase: Aufladen `BRUSH` (Arme leicht nach vorn, Hände vor der Hüfte, Kugel dazwischen), Strahl `CROSSBOW_HOLD`.
- **Bewusst NICHT umgesetzt: eigene Armwinkel** (Hände seitlich an der Hüfte, Stoßbewegung). Gründe: Zwischen `setupAnim` und dem Zeichnen des Körpers gibt es in Forge 1.20.1 keinen Event, an dem man Winkel überschreiben könnte; `RenderPlayerEvent.Pre` läuft davor, `setupAnim` überschreibt dann alles. Echte Optionen: Mixin auf `HumanoidModel.setupAnim`, Access Transformer + eigenes Modell, oder Forges `ArmPose.create(...)`/`IArmPoseTransformer` (Enum-Erweiterung; ich bin mir nicht sicher, wie das in 1.20.1 genau registriert wird, nicht geprüft). Wurde nicht versucht, weil ungetestet zu riskant.
- **Als RenderLayer wie bei `RasenganLayer`: nicht gemacht.** Stattdessen Weltzeichnung in `RenderLevelStageEvent` (siehe oben); das deckt 3. Person (alle Spieler) und Ego mit einer Codestelle ab. Nachteil: Die Kugel hängt nicht an einem Modellteil, sondern an einer berechneten Position vor der Hüfte; bei Sprint, Bücken (angenähert) oder starker Körperdrehung kann sie leicht neben den Händen liegen.

**Balance / Netzwerklast (2d):**
- Strahl-Partikel vom Server drastisch reduziert: alle 4 Ticks, nur alle 4 Blöcke (früher alle 2 Ticks, alle 1,5 Blöcke, 3 Pakete je Schritt). Ladephase: Kern 1 + Dust alle 2 Ticks + 1–3 einströmende Partikel statt 2 + 5 + 3 + 2–5 pro Tick.
- Schaden: früher fest 4 × 6 = max. 24; jetzt 4 × 2 = 8 (Mindestladung) bis 8 × 4 = 32 (volle Ladung, nur bei Dauertreffer; Rüstung/Schutz greifen über `playerAttack`). Cooldown 10–25 s statt fix 20 s. **Alles ungetestet; Zahlen sind Schätzungen.**

## Geänderte / neue Dateien (alles unter `src/main/...`, falls nicht anders angegeben)

Neu:
- `java/com/animepowers/network/PowerReleasePacket.java` (C→S, „G losgelassen“, allgemein)
- `java/com/animepowers/network/KamehamehaFirePacket.java` (S→C, Ladegrad beim Abschuss)
- `java/com/animepowers/client/KamehamehaRenderer.java` (Kugel + Strahl, `RenderLevelStageEvent`)
- `resources/assets/animepowers/textures/entity/kamehameha_beam.png` (64×32, erzeugt von `tools/gen_kamehameha_beam.py`)
- `tools/gen_kamehameha_beam.py`

Geändert:
- `power/KamehamehaPower.java` (komplett neu geschrieben: Zustand pro Spieler `Shot`, Halten/Loslassen, Ladegradformeln, öffentliche Positionsformeln `chargeCenter`/`muzzle`, `getCooldownTicksFor`)
- `power/Power.java` (neue Hooks `onActivateKeyReleased`, `getCooldownTicksFor`, beide mit wirkungslosem Standard)
- `server/PowerManager.java` (`onReleaseKey`; `deactivate` nutzt `getCooldownTicksFor` – Standard liefert denselben Wert wie vorher)
- `network/ModNetwork.java` (2 Pakete, Protokoll 6)
- `client/ClientKamehamehaState.java` (Map mit `Anim`: age/firing/frac/fireAge statt Set), `client/KamehamehaPoseHandler.java` (Pose je Phase), `client/ClientForgeEvents.java` (Loslassen melden)
- `lang/de_de.json`, `lang/en_us.json` (`message.animepowers.kamehameha.too_weak`)
- `README.md`, `ADDING_A_POWER.md`, `gradle.properties` (Version 1.7.0), `KAMEHAMEHA_HANDOFF.md`

Nicht angefasst: Fire Wings, Rasengan, Telekinesis (inkl. `TelekinesisReleasePacket`), Capability, Wheel, HUD, `ClientSetup` (der Renderer meldet sich selbst über `@Mod.EventBusSubscriber` an).

## Technische Entscheidungen
- **Zustand statt `getActiveTicks`:** Wegen Halten/Loslassen hängt der Strahlbeginn von der Loslass-Zeit ab, daher `Map<UUID, Shot>` in `KamehamehaPower`. Aufräumen in `onDeactivate` (auch bei Tod/Logout, die der Manager dort hindurchleitet) und defensiv in `onLogin`; fehlt der Zustand, beendet `onServerTick` die Power sauber.
- **Neues allgemeines `PowerReleasePacket`** statt `TelekinesisReleasePacket` zu verändern (Telekinesis bleibt unberührt). Der Client meldet das Loslassen nur, wenn zum Drücken Kamehameha gewählt war.
- **Strahl/Kugel clientseitig gerendert**, Schaden/Raycast/Entscheidung nur auf dem Server. Client und Server benutzen dieselben öffentlichen Formeln (Reichweite, Radius, Dauer, Positionen). Die Strahlzeit zählt der Client ab Paketempfang, daher können Strahlende und Server-Schaden um Latenz/1–2 Ticks abweichen.
- **Weltzeichnung statt Layer** (siehe oben). Render-Typ `entityTranslucentEmissive` wie beim Rasengan (dass er keine Tiefe schreibt und ohne Culling zeichnet, ist eine Annahme aus dem Gedächtnis).
- **Server-Partikel bleiben als Fallback/Ergänzung** (wenig), falls das Rendern nicht funktioniert.
- `org.joml.Vector3f` für Dust, `playerAttack`-Schadensquelle wie Rasengan.

## Bekannte Probleme / Risiken (vermutet, nicht bestätigt)
- **Kompilierung ungeprüft** (siehe oben). Höchstes Risiko: `RenderLevelStageEvent`-/Buffer-API in `KamehamehaRenderer`.
- **Renderer:** Ob `poseStack` in `AFTER_PARTICLES` wirklich nur Kamerarotation enthält (dann stimmt `translate(-cam)`), ob `endBatch(RenderType)` die Röhren sichtbar zeichnet, ob Textur-Wiederholung (`GL_REPEAT`) beim Scrollen greift und wie es mit Shader-Packs/Fabulous-Grafik aussieht, ist unbekannt. Möglich: Strahl unsichtbar, falsch versetzt oder flackernd.
- **Late Joiner:** Wer einen schießenden Spieler erst während des Strahls sieht (`StartTracking`), bekommt nur „aktiv“ (Kugel-Zustand), nicht das Fire-Paket → sieht den Strahl dieses einen Schusses nicht (nur Server-Partikel). Kurzer Effekt, aber nicht behoben. Gleiches nach Dimensionswechsel während des Schusses.
- **Strahlende auf dem Client:** Bricht der Server den Strahl vorzeitig ab (G erneut, Tod, Powerwechsel), kommt `PowerStatePacket(active=false)` → Strahl verschwindet sofort ohne Ausblenden.
- Arm-Pose ist Vanilla (`BRUSH`/`CROSSBOW_HOLD`), nicht die echte Kamehameha-Haltung; Kugel kann bei Bücken/Drehen leicht neben den Händen liegen.
- Taste halten + Bildschirm öffnen (Inventar) → Vanilla setzt die Taste zurück → Loslassen wird gemeldet → Schuss (falls Mindestladung erreicht). Gewollt/unbemerkt, nicht getestet.
- Slowness V ist ein Platzhalter für „steht beim Aufladen“; Springen bleibt möglich.
- Werte (Schaden, Dauer, Cooldown, Reichweite, Radius) und Partikeldichte sind ungetestet; Netzwerklast nicht gemessen.
- Treffer-Randfälle (Spieler direkt an der Wand, Ziele sehr nah an der Mündung) nicht durchdacht.

## Nächste Schritte (Reihenfolge)
1. **`gradle build`** (Java 17), Compilerfehler beheben (zuerst `KamehamehaRenderer`).
2. Im Spiel testen (Einzelspieler, dann Dedicated Server + 2 Clients): Halten lädt auf? Kugel sichtbar, wächst? Loslassen < 1 s bricht ab (2 s Cooldown, Meldung)? Schuss ab 1 s: Strahl sichtbar für alle, Länge/Dicke steigen mit Ladung, endet an Wänden, trifft Mobs/Spieler? Cooldown im HUD? Rasengan/Fire Wings/Telekinesis unverändert (Taste, Cooldown)? Wheel mit 4 Segmenten?
3. Optik justieren: Konstanten oben in `KamehamehaRenderer` (Radien, Scroll, Alpha-Röhren), `CHARGE_FORWARD/HEIGHT` in `KamehamehaPower`; Balance in den Konstanten oben in `KamehamehaPower`.
4. Late-Joiner-Fall: bei `StartTracking` zusätzlich Fire-Paket nachsenden (Zustand liegt in `Shot`, braucht dafür einen kleinen Zugriff aus `PowerManager`/`KamehamehaPower`).
5. Optional: eigene Armwinkel (Mixin/AT/`ArmPose.create`), Ego-Hand, Kamera-Shake, eigene Sounds (`sounds.json` + .ogg), Treffer unterbrechen das Aufladen.
