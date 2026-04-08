# Ausarbeitung

## Inhaltsverzeichnis

1. [Projektidee](#projektidee)
2. [Regeln des Spiels](#regeln-des-spiels)
3. [Multithreading Charakter des Spiels](#multithreading-charakter-des-spiels)
4. [Requirements](#requirements)
5. [Test- und CI-Pipeline](#test--und-ci-pipeline)
6. [Qualitätsmanagement (QM)](#qualitätsmanagement-qm)
7. [Designpatterns und Architekturmuster](#designpatterns-und-architekturmuster)
8. [Wiederverwendung von Software (SE-II Einordnung mit Codebelegen)](#wiederverwendung-von-software-se-ii-einordnung-mit-codebelegen)
9. [Verlässlichkeit](#verlässlichkeit)
10. [Quellen](#quellen)

## Projektidee

MicroTron ist ein Echtzeit-Top-Down-Spiel im Stil von Tron-Lightcycles. Das Spiel kann im Singleplayer oder Multiplayer gespielt werden und kombiniert schnelles Ausweich-Gameplay mit Item-Mechaniken, Teamspiel und Bot-Unterstützung.

Der zentrale Spielgedanke ist einfach: Jede Bewegung hinterlässt einen Trail, der zur Gefahr wird. Wer gegen einen gegnerischen Trail oder gegen den Rand der Karte fährt, stirbt. Daraus entsteht ein taktisches Spiel aus Positionierung, Reaktion und Risiko-Management.

Der Projektumfang geht über den reinen Kernmechanismus hinaus und umfasst:
- mehrere Spielmodi,
- konfigurierbare Lobby (Modus, Teams, Eingabeprofile, Skins und Bot-Setup),
- Tastatur- und Controller-Steuerung,
- Bot-Gegner mit Schwierigkeitsstufen,
- Ingame-Shop und Inventar,
- persistente Spielerprogression (Coins, Unlocks, aktive Cosmetics),
- encrypted game save (AES-verschlüsselte Save-Datei),
- Thread-Sicherheit in der Spielsimulation (thread-safe Collections und atomare Zugriffe).

## Regeln des Spiels

### Grundprinzip

Jeder Spieler steuert ein Motorrad in einer Arena. Das Motorrad bewegt sich kontinuierlich, also ohne Raster; Richtungswechsel sind nur in 90-Grad-Schritten möglich. Hinter dem Motorrad entsteht ein Trail.

Kollisionen:
- Kollision mit Wand: Spieler stirbt.
- Kollision mit gegnerischem Trail: Spieler stirbt.
- Kollision mit eigenem Trail: Spieler stirbt.
- Kollision mit Team-Trail: kein Tod (Friendly-Trail ist erlaubt).

### Spielmodi

Es gibt genau vier Modi:
1. Singleplayer (SOLO_SURVIVAL)
2. Multiplayer Last Survivor (MULTIPLAYER_LAST_SURVIVOR)
3. Multiplayer Timed (MULTIPLAYER_TIMED)
4. Multiplayer Kills (MULTIPLAYER_KILLS)

Regelunterschiede:
- Singleplayer: Ziel ist maximale Überlebenszeit.
- Last Survivor: letzte überlebende Person oder letztes überlebendes Team gewinnt.
- Timed: Spiel endet nach Ablauf einer konfigurierten Zeit; höchste Killzahl gewinnt.
- Kills: Spiel endet bei Erreichen eines konfigurierten Kill-Ziels.

### Trail-Regeln

- Singleplayer: Trail ist unendlich (kein Trimming).
- Multiplayer: Trail wird auf feste Länge begrenzt und dynamisch getrimmt.

### Items

Im Spiel existieren drei Itemtypen:
1. Shield Item
2. Slow Field Item
3. Freeze Field Item

Wirkung:
- Shield: Eine Kollision mit Trail wird einmalig absorbiert.
- Slow Field: Gegner im Feld werden für verlangsamt. Dauer 6s
- Freeze Field: Gegner im Feld werden gestoppt. Dauer 2.5s

Spawn-Regeln:
- Singleplayer: nur Shield Items.
- Multiplayer: Shield, Slow und Freeze werden zufällig gespawnt.

### Ingame-Inventar: Regeln 

- Items werden pro Team bzw. pro Solo-Spieler in einem FIFO-Inventar gespeichert.
- Das zuerst eingesammelte Item wird zuerst benutzt.
- Bei Teaminventar kann immer nur genau ein Spieler ein Item claimen (atomarer Zugriff).

### Respawn- und Schutzregeln

Respawn findet nur in Timed- und Kills-Modi statt:
- Respawn-Verzögerung: 2 Sekunden.
- Spawn-Protection: 1 Sekunde. (Während dieser Zeit ist der Spieler unverwundbar und kann keinen Trail erzeugen).
- Während Spawn-Protection wird kein Trail erzeugt.

Im Last-Survivor- und Singleplayer-Modus gibt es keinen Respawn.

### Coins und AFK-Regel

- Coins werden über aktive Spielzeit im Match vergeben.
- Es werden 10 Coins pro aktiver Spielminute gutgeschrieben (entspricht 1 Coin pro 6 Sekunden aktiver Eingabe).
- Die Coins sind pro Gerät persistent und können im Shop für Cosmetics oder Audio-Inhalte ausgegeben werden.
- AFK-Zeit (keine aktive Eingabe) wird nicht belohnt.

### Pause und Neustart

- ESC pausiert das Spiel.
- Fortsetzen erfolgt über einen 3-2-1-Countdown.
- Bei Game Over kann mit R neu gestartet werden.

## Multithreading Charakter des Spiels

### Thread-Übersicht

| Thread | Aufgabe | Notwendigkeit |
|---|---|---|
| JavaFX Application Thread | UI, Rendering, Overlays, Scene-Interaktion | Muss reaktionsschnell bleiben und darf nicht durch Spiellogik blockiert werden |
| GameLoop Thread | Hauptlogik mit fester Tickrate (144 TPS), Kollisionen, Moduslogik | Zentrale Echtzeit-Simulation |
| PlayerLoop-i Threads | Pro Spieler ein dedizierter Worker für Bewegungsupdate | Parallele Spielerupdates pro Tick |
| ItemSpawner Thread | Zeitgesteuertes Item-Spawning im Hintergrund | Entkoppelt Spawn-Timing von der Tick-Schleife |

### Gemeinsam genutzte Ressourcen und Schutz

| Ressource | Zugriff aus mehreren Threads | Schutzmechanismus |
|---|---|---|
| Player-Liste, Item-Liste, Zone-Listen | GameLoop, Renderer, Spawner | CopyOnWriteArrayList |
| Player-Worker-Liste | GameLoop + Lifecycle (Start/Stop) | synchronized (workerLock) |
| Team-Inventare | GameLoop, Renderer | ConcurrentHashMap |
| Item-Queue im Teaminventar | mehrere Spieler können gleichzeitig auslösen | ConcurrentLinkedQueue (claim/offer) |
| Item-Collection-Status | mehrere Spieler können dasselbe Item erreichen | AtomicBoolean mit CAS (tryCollect) |
| Trail-Daten pro Spieler | PlayerWorker + Renderer | ReadWriteLock + volatile Felder |
| Spielphase und Timer | GameLoop + Renderer | volatile Felder in GameState |
| Save-Daten (Coins/Unlocks) | mehrere Stellen im Spiel | synchronisierter Zugriff über SaveManager-Lock |

### Konsistenzstrategie

Der GameLoop startet pro Tick parallele Player-Updates und wartet anschließend auf alle Futures (Barrier-Synchronisation). Erst danach folgen Item-Collection, Item-Use und Kollisionen. Dadurch entsteht pro Tick ein konsistenter Zustand ohne Race Conditions zwischen Bewegungs- und Regelphase.

### Warum Multithreading hier essenziell ist

Ohne Nebenläufigkeit würden Rendering, Eingaben, Spawn-Logik und mehrere Spielerupdates auf einem Thread konkurrieren. Bei 144 TPS und bis zu 6 Spielern wäre eine flüssige Darstellung mit stabiler Eingabereaktion nicht mehr verlässlich erreichbar. Die gewählte Architektur trennt UI und Simulation sauber und macht Echtzeitspielbarkeit erst praktisch möglich.

### Thread-Erstellung und Startstrategie

- Das Spiel nutzt getrennte Threads für Hauptschleife, Item-Spawning und Spieler-Updates.
- Die Hauptschleife läuft kontinuierlich und steuert die Simulation mit fester Tickrate.
- Das Item-Spawning läuft im Hintergrund und ist vom eigentlichen Spieltick entkoppelt.
- Pro Spieler gibt es einen eigenen Worker, damit Bewegungen parallel berechnet werden können.
- Zusätzliche Aufgaben werden kontrolliert gestartet und nicht "nebenbei" erzeugt.

### Steuerung der Threads und Lebenszyklus

- Beim Beenden wird erst die Hauptschleife gestoppt, danach werden Spawner und Worker sauber beendet.
- In der Pausenphase wird die Schleife gezielt verlangsamt, um unnötige CPU-Last zu vermeiden.
- Das Timing ist so ausgelegt, dass die Zielrate von 144 TPS stabil gehalten wird.
- Unterbrechungen werden sauber verarbeitet, damit keine hängenden Threads zurückbleiben.
- Hintergrund-Threads blockieren das Beenden des Prozesses nicht.

### Datentransport und Nebenläufigkeitsmuster

| Muster | Umsetzung im Projekt | Nutzen |
|---|---|---|
| Producer-Consumer | `ItemSpawner` produziert Items asynchron, GameLoop konsumiert/verarbeitet | Entkoppelte Spawn-Zeiten ohne Blockade der Tick-Schleife |
| Barrier-Synchronisation | Pro Tick `submit(...)` je Spieler und danach `Future.get()` auf alle Tasks | Deterministischer Tick-Zustand vor Kollision/Item-Phase |
| Snapshot-Reads | `CopyOnWriteArrayList` für Player/Items/Zonen | Sichere Iteration trotz paralleler Änderungen |
| Shared-Queue-FIFO | `TeamInventory` mit `ConcurrentLinkedQueue` (`offer`/`claim`) | Teamweites Inventar bleibt atomar und fair (FIFO) |
| Atomare Event-Übergabe | `AtomicBoolean` (z. B. Item-Use, Item-Collect) | Kein Doppel-Auslösen bei gleichzeitigem Zugriff |

### Spezifische Gefahren und Gegenmaßnahmen

| Gefahr | Typischer Auslöser im Spiel | Gegenmaßnahme im Code |
|---|---|---|
| Check-then-act Race beim Item-Sammeln | Zwei Spieler überlappen dasselbe Item im selben Tick | `AtomicBoolean.compareAndSet(false, true)` in `Item.tryCollect()` |
| Doppel-Claim im Team-Inventar | Zwei Teammitglieder nutzen Item gleichzeitig | Atomarer `poll()` auf `ConcurrentLinkedQueue` in `TeamInventory` |
| Inkonsistente Listen-/Iterator-Zustände | Spawner schreibt, während Loop/Renderer iteriert | `CopyOnWriteArrayList` in `GameState` |
| Sichtbarkeitsfehler zwischen Threads | FX-Thread liest Zustand, GameLoop schreibt | `volatile`-Felder für Phase/Timer/Statuswerte |
| Inkonsistenter Trail-Read bei Parallelzugriff | Renderer liest, Worker schreibt Segmentdaten | `ReadWriteLock` + volatile Segment-Endpunkte im `Player` |
| Blockierte oder hängende Rest-Threads nach Stop/Restart | Alte Worker bleiben aktiv | Explizites Shutdown (`join`, `shutdownNow`) + Daemon-Threads |

Liveness-Probleme (Deadlock/Livelock/Starvation) werden durch kurze kritische Abschnitte, wenig Lock-Verschachtelung und klar getrennte Verantwortlichkeiten minimiert.

## Requirements



### Funktionale Requirements (FR)

| ID | Requirement (final erfüllt) | Verifizierbares Akzeptanzkriterium | Nachweis im finalen Stand |
|---|---|---|---|
| FR-01 | Das Spiel ist als Top-Down-UI mit JavaFX spielbar. | Das Spiel startet über `Launcher` und eine Matchrunde ist in der Main-Scene spielbar. | `Launcher`, `MainController`, `GameRenderer` |
| FR-02 | Es existieren die Szenen Startup, Lobby, Main, Inventory und Shop. | Alle fünf FXML-Dateien sind vorhanden und über Navigation erreichbar. | `Startup.fxml`, `Lobby.fxml`, `Main.fxml`, `Inventory.fxml`, `Shop.fxml`, `SceneNavigator` |
| FR-03 | In der Lobby kann zwischen Singleplayer und Multiplayer gewählt werden. | Beide Modi sind auswählbar und ändern Lobby-Verhalten (z. B. Spielerzahl/Teamsichtbarkeit). | `LobbyController.onSelectSingleplayer/onSelectMultiplayer` |
| FR-04 | Es werden genau vier Spielmodi unterstützt: `SOLO_SURVIVAL`, `MULTIPLAYER_LAST_SURVIVOR`, `MULTIPLAYER_TIMED`, `MULTIPLAYER_KILLS`. | `MatchMode` enthält exakt diese vier Konstanten. | `MatchMode`, `GameModeTest`, `MatchModeTest` |
| FR-05 | Für `MULTIPLAYER_TIMED` ist die Dauer konfigurierbar, für `MULTIPLAYER_KILLS` das Killziel. | Start ist erst nach Parameterauswahl möglich; Parameter werden an den Matchstart übergeben. | `LobbyController` (Time/Kill-Overlay), `MainController` |
| FR-06 | Multiplayer unterstützt 2 bis 6 Spieler. | Spielerzahl ist im MP auf [2..6] begrenzt. | `LobbyController` (`MIN_PLAYERS_MP=2`, `MAX_PLAYERS=6`) |
| FR-07 | Teamspiel wird auf faire Verteilung validiert (4 Spieler: 2/2, 6 Spieler: 3/3 oder 2/2/2). | Ungültige Teamverteilungen blockieren Matchstart mit Fehlermeldung. | `LobbyController.validateTeamDistribution` |
| FR-08 | Pro Spieler ist Eingabe per Tastatur, Controller oder Bot auswählbar. | Für jeden Slot kann Eingabetyp separat gewählt werden. | `LobbyController`, `InputController`-Implementierungen |
| FR-09 | Tastaturbelegung inkl. Item-Taste ist pro Spieler konfigurierbar; Konflikte werden verhindert. | Key-Dialog erkennt doppelte/konfliktäre Bindings und verhindert Übernahme bis zur Korrektur. | `LobbyController.collectKeyBindingConflicts` |
| FR-10 | Controller-Eingabe unterstützt D-Pad und Analogstick; Item-Nutzung über Button `_0` (Xbox: `A`, PlayStation: `Viereck`). | Richtungswechsel funktionieren über POV/X/Y-Achsen; Item-Use auf Button `_0` mit Rising-Edge-Logik. | `GamepadInputController` |
| FR-11 | Bot-Schwierigkeit ist einstellbar (`Easy`, `Regular`, `Hard`). | Lobby bietet drei Bot-Stufen; gewählte Stufe wird in Player-Config übernommen. | `BotDifficulty`, `LobbyController`, `BotDifficultyTest` |
| FR-12 | Spielgeschwindigkeit ist pro Runde wählbar (`Slow`, `Regular`, `Fast`). | Lobby bietet drei Speed-Stufen; gewählter Wert wird an Spielerkonfiguration übergeben. | `LobbyController.PlayerSpeed` |
| FR-13 | Items spawnen zufällig; im Singleplayer nur Shield, im Multiplayer alle drei Typen. | Spawn-Thread erzeugt im SP ausschließlich `ShieldItem`, im MP zufällig `Shield/Slow/Freeze`. | `ItemSpawner`, `ItemSpawnerPauseTest` |
| FR-14 | Item-Wirkungen sind korrekt: Shield absorbiert eine Trail-Kollision, Slow = 6s, Freeze = 2.5s. | Item-Effekte werden im Tick-Verlauf mit den definierten Dauern angewendet. | `GameEngine` (Effektkonstanten/-anwendung), `ItemTest` |
| FR-15 | Teaminventare arbeiten FIFO und vergeben Items konfliktfrei. | Bei parallelem Zugriff kann ein Item genau einmal geclaimed werden; Reihenfolge bleibt FIFO. | `TeamInventory`, `TeamInventoryTest`, `GameEnginePlayerThreadingTest` |
| FR-16 | Kollisionen mit Wänden und Trails werden in jedem Tick geprüft. | Tick-Zyklus enthält pro Tick Kollisionserkennung und Reaktion auf Treffer. | `GameEngine.tick/checkCollisions` |
| FR-17 | In Respawn-Modi respawnen tote Spieler nach 2s. | Respawn läuft nur in `TIMED/KILLS`; Respawn-Delay beträgt 2.0s. | `MatchMode`, `GameEngine` (`RESPAWN_DELAY_SECS=2.0`), `PlayerRespawnRaceTest` |
| FR-18 | Respawn beinhaltet 1s Spawn-Protection; währenddessen entsteht kein Trail. | Spawn-Protection ist aktiv nach Respawn, und Trail-Aufbau ist in dieser Phase deaktiviert. | `GameEngine` (`SPAWN_PROTECTION_SECS=1.0`), `Player.update` |
| FR-19 | Es gibt ein Live-HUD (Zeit/Killziel/Verbleibende Spieler) und ein Live-Leaderboard in Respawn-Modi. | HUD wird modeabhängig gerendert; Leaderboard erscheint in Respawn-Modi. | `GameRenderer.initLiveTimer` |
| FR-20 | Das Spiel ist pausierbar; Fortsetzen erfolgt per Countdown. | `ESC` pausiert/fortsetzt; Resume startet 3-2-1-Countdown vor `PLAYING`. | `MainController` (`registerEscHandler`, `startCountdown`) |
| FR-21 | Es gibt einen Shop mit Coins, Raritäten und kaufbaren Cosmetics/Audio-Inhalten. | Shop zeigt Katalogeinträge inkl. Preis/Rarity und erlaubt Kauf bei ausreichenden Coins. | `ShopController`, `Catalogs`, `ShopInventoryCatalogTest` |
| FR-22 | Es gibt ein Inventar mit gekauften Inhalten und toggelbaren Audio-Inhalten. | Inventar zeigt Besitzstände; Musik/Startup-Sound sind aktivierbar/deaktivierbar. | `InventoryController`, `SaveManager`, `MusicIdCodecTest`, `DeathSoundCatalogTest` |
| FR-23 | Coins werden über aktive Spielzeit vergeben (10 Coins/Minute; AFK ohne Belohnung). | Coin-Vergabe erfolgt in 6s-Intervallen nur bei aktiver Eingabe. | `GameEngine` (`COIN_REWARD_INTERVAL_SECS=6.0`, Active-Input-Check) |
| FR-24 | Fortschritt (Coins, Unlocks, aktive Items) wird persistent gespeichert. | Änderungen an Coins/Unlocks/Active-State werden gespeichert und beim Start geladen. | `SaveManager` |
| FR-25 | Friendly-Trail-Regel: Teammitglieder sterben nicht an Team-Trails. | Kollision gegen Trail desselben Teams wird übersprungen. | `GameEngine.checkPlayerTrailCollision` |
| FR-26 | Bei Game Over ist Neustart mit Taste `R` möglich. | In `GAME_OVER` startet `R` sofort eine neue Runde mit aktueller Konfiguration. | `MainController.onFrame` |

### Nichtfunktionale Requirements (NFR)

| ID | Requirement (final erfüllt) | Verifizierbares Akzeptanzkriterium | Nachweis im finalen Stand |
|---|---|---|---|
| NFR-01 | Die Simulation läuft mit fester Tickrate von 144 TPS. | Der Loop verwendet festen Zeitschritt mit `TICKS_PER_SECOND = 144` und `dt = 1/144`. | `GameEngine` |
| NFR-02 | Gemeinsame Ressourcen sind nebenläufigkeitssicher geschützt. | Shared-Daten nutzen thread-safe Collections, atomare Operationen und Locks entsprechend Zugriffsmuster. | `GameState`, `Player`, `TeamInventory`, `GameStateConcurrencyTest`, `PlayerConcurrencyTest`, `GameEngineRespawnRaceTest` |
| NFR-03 | Eingaben werden latenzarm und reproduzierbar verarbeitet. | Eingaben werden pro Frame/Tick gepollt; Item-Use nutzt consume-/Rising-Edge-Semantik statt Auto-Repeat. | `InputManager`, `KeyboardInputController`, `GamepadInputController` |
| NFR-04 | Regelauswertung bleibt trotz Parallelisierung deterministisch und konsistent. | Pro Tick werden Player-Updates parallel ausgeführt und vor Regelphase vollständig synchronisiert (Barrier). | `GameEngine` (Future-Barrier), `GameEnginePlayerThreadingTest` |
| NFR-05 | Szenenwechsel bleiben stabil (keine doppelten Handler, sauberes Cleanup). | Event-Handler/Filter werden vor Neu-Registrierung entfernt; Cleanup stoppt Engine/Renderer und löst Handler. | `SceneNavigator`, `MainController.cleanup/registerEscHandler`, `InputManager.attachToScene` |
| NFR-06 | Persistenz ist gegen triviale Manipulation geschützt. | Save-Datei wird mit AES ver- und entschlüsselt; fehlerhafte Saves führen zu kontrolliertem Fallback. | `SaveManager` |
| NFR-07 | Die Codebasis ist wartbar strukturiert. | Klare Pakettrennung (Controller, Game, Models, Input, Rendering, Data/Catalog/Audio) mit klaren Verantwortlichkeiten. | Paketstruktur unter `src/main/java/com/morleman/microtron` |
| NFR-08 | Build und Tests laufen automatisiert lokal und in CI. | `mvnw clean verify` ist reproduzierbar; CI-Workflows führen Build, Tests und Reports automatisiert aus. | `mvnw`/`mvnw.cmd`, `.github/workflows/*`, Surefire-Reports |

## Test- und CI-Pipeline

Die Qualitätssicherung basiert auf automatisierten JUnit-5-Tests und einer durchgängigen Maven/CI-Ausführung.

### JUnit-Teststrategie

Die Tests sind als Unit- und Concurrency-Tests aufgebaut (aktuell 22 Testklassen in src/test/java).

Schwerpunkte:
- Spiel- und Moduslogik: z. B. GameModeTest, MatchModeTest.
- Nebenläufigkeit/Race Conditions: z. B. GameEnginePlayerThreadingTest, GameEngineRespawnRaceTest, PlayerRespawnRaceTest, GameStateConcurrencyTest.
- Items und Inventar: z. B. ItemTest, TeamInventoryTest, ItemSpawnerPauseTest.
- Modell- und Kataloglogik: z. B. PlayerConfigTest, TrailSegmentTest, ShopInventoryCatalogTest, MusicIdCodecTest.
- Verlässlichkeit (Frage 3/4) in zwei Stufen:
	- Schnelle Gate-Logiktests: `ReliabilitySloVerificationTest` prüft Formeln/Grenzwerte (ROCOF/MTTF, AVAIL, POFOD) ohne stundenlange Laufzeit.
	- Automatische Evidence-Erzeugung + Validierung: `ReliabilityEvidenceAutoGenerationTest` erzeugt die Properties-Datei aus Laufdaten; `ReliabilitySloEvidenceTest` validiert diese Datei gegen die dokumentierten Schwellwerte.

Damit werden nicht nur korrekte Regeln geprüft, sondern auch gezielt die fehleranfälligen Parallelitätsstellen der Spielsimulation.

### Lokaler Test- und Buildablauf

Vor einem Commit wird ein vollständiger Maven-Lauf mit Tests ausgeführt:
- Windows: ```.\\mvnw.cmd clean verify```
- Linux/macOS: ```./mvnw clean verify```

Der Lauf kompiliert das Projekt, führt alle JUnit-Tests über Surefire aus und erzeugt Testreports unter target/surefire-reports.

### CI-Pipeline (GitHub Actions)

Die Ausführung ist in zwei Workflows getrennt, damit Langläufe die Standard-CI nicht blockieren:

1. Standard-CI (`.github/workflows/build.yml`)
- Trigger: Push und Pull Request.
- Ablauf: Checkout, Java 21 (Temurin), `./mvnw clean verify`, Upload von JAR und JUnit-Reports.

2. Verlässlichkeits-Nachweis (`.github/workflows/reliability-24h.yml`)
- Trigger: täglich per Cron (alle 24h) und optional manuell (`workflow_dispatch`).
- Ablauf: `ReliabilityEvidenceAutoGenerationTest` mit 4h-Hosted-Profil (1h Standard + 3h Release), danach `ReliabilitySloEvidenceTest` sowie `ReliabilitySloVerificationTest`.
- Artefakte: `src/test/output/reliability-evidence.properties` plus JUnit-Reports.
- Runner: GitHub-hosted (`ubuntu-latest`).

Hinweis: Auf GitHub-hosted Actions-Runnern ist die Laufzeit pro Job auf unter 6 Stunden begrenzt. Daher ist der tägliche CI-Verlässlichkeitslauf auf 4 Stunden ausgelegt.

Der vollständige Verlässlichkeitsnachweis mit 10h/24h-Parametern wird weiterhin lokal vor Release ausgeführt.

Damit bleibt die normale CI schnell, während der vollständige Reliability-Nachweis regelmäßig automatisiert wird.

## Qualitätsmanagement (QM)

### QM-Verständnis im Projekt

Für dieses Projekt bedeutet Qualität: Das System erfüllt die funktionalen und nichtfunktionalen Anforderungen reproduzierbar. Dafür sorgen sauberer Code, automatisierte Tests und ein reproduzierbarer Build.

### Produktqualität vs. Prozessqualität

- Produktqualität: wird über Anforderungen, automatisierte Tests und die im Abschnitt "Verlässlichkeit" definierten Metrik-Ziele abgesichert.
- Prozessqualität: wird über standardisierte Abläufe (Maven-Wrapper, einheitlicher Build/Test-Flow, strukturierte Paketarchitektur, dokumentierte Anforderungen) unterstützt.

Prozessqualität und Produktqualität hängen zusammen: Ein sauberer, konsistenter Prozess macht ein stabiles Produkt wahrscheinlicher, ersetzt aber nicht die kontinuierliche Prüfung des Produkts.

### Konkrete QM-Aktivitäten im Projekt

1. Verifikation gegen Anforderungen:
- Anforderungen sind funktional/nichtfunktional explizit dokumentiert und werden über Tests sowie Integrationslauf (`mvnw clean verify`) geprüft.

2. Reviews/Inspektionen:
- Code- und Teständerungen werden per Pull-Request-Workflow geprüft (Peer-Review).
- Fokus liegt auf Fehlern, Nebenläufigkeitsrisiken und Regelkonformität.

3. Standards:
- Produktstandards: klare Pakettrennung (`controllers`, `game`, `input`, `items`, `models`, `rendering`, `data`, `catalog`) und konsistente Java-Dokumentation in zentralen Klassen.
- Prozessstandards: reproduzierbarer Maven-Build mit Wrapper und einheitlicher Testausführung lokal/CI.


### Messbare QM-Indikatoren (im Repository belegbar)

- 22 JUnit-Testklassen unter `src/test/java`.
- Mehrere gezielte Concurrency-/Race-Tests (z. B. `GameStateConcurrencyTest`, `GameEngineRespawnRaceTest`, `PlayerRespawnRaceTest`, `PlayerTrailTrimmingRaceTest`).
- Reproduzierbarer Build- und Testnachweis über `mvnw`/`mvnw.cmd` und Surefire-Reports in `target/surefire-reports`.

Damit wird QM im Projekt nicht nur beschrieben, sondern über konkrete, wiederholbare Nachweise angewendet.

## Designpatterns und Architekturmuster

| Muster | Umsetzung im Projekt | Nutzen |
|---|---|---|
| Schichten-/Modulstruktur | controller, game, input, models, items, rendering, data/audio/catalog | Single Responsibility Principle |
| Strategy Pattern | InputController mit Implementierungen für Keyboard, Gamepad, Bot | Austauschbare Steuerungslogik pro Spieler |
| State Pattern | GamePhase (LOBBY, COUNTDOWN, PLAYING, PAUSED, GAME_OVER) | Eindeutige Zustandsübergänge und weniger Sonderfälle |
| Singleton | SaveManager, AudioManager, ConsoleOverlay | Zentraler Zugriff auf globale Dienste |
| Producer-Consumer / Scheduler | ItemSpawner produziert Items asynchron, GameLoop konsumiert/verarbeitet | Entkoppeltes Timing, stabilere Hauptschleife |
| Snapshot-orientierte Concurrency | CopyOnWrite-Strukturen für Leser/Schreiber-Parallelität | Lock-arme Read-last-Szenarien |

## Wiederverwendung von Software

### 1. Wiederverwendung von Objekten und Funktionen (Bibliotheken)

Konkrete Beispiele:
- JavaFX als wiederverwendetes Framework für UI, FXML, Rendering und Media (`javafx-controls`, `javafx-fxml`, `javafx-media` in `pom.xml`).
- JInput als wiederverwendete Bibliothek für Controller-Unterstützung (`jinput` in `pom.xml`, Nutzung in `GamepadInputController`).
- JUnit 5 als wiederverwendete Testbibliothek (`junit-jupiter-api`, `junit-jupiter-engine` in `pom.xml`).

Nutzen: Kernfunktionen (UI, Eingabegeräte, Testinfrastruktur) werden nicht neu entwickelt, sondern auf bewährten Bausteinen aufgebaut.

### 2. Wiederverwendung von Komponenten

Konkrete Beispiele:
- Eingabekomponente über `InputController` mit mehreren Implementierungen (`KeyboardInputController`, `GamepadInputController`, `BotInputController`), einheitlich verwendet im `MainController`.
- Item-Komponente über abstrakte Basisklasse `Item`; konkrete Typen (`ShieldItem`, `SlowItemField`, `FreezeItemField`) nutzen dieselbe Grundlogik.
- Katalogkomponente `Catalogs` für zentrale Shop-, ID- und Ressourcenlogik, wiederverwendet in `ShopController`, `InventoryController`, `LobbyController`, `GameRenderer` und `AudioManager`.
- Persistenzkomponente `SaveManager` als zentraler Dienst für Coins/Unlocks/aktive Items, wiederverwendet in mehreren Controllern sowie in `AudioManager` und `GameEngine`.

Nutzen: Änderungen an gemeinsamem Verhalten werden an einer Stelle vorgenommen und wirken konsistent in allen nutzenden Modulen.

### 3. Wiederverwendung von Konzepten (Architektur/Algorithmen)

Konkrete Beispiele:
- Strategy-Konzept für Eingabe: austauschbare Steuerungsstrategien über dieselbe Schnittstelle.
- State-Konzept über `GamePhase` und `GameMode` zur Wiederverwendung konsistenter Zustandslogik.
- Producer-Consumer/Scheduler-Konzept durch `ItemSpawner` (asynchrones Erzeugen) und Verarbeitung im GameLoop.

Nutzen: Bewährte Lösungsansätze werden mehrfach in unterschiedlichen Teilen des Systems angewandt, anstatt neue Einzelmechanismen zu bauen.

### 4. Wiederverwendung ganzer Systeme / Produktlinie

Im aktuellen Projektstand ist keine eigene Softwareproduktlinie mit mehreren auslieferbaren Produktvarianten implementiert. Nachweisbar ist stattdessen vor allem Komponenten-, Bibliotheks- und Konzeptwiederverwendung.

## Verlässlichkeit

### 1. Welche Folgen (vgl. Foliensatz Seite 7) könnte ein Systemausfall Ihres Spiels haben? Wie kritisch bewerten Sie dies?

Fehlerquellen, die berücksichtigt werden müssen:
1. Hardwareausfall (z. B. Controller-Disconnect, Treiberproblem, instabiles System): führt zu Eingabeausfällen, Lag oder Match-Abbruch.
2. Softwareausfall (z. B. Crash, Deadlock, Race Condition, Save-Fehler): führt zu Rundenabbruch und ggf. Verlust von Coins/Unlocks.
3. Bedienungsfehler (z. B. falsche Eingabeprofile, unbeabsichtigtes Pausieren, Fehlbedienung in Lobby/Shop): führt zu Fehlkonfigurationen und unfairer Spielsituation.

Häufigste Fehlerquelle:
- Bedienungsfehler treten im normalen Spielbetrieb am häufigsten auf.
- Softwareausfälle sind seltener, haben aber meist die stärkeren technischen Folgen.
- Hardwareausfälle sind in der Regel am seltensten.

Mögliche Folgen im Spiel:
1. Laufendes Match bricht ab (Crash/Freeze): aktueller Spielstand der Runde geht verloren.
2. Save-Datei wird beschädigt: Coins/Unlocks können verloren gehen.
3. Eingaben werden falsch oder verzögert verarbeitet: Spiel wird unfair bzw. unspielbar.

Kritikalität:
- Sicherheitskritisch: nein.
- Geschäfts-/Nutzerkritisch: mittel.

Begründung: Es entstehen keine physischen oder rechtlichen Risiken, aber Stabilität beeinflusst direkt Spielspaß und Akzeptanz.

### 2. Welche Mechanismen haben Sie verwendet, um die Verlässlichkeit Ihres Spiels zu erhöhen?

Technische Mechanismen:
1. Nebenläufigkeitsschutz mit CopyOnWriteArrayList, ConcurrentHashMap, ConcurrentLinkedQueue.
2. Atomare Item-Vergabe über compareAndSet in Item.tryCollect().
3. ReadWriteLock für Trail-Daten im Player-Modell.
4. Volatile Felder für Phase- und Timer-Sichtbarkeit zwischen Threads.
5. Tick-Barrier (Future.get auf alle Player-Worker), bevor Regeln ausgewertet werden.
6. Spawn-Protection und Countdown-Resume zur Entschärfung unfairer Wiedereinstiege.
7. Persistenz mit AES-verschlüsselter Save-Datei.

Prozessuale Mechanismen:
1. Pull-Request-Workflow mit Review.
2. Zwei GitHub-Actions-Workflows: schnelle Standard-CI für Push/PR und separater täglicher Reliability-Check.
3. Concurrency-Tests für Item-Races, Team-Inventar und Player-Threading.

### 3. Welche Metrik(en) für Zuverlässigkeit und Verfügbarkeit (vgl. Foliensatz Seite 44 ff) ist/sind Ihrer Meinung nach für Ihr Spiel am besten geeignet? Welche Wahrscheinlichkeits-Werte würden Sie verlangen?

Für MicroTron sind ROCOF/MTTF und AVAIL die Hauptmetriken; POFOD wird ergänzend für seltene, aber kritische Einzeloperationen genutzt.

Für die Zielwerte haben wir externe Vergleichswerte herangezogen:

| Quelle | Vergleichswert | Übertragbarkeit auf MicroTron | Abgeleitete Entscheidung |
|---|---|---|---|
| [AWS GameLift Servers SLA (Gaming-Infrastruktur)](https://aws.amazon.com/gamelift/sla/) | 99,95 % Region-Level, 99,9 % Request-SLA, 99,5 % Instance-Level | Vergleichbar als Referenz für "guten" Betriebsstandard in Online-Games; aber Cloud-SLA misst primär Backend-Uptime mit Redundanz, nicht lokale Client-/Treiberfehler | Wir setzen für lokale Core-Features bewusst niedriger an: $AVAIL_{Core} \ge 0{,}99$ |
| [Android vitals (Google Play)](https://developer.android.com/topic/performance/vitals/crash) | "Bad Behavior" ab 1,09 % nutzerwahrgenommener Crash-Rate (entspricht 98,91 % crash-frei) | Nutzernaher Qualitätsmaßstab für interaktive Consumer-Software | Unsere Crash-/Fehlerziele liegen strenger bzw. mindestens im gleichen Größenbereich |
| [Google SRE Workbook](https://sre.google/workbook/implementing-slos/) | 100 % ist kein sinnvoller Zielwert; jede zusätzliche "Nine" erhöht Kosten überproportional | Gut übertragbar auf ein studentisches Spielprojekt mit begrenzter Entwicklungszeit | Wir wählen bewusst erreichbare, messbare SLO-Ziele statt unrealistischer 100 % |

> **Legende:**
> - **SLA (Service Level Agreement):** Vertraglich zugesicherte Verfügbarkeits- bzw. Qualitätsziele eines Dienstes.
> - **SRE (Site Reliability Engineering):** Ansatz zur Sicherstellung von Zuverlässigkeit und Verfügbarkeit von Systemen.
> - **Region-Level:** Verfügbarkeit auf Ebene einer gesamten Cloud-Region.
> - **Request-Level:** Erfolgsquote einzelner Anfragen an den Dienst.
> - **Instance-Level:** Verfügbarkeit einer einzelnen Server-Instanz.


1. Laufender Spielbetrieb (Crash/Freeze während eines Matches)
- Geeignete Metrik: ROCOF bzw. MTTF.
- Zielwert:

$$
ROCOF_{Match} \le 0{,}1\ \text{Ausfälle pro Stunde}
$$

$$
MTTF_{Match} = \frac{1}{ROCOF_{Match}} \ge 10\ \text{Stunden}
$$

Praktische Interpretation: In 10 Stunden aufsummierter Match-Zeit sollte maximal ein Crash/Freeze auftreten.

2. Verfügbarkeit der Hauptdienste (Spielstart, Lobby, Match-Start, Shop/Inventar)
- Geeignete Metrik: AVAIL.
- Zielwert:

$$
AVAIL_{Core} \ge 0{,}99
$$

Praktische Interpretation: In 300 Start-/Nutzungszyklen dürfen höchstens 3 fehlschlagen.

Begründung für Abweichung von Cloud-SLA-Werten (99,9-99,95 %):
- Diese SLAs gelten für hochverfügbare, redundant betriebene Serverdienste.
- MicroTron läuft lokal auf Endgeräten und umfasst zusätzliche Ausfallquellen (GPU-Treiber, Controller-Hardware, lokale Ressourcen), die in Cloud-SLAs nicht enthalten sind.
- Für den Projektumfang ist 99 % zugleich anspruchsvoll und realistisch nachweisbar.

3. Seltene, aber kritische Einzeloperationen (Save/Load, Kaufabschluss)
- Geeignete Metrik: POFOD.
- Zielwert:

$$
POFOD_{Save/Kauf} \le 0{,}005
$$

Praktische Interpretation: Höchstens ein Fehlschlag pro 200 Anfragen.

Warum hier strenger?
- Ein Fehler in Save/Kauf trifft direkt den Spielfortschritt (Coins/Unlocks) und wird von Nutzern besonders negativ wahrgenommen.
- Deshalb ist der Zielwert bewusst strenger als der Google-Play-Vergleichswert von 1,09 % Crash-Rate.

Warum diese Metrik-Kombination insgesamt?
- Nach den Vorlesungsfolien sollten Anforderungen je Ausfallart/Dienst getrennt werden.
- ROCOF/MTTF für kontinuierliche Match-Verarbeitung, AVAIL für Service-Verfügbarkeit, POFOD für seltene Einzelanfragen.

### 4. Beschreiben Sie qualitativ, wie Sie einen Testdatensatz (vgl. Foliensatz Seite 65 ff) erstellen würden um nachzuweisen, dass Ihre Metrik den gewählten Wahrscheinlichkeits-Wert einhält.

Vorgehen orientiert am Betriebsprofil und an externen Referenzwerten:

1. Betriebsprofil ableiten (wie wird das System tatsächlich genutzt?)
- Für MicroTron werden typische Nutzungen als Eingabe-/Aufrufklassen beschrieben: normale Steuerung im Match, Spielablaufaufrufe (Pause/Resume/Neustart), Serviceaufrufe (Save/Load/Shop) und seltene Randfälle.
- Das Profil wird aus Playtests und Testlogs geschätzt.

2. Datensatzgröße pro Metrik mit Vergleichswerten festlegen
- ROCOF/MTTF: NIST gibt für exponentielle Qualifikationstests bei 90 % Konfidenz den Faktor 2,30 bei 0 erlaubten Fehlern an. Für unser Ziel $MTTF=10h$ ergibt das als Referenz mindestens $23h$ aggregierte Testzeit ohne Fehler.
- AVAIL: Google SRE empfiehlt als robuste Standardauswertung ein Rolling Window von 4 Wochen. Diese Zeitfenster-Idee übertragen wir auf die Verfügbarkeitsbewertung der Core-Zyklen.
- POFOD: Für $POFOD \le 0{,}005$ planen wir mindestens 2.000 Save/Load/Kauf-Operationen; damit ist der Schätzwert stabiler als bei sehr kleinen Stichproben.

3. Testdatensätze gemäß Wahrscheinlichkeitsverteilung erzeugen
- Die Testdaten folgen nicht einer Gleichverteilung, sondern dem Betriebsprofil (häufige Klassen plus Long-Tail seltener Klassen).
- Für jede Profilklasse werden reproduzierbare Sequenzen (Seed-basiert) für Solo/Multiplayer und verschiedene Spielerzahlen erzeugt.

4. System mit Datensätzen ausführen und Metriken berechnen
- Für jeden Lauf werden Fehlerereignisse, Laufzeit und Kontext (Modus, Spielerzahl, Eingabetyp) protokolliert.
- Daraus werden ROCOF/MTTF, AVAIL und POFOD pro Testfenster berechnet.

5. Konkrete Akzeptanz im Projekt
- Nur wenn alle Schwellen im definierten Betriebsprofil erfüllt sind, gilt ein Release-Kandidat als freigabefähig:
- Match-Stabilität: im Standard-Gate maximal 1 Crash/Freeze je 10h; zusätzlich vor Release ein 24h-Nachweislauf ohne Crash/Freeze (an NIST-Referenzwert 23h angelehnt).
- Core-Verfügbarkeit: mindestens 297 erfolgreiche Zyklen in 300 Start-/Nutzungszyklen.
- Save/Load/Kauf: maximal 10 Fehlschläge in 2.000 Operationen.

6. Warum nicht exakt die Vergleichswerte übernehmen?
- Cloud-SLA-Werte (z. B. 99,95 %) setzen eine hochredundante Serverarchitektur voraus; das ist für ein lokales Studienprojekt nicht direkt übertragbar.
- Die NIST-Referenz ist für industrielle Qualifikationstests gedacht; wir übernehmen die Methodik (Konfidenz/MTTF-Kopplung), passen den Testumfang aber an den Projektkontext an.
- Dadurch bleiben die Werte fachlich begründet und zugleich praktisch durchführbar.

## Quellen

1. Nerz, Katharina: Software Engineering II, DHBW Stuttgart, Foliensatz "Verlässliche Systeme" (2026), Seiten 44-48 und 65-67 (Metriken, Betriebsprofil, Testdatensätze, typische Schwierigkeiten).
2. Sommerville, Ian: Software Engineering, 10. Edition, Abbildung 11.1 (nichtfunktionale Zuverlässigkeitsanforderungen am Beispiel Geldautomat).
3. Sommerville, Ian: Software Engineering, 10. Edition, Abbildung 11.14 (typische Verteilung von Eingaben je Betriebsprofil).
4. Amazon Web Services: [Amazon GameLift Servers Service Level Agreement](https://aws.amazon.com/gamelift/sla/), Last Updated March 6, 2025 (Region-Level 99,95 %, Request-SLA 99,9 %, Instance-Level 99,5 %).
5. Android Developers (Google): [Crashes / Android vitals](https://developer.android.com/topic/performance/vitals/crash) (Overall bad behavior threshold: 1,09 % user-perceived crash rate).
6. Google: [Site Reliability Engineering Workbook, Kapitel "Implementing SLOs"](https://sre.google/workbook/implementing-slos/) (100 % als unzweckmäßiges Ziel; Empfehlung Rolling Window von 4 Wochen).
7. NIST/SEMATECH: [e-Handbook of Statistical Methods, 8.3.1.1 "Exponential life distribution tests"](https://www.itl.nist.gov/div898/handbook/apr/section3/apr311.htm) (MTBF-Testfaktoren, z. B. 2,30 bei 90 % Konfidenz und 0 erlaubten Fehlern).


