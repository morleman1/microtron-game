# Architekturübersicht

Diese Übersicht zeigt die aktuelle Struktur und verweist auf ergänzende Diagramme für Setup, Logik und Multithreading.

## Struktur (High-Level)

```mermaid
flowchart LR
    subgraph Boot[Bootstrap]
        Launcher[Launcher]
        GameWindowFXML[GameWindowFXML]
    end

    subgraph UI[Controller + Navigation]
        StartupController[StartupController]
        LobbyController[LobbyController]
        MainController[MainController]
        InventoryController[InventoryController]
        ShopController[ShopController]
        SceneNavigator[SceneNavigator]
        ConsoleOverlay[ConsoleOverlay]
    end

    subgraph Core[Game Core]
        GameEngine[GameEngine]
        GameState[GameState]
        ItemSpawner[ItemSpawner]
        GameRenderer[GameRenderer]
    end

    subgraph Input[Input]
        InputManager[InputManager]
        InputController[InputController]
        KeyboardInputController[KeyboardInputController]
        GamepadInputController[GamepadInputController]
        BotInputController[BotInputController]
    end

    subgraph Domain[Models + Items]
        Player[Player]
        Item[Item]
        TeamInventory[TeamInventory]
        MatchMode[MatchMode]
        GamePhase[GamePhase]
        PlayerConfig[PlayerConfig]
    end

    subgraph Services[Services]
        SaveManager[SaveManager]
        AudioManager[AudioManager]
        Catalogs[Catalogs]
    end

    Launcher --> GameWindowFXML
    GameWindowFXML --> StartupController
    GameWindowFXML --> ConsoleOverlay

    StartupController --> SceneNavigator
    StartupController --> SaveManager
    SceneNavigator --> LobbyController

    LobbyController --> MainController
    LobbyController --> SaveManager
    LobbyController --> AudioManager
    LobbyController --> Catalogs

    InventoryController --> SaveManager
    InventoryController --> AudioManager
    InventoryController --> Catalogs
    ShopController --> SaveManager
    ShopController --> Catalogs

    MainController --> InputManager
    MainController --> GameState
    MainController --> GameEngine
    MainController --> GameRenderer
    MainController --> PlayerConfig

    GameEngine --> ItemSpawner
    GameEngine --> GameState
    GameEngine --> TeamInventory
    GameRenderer --> GameState

    GameState --> Player
    GameState --> Item
    GameState --> TeamInventory
    GameState --> MatchMode
    GameState --> GamePhase

    InputManager --> KeyboardInputController
    KeyboardInputController -.implements.-> InputController
    GamepadInputController -.implements.-> InputController
    BotInputController -.implements.-> InputController

    AudioManager --> SaveManager
```

## Ergänzende Diagramme

- setup-sequence.puml: End-to-End Setup vom Start bis zum laufenden Match.
- threading-diagram.puml: Threads, gemeinsam genutzte Ressourcen und Schutzmechanismen.
- game-tick-activity.puml: Tick-Logik im GameEngine-Zyklus inklusive Game-Over-Entscheidungen.
- game-phase-state.puml: Zustandsautomat für COUNTDOWN, PLAYING, PAUSED und GAME_OVER.
- class-diagram.puml: Detailliertes Klassendiagramm des aktuellen Stands.

## Bezug zu den Requirements

- Multithreading: threading-diagram.puml zeigt die essenziellen Threads und Synchronisation.
- Logik und Regeln: game-tick-activity.puml und game-phase-state.puml zeigen die Spielabläufe.
- Struktur und Lesbarkeit: class-diagram.puml plus High-Level-Struktur unterstützen die Architektur-Erklärung.
