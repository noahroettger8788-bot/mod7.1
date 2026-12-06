# Anime Powers (Minecraft 1.20.1, Forge 47.4.10) – Version 1.7.1 (Kamehameha mit Halten/Loslassen, ungetestet, siehe KAMEHAMEHA_HANDOFF.md)

Fähigkeiten über ein **Power Wheel** wählen und mit einer Taste aktivieren. Aktuell enthalten: **Fire Wings**, **Rasengan**, **Telekinesis** und **Kamehameha**
(Kamehameha ist **noch nie kompiliert oder im Spiel getestet**, siehe unten).

## Bedienung

| Taste (Standard) | Funktion |
|---|---|
| **R** (halten) | Power Wheel öffnen, Maus zu einem Segment bewegen, **loslassen = Power gewählt**. Kurzes Antippen: Rad bleibt offen, Segment **anklicken**. Esc schließt. |
| **G** | Gewählte Power an/aus (Fire Wings: Flügel an, nochmal drücken = aus, danach 3 s Cooldown. Rasengan: Kugel in der rechten Hand, nochmal drücken = abbrechen). **Telekinesis:** Block/Mob greifen, kurz drücken = loslassen, gedrückt halten = wegschleudern (siehe unten) |

Alle Tasten sind in den Minecraft-Steuerungseinstellungen unter „Anime Powers“ änderbar.
Unten links zeigt ein HUD die gewählte Power, ihren Status (Bereit / Aktiv) und den Cooldown.
Ohne gewählte Power erscheint beim Drücken von G eine kurze Meldung. Die Auswahl wird mit dem Spieler gespeichert
(bleibt nach Neustart und Respawn erhalten). Fire Wings: Leertaste hoch, Shift runter, Strg = schneller.

### Rasengan

Power Wheel: Rasengan wählen, **G** drücken: der rechte Arm hebt sich nach vorn und in der Hand bildet sich eine kleine, leuchtende
Wirbelkugel (weißer Kern, blaue durchscheinende Hülle, viele feine Wirbellinien; für alle Spieler sichtbar, auch in der Ego-Ansicht). Die Kugel kommt ohne Partikel aus.
Der **nächste Nahkampf-Treffer** auf ein Lebewesen entlädt sie: 12 Schaden (6 Herzen), starker Rückstoß in Blickrichtung,
weiße Spiral- und Ring-Partikel, Sound. Es werden keine Blöcke zerstört und kein Feuer gelegt. Danach 8 s Cooldown.
Trifft man nicht, verschwindet die Kugel nach 10 s (Cooldown beginnt trotzdem). Erneutes **G**, Powerwechsel, Tod,
Server verlassen oder Zuschauermodus beenden sie sauber. Werte: Konstanten oben in `power/RasenganPower.java` (Schaden, Cooldown, Rückstoß). Optik anpassbar:
`client/RasenganRenderer.java` (Kugelgröße `RADIUS_WORLD`/`RADIUS_FIRST_PERSON`, Schichten, Pulsieren, Wackeln),
`client/RasenganLayer.java` (Position in der Hand), `client/RasenganFirstPerson.java` (Position in der Ego-Ansicht),
`client/RasenganPoseHandler.java` (Arm-Pose), `client/ClientRasenganState.java` (Drehgeschwindigkeit `SPIN_PER_TICK`, Summen-Lautstärke).
Die Textur `textures/entity/rasengan.png` wird von `tools/gen_rasengan_texture.py` erzeugt (Python, numpy, Pillow; optional).

### Fire Wings: Flug-Haltung

Solange die Flügel aktiv sind und der Spieler in der Luft fliegt, gibt es keine Lauf-Animation mehr: Beine gestreckt und zusammen, Arme locker
am (geneigten) Körper, dazu sanftes Schweben und die Körperneigung. Am Boden, im Wasser, mit Elytra, beim Schwimmen, Schleichen und Schlafen gilt Vanilla.
Code: `client/FlightPoseHandler.java` (Konstanten `HOVER_AMPLITUDE`, `HOVER_SPEED`, `PIVOT_Y`).

### Telekinesis

Power Wheel: Telekinesis wählen (lila). Es gibt **keine Aktivierung und keine kreisenden Blöcke** mehr, **G** wirkt direkt auf das, was man anschaut:

- **G** auf einen Block oder ein Lebewesen (Mob) gerichtet (bis 24 Blöcke): **nur dieses eine Ziel** schwebt vor dem Spieler und folgt dem Blick. Ein Block wird dafür wirklich
  aus der Welt genommen (vanilla Fallender Block ohne Schwerkraft), ein Mob wird mit normaler Kollision bewegt (seine KI ist solange aus). Vor Wänden bleibt das Ziel stehen.
- **G kurz drücken** (unter 0,5 s), während etwas schwebt: loslassen. Ein **Block wird direkt dort platziert**, wo er gerade schwebt (ist die Stelle belegt, am nächsten freien Platz Richtung Spieler,
  sonst fällt er normal). Ein **Mob fällt** einfach (normaler Fallschaden).
- **G gedrückt halten** (ab 0,5 s): das Ziel wird in Blickrichtung **weit weggeschleudert** (ca. 12 Ticks ohne Schwerkraft, danach Flugbahn; ein Block wird beim Landen gesetzt wie jeder Fallende Block).

Nicht greifbar: Luft, Flüssigkeiten, Blöcke mit Block-Entity (Truhen, Schilder ...), Türen, Betten, hohe Pflanzen, Feuer, Bedrock & Co., Spieler, Enderdrache, Mobs mit Passagier oder auf einem Reittier.
Blöcke nur dort, wo man bauen darf (kein Abenteuermodus, kein Spawnschutz). Beim Powerwechsel, Tod, Logout und Serverstopp wird alles sauber freigegeben (Schwerkraft/KI zurück);
nach einem Absturz setzt das Neuladen gehaltene Ziele zurück. Der Server entscheidet alles; der Client meldet nur Drücken und Loslassen von G.
Werte: Konstanten oben in `power/TelekinesisPower.java` (Reichweite `REACH`, Tipp-/Halte-Schwelle `THROW_HOLD_TICKS`, Wurfgeschwindigkeit `THROW_SPEED`, Flugzeit `THROW_FLIGHT_TICKS`, Halteabstand, Weichheit `FOLLOW`).
Symbol: `tools/gen_telekinesis_textures.py`.

### Kamehameha (Version 1.7.1, weder kompiliert noch im Spiel getestet)

Power Wheel: Kamehameha wählen (blau). **G gedrückt halten** = aufladen (Spieler stark verlangsamt, Arme vor der Hüfte, vor dem Körper wächst eine blau-weiße
Energiekugel, Energie strömt ein, Summen mit steigender Tonhöhe; ein Ton meldet „Mindestladung erreicht“ nach 1 s und „voll“ nach 4 s).
**G loslassen** = abfeuern. Zu früh losgelassen (unter 1 s) = Abbruch ohne Schuss mit nur 2 s Cooldown. Der Ladegrad (1 s bis 4 s) bestimmt:

| | Mindestladung (1 s) | volle Ladung (4 s) |
|---|---|---|
| Strahldauer | 1,0 s | 1,8 s |
| Reichweite | 18 Blöcke | 40 Blöcke |
| Schaden pro Treffer (alle 5 Ticks) | 2 (1 Herz) | 4 (2 Herzen) |
| Cooldown nach dem Schuss | 10 s | 25 s |

Der Strahl folgt dem Blick, endet an der ersten Wand, durchschlägt Lebewesen, leichter Schub, keine Blockzerstörung, kein Feuer. Erneutes **G** während des Strahls
bricht ihn ab. Kugel und Strahl werden auf allen Clients selbst gezeichnet (`client/KamehamehaRenderer`, 3. Person und Ego-Ansicht), der Server sendet nur wenige
Zusatzpartikel. Arm-Pose: Vanilla-Posen (Aufladen `BRUSH`, Strahl `CROSSBOW_HOLD`), keine eigenen Armwinkel. Werte: Konstanten oben in `power/KamehamehaPower.java`.
Textur: `tools/gen_kamehameha_beam.py`, Symbol: `tools/gen_kamehameha_icon.py`. **Geprüft, offene Punkte und nächste Schritte: `KAMEHAMEHA_HANDOFF.md`.**

## Struktur

- `power/` Power-Basisklasse, Registry, `ModPowers` (hier werden Powers registriert), Fire Wings, Rasengan
- `capability/` dauerhaft gespeicherte Auswahl (Forge-Capability)
- `server/PowerManager` Auswahl, Aktivierung, Cooldowns, Sync (serverseitig)
- `network/` Pakete (`ActivatePowerPacket`, `SelectPowerPacket`, `PowerStatePacket`, `PowerSyncPacket`, `TelekinesisReleasePacket`, `PowerReleasePacket`, `KamehamehaFirePacket`)
- `client/` Power Wheel, HUD, Tasten, Optik der Fire Wings, des Rasengan und des Kamehameha (Telekinesis nutzt nur Vanilla-Entities und Server-Partikel)

Neue Power hinzufügen: siehe `ADDING_A_POWER.md`.

## JAR über GitHub bauen

1. Neues Repository auf GitHub erstellen.
2. Den **Inhalt** dieses Ordners hochladen (inkl. des versteckten Ordners `.github`).
3. Tab **Actions** öffnen: der Workflow "Build Anime Powers" startet automatisch (sonst: "Run workflow").
4. Wenn er grün ist: Workflow-Lauf anklicken, unten bei **Artifacts** `animepowers-jar` herunterladen.
5. ZIP entpacken: `animepowers-<Version>.jar` in den `mods`-Ordner von Minecraft 1.20.1 mit Forge 47.4.10 legen.

## Lokal bauen

Java 17 und Gradle 8.1.1 installieren, dann: `gradle build`. Die JAR liegt in `build/libs/`.
