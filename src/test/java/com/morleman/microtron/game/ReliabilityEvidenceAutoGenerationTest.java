package com.morleman.microtron.game;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.input.InputController;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.Player;

/**
 * Auto-generates reliability evidence properties by executing synthetic runtime scenarios.
 *
 * Run explicitly with:
 * -DgenerateReliabilityEvidence=true
 * Optional overrides:
 * -DreliabilityEvidenceFile=src/test/output/reliability-evidence.properties
 * -DreliabilityAutoStandardHours=10
 * -DreliabilityAutoReleaseHours=24
 * -DreliabilityAutoSessionSeconds=5
 * -DreliabilityAutoCoreCycles=300
 * -DreliabilityAutoCoreSessionSeconds=0.2
 * -DreliabilityAutoSaveOps=2000
 */
@DisplayName("Reliability evidence auto generation")
@EnabledIfSystemProperty(named = "generateReliabilityEvidence", matches = "true")
class ReliabilityEvidenceAutoGenerationTest {

    private static final DecimalFormat DECIMAL = new DecimalFormat("0.######",
            DecimalFormatSymbols.getInstance(Locale.US));

    private static final class StraightInputController implements InputController {
        @Override
        public Direction getNextDirection(Direction current) {
            return current;
        }
    }

    private record SoakMetrics(int crashes, double observedHours) {}

    @Test
    @DisplayName("Generate reliability-evidence.properties automatically")
    void generateEvidenceFile() throws IOException {
        Path evidencePath = resolveEvidencePath();
        Path workDir = evidencePath.toAbsolutePath().normalize().getParent();
        if (workDir == null) {
            workDir = Path.of(".").toAbsolutePath().normalize();
        }
        Files.createDirectories(workDir);

        // Keep auto-generation isolated from normal save files.
        Path autoSavePath = workDir.resolve("reliability-auto-save.dat").toAbsolutePath().normalize();
        System.setProperty("microtron.save.path", autoSavePath.toString());
        Files.deleteIfExists(autoSavePath);

        double standardHours = readDouble("reliabilityAutoStandardHours", 10.0);
        double releaseHours = readDouble("reliabilityAutoReleaseHours", 24.0);
        double sessionSeconds = readDouble("reliabilityAutoSessionSeconds", 5.0);
        int coreTotal = readInt("reliabilityAutoCoreCycles", 300);
        double coreSessionSeconds = readDouble("reliabilityAutoCoreSessionSeconds", 0.2);
        int saveTotal = readInt("reliabilityAutoSaveOps", 2000);

        SoakMetrics standard = runSoak(standardHours, sessionSeconds);
        int coreSuccesses = runCoreCycles(coreTotal, coreSessionSeconds);
        int saveFailures = runSaveOperations(saveTotal);
        SoakMetrics release = runSoak(releaseHours, sessionSeconds);

        Properties evidence = new Properties();
        evidence.setProperty("standard.crashes", Integer.toString(standard.crashes()));
        evidence.setProperty("standard.hours", fmt(standard.observedHours()));

        evidence.setProperty("core.successes", Integer.toString(coreSuccesses));
        evidence.setProperty("core.total", Integer.toString(coreTotal));

        evidence.setProperty("save.failures", Integer.toString(saveFailures));
        evidence.setProperty("save.total", Integer.toString(saveTotal));

        evidence.setProperty("release.crashes", Integer.toString(release.crashes()));
        evidence.setProperty("release.hours", fmt(release.observedHours()));

        try (OutputStream out = Files.newOutputStream(evidencePath)) {
            evidence.store(out, "Auto-generated reliability evidence. Source: ReliabilityEvidenceAutoGenerationTest");
        }

        assertTrue(Files.exists(evidencePath), "Evidence file should be generated");
    }

    private static SoakMetrics runSoak(double targetHours, double sessionSeconds) {
        if (targetHours <= 0.0) {
            return new SoakMetrics(0, 0.0);
        }

        AtomicInteger crashCounter = new AtomicInteger();
        Thread.UncaughtExceptionHandler previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            if (isGameLoopThread(thread.getName())) {
                crashCounter.incrementAndGet();
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable);
            }
        });

        long startNs = System.nanoTime();
        long targetNs = (long) (targetHours * 3_600_000_000_000L);
        long sessionNs = (long) (Math.max(0.05, sessionSeconds) * 1_000_000_000L);

        try {
            while (System.nanoTime() - startNs < targetNs) {
                GameEngine engine = new GameEngine(createSyntheticGameState());
                engine.start();
                LockSupport.parkNanos(sessionNs);
                engine.stop();
            }
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }

        double observedHours = (System.nanoTime() - startNs) / 3_600_000_000_000.0;
        return new SoakMetrics(crashCounter.get(), observedHours);
    }

    private static int runCoreCycles(int totalCycles, double sessionSeconds) {
        int successes = 0;
        long sessionNs = (long) (Math.max(0.02, sessionSeconds) * 1_000_000_000L);

        for (int i = 0; i < totalCycles; i++) {
            try {
                GameEngine engine = new GameEngine(createSyntheticGameState());
                engine.start();
                LockSupport.parkNanos(sessionNs);
                engine.stop();
                successes++;
            } catch (Exception ignored) {
                // Counted as failed cycle
            }
        }

        return successes;
    }

    private static int runSaveOperations(int totalOps) {
        if (totalOps <= 0) {
            return 0;
        }

        SaveManager saveManager = SaveManager.getInstance();
        saveManager.setCoins(totalOps + 1000);
        long runId = System.nanoTime();

        int failures = 0;
        for (int i = 0; i < totalOps; i++) {
            try {
                String id = "auto-item-" + runId + "-" + i;
                boolean purchased = saveManager.tryPurchaseItem(id, 1);
                if (!purchased) {
                    failures++;
                }
            } catch (Exception e) {
                failures++;
            }
        }

        return failures;
    }

    private static GameState createSyntheticGameState() {
        GameState gameState = new GameState(100_000, 100_000, MatchMode.MULTIPLAYER_LAST_SURVIVOR);

        gameState.addPlayer(new Player(50_000.0, 50_000.0, new StraightInputController(), "AutoP1", 0, "#FFFFFF"));
        gameState.addPlayer(new Player(50_800.0, 50_800.0, new StraightInputController(), "AutoP2", 1, "#00FFFF"));

        gameState.addSpawnPosition(50_000.0, 50_000.0);
        gameState.addSpawnPosition(50_800.0, 50_800.0);

        gameState.setPhase(GamePhase.PLAYING);
        return gameState;
    }

    private static boolean isGameLoopThread(String name) {
        return name != null && (name.startsWith("GameLoop") || name.startsWith("PlayerLoop-"));
    }

    private static Path resolveEvidencePath() {
        String evidencePathRaw = System.getProperty("reliabilityEvidenceFile", "src/test/output/reliability-evidence.properties");
        return Path.of(evidencePathRaw).toAbsolutePath().normalize();
    }

    private static int readInt(String key, int defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }

    private static double readDouble(String key, double defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Double.parseDouble(raw.trim());
    }

    private static String fmt(double value) {
        synchronized (DECIMAL) {
            return DECIMAL.format(value);
        }
    }
}
