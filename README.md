# MicroTron

## Inhaltsverzeichnis

- [Projektüberblick (Strukturell)](#projektüberblick-strukturell)
- [Projekt starten (Universal)](#projekt-starten-universal)
- [Standalone Windows Build (ohne lokale Java-Installation)](#standalone-windows-build-ohne-lokale-java-installation)
- [Testanleitung: Coins und Shop](#testanleitung-coins-und-shop)
- [Test-Pipeline](#test-pipeline)
	- [Nutzung der integrierten JUnit-Tests](#nutzung-der-integrierten-junit-tests)
	- [Verlässlichkeitstests (Frage 3/4)](#verlässlichkeitstests-frage-34)

## Projektüberblick (Strukturell)

MicroTron ist ein Java-21-/JavaFX-Projekt mit Maven. Für den schnellen Überblick ist die relevante Struktur unten als Dateibaum mit Bedeutung dargestellt.

```text
microtron/
|-- src/
|   |-- main/
|   |   |-- java/com/morleman/microtron/
|   |   |   |-- Launcher.java                  # Einstiegspunkt der Anwendung
|   |   |   |-- game/                          # Spielkern: Tick, Regeln, Zustand
|   |   |   |-- controllers/                   # JavaFX-Controller
|   |   |   |-- rendering/                     # Rendering und HUD/Overlay
|   |   |   |-- input/                         # Tastatur- und Controller-Input
|   |   |   |-- data/                          # Save-/Lade-Logik
|   |   |   |-- models/, items/, catalog/      # Domänenmodelle, Items, Shopkatalog
|   |   |   `-- audio/                         # Musik- und Soundsteuerung
|   |   `-- resources/
|   |       |-- com/morleman/microtron/*.fxml  # Views: Startup, Main, Lobby, Inventory, Shop
|   |       `-- assets/                        # Medien-Assets
|   `-- test/
|       |-- java/com/morleman/microtron/       # JUnit-Tests
|       `-- output/                            # Testausgaben (Reliability-Evidence + Auto-Save)
|-- scripts/
|   |-- build-standalone.ps1                   # Erstellt portable App, ZIP und Installer
|   `-- generate-reliability-evidence.ps1      # Generiert/validiert Reliability-Evidence
|-- out/
|   |-- MicroTron/                             # Ergebnis des Standalone-Builds
|   |-- MicroTron-portable-win64.zip           # Portables Build-Artefakt
|   `-- MicroTron-*.msi                        # Installer-Artefakt (optional auch .exe)
|-- microtron_save.dat                         # Standard-Spielstand (lokal, persistent)
|-- docs/architecture/                         # PlantUML- und Strukturdiagramme
```

## Projekt starten (Universal)

Das Projekt nutzt native Bibliotheken (DLLs etc.), weshalb spezielle VM-Optionen erforderlich sind. Es gibt drei Wege, das Projekt korrekt zu starten:

### Weg 1: Installer (.msi) und Desktop-Verknüpfung (Empfohlen auf Windows)

1. `out/MicroTron-*.msi` ausführen.
2. Installation abschließen.
3. MicroTron über die Desktop-Verknüpfung starten.

### Weg 2: Über Maven (Empfohlen für alle, inkl. IntelliJ/Eclipse)
Da das `javafx-maven-plugin` bereits mit allen nötigen Argumenten konfiguriert ist, funktioniert dieser Befehl in jedem Terminal und in jeder IDE:
```bash
./mvnw clean javafx:run
```
*(In IntelliJ kann man einfach in der Maven-Ansicht rechts auf `Plugins -> javafx -> javafx:run` doppelklicken).*

### Weg 3: IDE Run-Configuration (VS Code / IntelliJ)

Da das Projekt native DLLs für die Controller-Eingabe verwendet, sind spezielle Startoptionen zwingend erforderlich.

Sowohl für **VS Code** als auch für **IntelliJ IDEA** sind vorgefertigte Run-Konfigurationen (unter dem Namen "Launcher") im Repository hinterlegt. Diese konfigurieren alle nötigen VM-Optionen automatisch und können direkt über den Run-Button der jeweiligen IDE gestartet werden. Manuelle Anpassungen sind nicht erforderlich.

## Standalone Windows Build (ohne lokale Java-Installation)

Für ein neues Windows-Build im Projektordner einfach ausführen:

```powershell
.\scripts\build-standalone.ps1
```

Danach für den normalen Start:

1. `out/MicroTron-*.msi` ausführen.
2. Nach der Installation die Desktop-Verknüpfung `MicroTron` starten.

Das ausgelieferte App-Image enthält ein sauberes `microtron_save.dat`.

## Testanleitung: Coins und Shop

### Regulär testen (ohne Cheat)

Pro aktiver Spielminute erhält der Spieler 10 Coins, mit denen er Inhalte aus dem Shop erwerben kann. Um für testing-Zwecke schneller an Coins zu kommen, kann der Cheat-Befehl verwendet werden.

### Mit Cheat testen (schnell Geld für Shop-Käufe)

1. Konsole mit `^` öffnen (je nach Tastaturlayout alternativ `` ` ``).
2. Befehl eingeben:

```text
/give money <amount>
```

3. Im Shop einen Artikel kaufen und ingame testen.

## Test-Pipeline
### Nutzung der integrierten JUnit-Tests
Die JUnit-Tests lassen sich über die Testing-Extension in VS Code oder über die Maven-Integration in IntelliJ/Eclipse mit dem Befehl `mvn test` ausführen.

### Verlässlichkeitstests (Frage 3/4)

Die Reliability-Pipeline besteht aus drei klar getrennten Tests:

- `ReliabilitySloVerificationTest`: schnelle Gate-Logik für ROCOF/MTTF, AVAIL und POFOD.
- `ReliabilityEvidenceAutoGenerationTest`: erzeugt Messdaten und schreibt sie nach `src/test/output/reliability-evidence.properties`.
- `ReliabilitySloEvidenceTest`: validiert die erzeugte Evidence-Datei gegen die Q3/Q4-Schwellen (inkl. 24h/0-Crash-Nachweis).

#### Lokale Ausführung

```powershell
# Voller Nachweis (10h + 24h) inklusive Validierung
.\scripts\generate-reliability-evidence.ps1 -Validate

# Smoke-Lauf mit ca. 1 Minute
$t = Measure-Command { .\scripts\generate-reliability-evidence.ps1 -EvidenceFile src/test/output/reliability-evidence.quick.properties -StandardHours 0.0025 -ReleaseHours 0.004 -SessionSeconds 0.05 -CoreCycles 120 -CoreSessionSeconds 0.2 -SaveOps 500 -Validate; .\mvnw.cmd test -Dtest=ReliabilitySloVerificationTest }; $t.TotalSeconds
```

#### Automatisierte Ausführung via GitHub Actions

- Standard-CI läuft weiter bei Push/PR (`.github/workflows/build.yml`).
- Der tägliche Reliability-Lauf ist separat in `.github/workflows/reliability-24h.yml`.
- Trigger: täglich (Cron) plus manueller Start (`workflow_dispatch`).
- Scope: Evidence-Generierung mit 4h-Hosted-Profil (1h Standard + 3h Release), Evidence-Validierung und Gate-Logik-Test (`ReliabilitySloVerificationTest`), inklusive Artifact `reliability-evidence` und JUnit-Report.
- Runner: `ubuntu-latest` (GitHub-hosted).
- Transparenz: Auf GitHub-hosted Actions-Runnern ist die Laufzeit pro Job auf unter 6 Stunden begrenzt; deshalb läuft die tägliche CI-Variante mit 4h.
- Der vollständige Nachweis mit 10h + 24h bleibt lokal über `./scripts/generate-reliability-evidence.ps1 -Validate`.

