package com.morleman.microtron.controllers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.morleman.microtron.game.GameMode;
import com.morleman.microtron.models.BotDifficulty;
import com.morleman.microtron.models.Direction;

import javafx.scene.input.KeyCode;

final class LobbySessionStore {

    record State(
            int playerCount,
            List<String> names,
            List<Integer> teams,
            List<Integer> controllerIndices,
            List<Map<Direction, KeyCode>> keyMaps,
            List<KeyCode> itemUseKeys,
            List<String> trailSkins,
            List<String> playerSkins,
            List<String> deathSounds,
            GameMode gameMode,
            LobbyController.PlayerSpeed playerSpeed,
            BotDifficulty botDifficulty) {

        State {
            names = List.copyOf(names);
            teams = List.copyOf(teams);
            controllerIndices = List.copyOf(controllerIndices);
            keyMaps = keyMaps.stream()
                    .map(map -> Collections.unmodifiableMap(new EnumMap<>(map)))
                    .toList();
            itemUseKeys = List.copyOf(itemUseKeys);
            trailSkins = immutableCopyAllowNullElements(trailSkins);
            playerSkins = immutableCopyAllowNullElements(playerSkins);
            deathSounds = immutableCopyAllowNullElements(deathSounds);
        }

        private static <T> List<T> immutableCopyAllowNullElements(List<T> source) {
            return Collections.unmodifiableList(new ArrayList<>(source));
        }
    }

    private static volatile State state;

    // just keep it clean
    private LobbySessionStore() {}

    static State load() {
        return state;
    }

    static void save(State newState) {
        state = newState;
    }
}
