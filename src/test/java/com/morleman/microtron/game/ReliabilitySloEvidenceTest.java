package com.morleman.microtron.game;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Evidence-based SLO test.
 *
 * This test validates real soak and operation measurements from a properties file.
 * Run explicitly with:
 * -DrunReliabilityEvidenceTests=true
 * -DreliabilityEvidenceFile=<path-to-properties>
 * Optional override for CI smoke profiles:
 * -DreliabilityMinReleaseHours=24.0
 */
@DisplayName("Reliability SLO evidence test (real measurements)")
@EnabledIfSystemProperty(named = "runReliabilityEvidenceTests", matches = "true")
class ReliabilitySloEvidenceTest {

    private static final double EPS = 1e-9;

    private static final double MAX_ROCOF_PER_HOUR = 0.1;
    private static final double MIN_MTTF_HOURS = 10.0;
    private static final double MIN_CORE_AVAILABILITY = 0.99;
    private static final double MAX_SAVE_POFOD = 0.005;

    @Test
    @DisplayName("Measured evidence should satisfy all documented Q3/Q4 thresholds")
    void testEvidenceSatisfiesAllSloTargets() throws IOException {
        Properties evidence = loadEvidence();

        int standardCrashes = intProp(evidence, "standard.crashes");
        double standardHours = doubleProp(evidence, "standard.hours");

        int coreSuccesses = intProp(evidence, "core.successes");
        int coreTotal = intProp(evidence, "core.total");

        int saveFailures = intProp(evidence, "save.failures");
        int saveTotal = intProp(evidence, "save.total");

        int releaseCrashes = intProp(evidence, "release.crashes");
        double releaseHours = doubleProp(evidence, "release.hours");
        double minReleaseHours = readDoubleSystemProperty("reliabilityMinReleaseHours", 24.0);

        double rocof = rocofPerHour(standardCrashes, standardHours);
        double mttf = mttfHours(rocof);
        double avail = availability(coreSuccesses, coreTotal);
        double pofod = pofod(saveFailures, saveTotal);

        assertTrue(rocof <= MAX_ROCOF_PER_HOUR + EPS,
                "ROCOF target violated: " + rocof + " > " + MAX_ROCOF_PER_HOUR);
        assertTrue(mttf + EPS >= MIN_MTTF_HOURS,
                "MTTF target violated: " + mttf + " < " + MIN_MTTF_HOURS);
        assertTrue(avail + EPS >= MIN_CORE_AVAILABILITY,
                "Availability target violated: " + avail + " < " + MIN_CORE_AVAILABILITY);
        assertTrue(pofod <= MAX_SAVE_POFOD + EPS,
                "POFOD target violated: " + pofod + " > " + MAX_SAVE_POFOD);

        assertEquals(0, releaseCrashes,
                "Release evidence run must have zero crashes");
        assertTrue(releaseHours + EPS >= minReleaseHours,
                "Release evidence run must be at least " + minReleaseHours + "h");
    }

    private static double readDoubleSystemProperty(String key, double defaultValue) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Double.parseDouble(raw.trim());
    }

    private static Properties loadEvidence() throws IOException {
        String evidencePathRaw = System.getProperty("reliabilityEvidenceFile");
        if (evidencePathRaw == null || evidencePathRaw.isBlank()) {
            throw new IllegalStateException(
                    "Missing -DreliabilityEvidenceFile=<path-to-properties>");
        }

        Path evidencePath = Path.of(evidencePathRaw).toAbsolutePath().normalize();
        if (!Files.exists(evidencePath)) {
            throw new IllegalStateException("Evidence file not found: " + evidencePath);
        }

        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(evidencePath)) {
            p.load(in);
        }
        return p;
    }

    private static int intProp(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("Missing property: " + key);
        }
        return Integer.parseInt(raw.trim());
    }

    private static double doubleProp(Properties p, String key) {
        String raw = p.getProperty(key);
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("Missing property: " + key);
        }
        return Double.parseDouble(raw.trim());
    }

    private static double rocofPerHour(int failures, double observedHours) {
        if (observedHours <= 0.0) {
            throw new IllegalArgumentException("observedHours must be > 0");
        }
        if (failures < 0) {
            throw new IllegalArgumentException("failures must be >= 0");
        }
        return failures / observedHours;
    }

    private static double mttfHours(double rocofPerHour) {
        if (rocofPerHour < 0.0) {
            throw new IllegalArgumentException("rocofPerHour must be >= 0");
        }
        if (rocofPerHour == 0.0) {
            return Double.POSITIVE_INFINITY;
        }
        return 1.0 / rocofPerHour;
    }

    private static double availability(int success, int total) {
        if (total <= 0) {
            throw new IllegalArgumentException("total must be > 0");
        }
        if (success < 0 || success > total) {
            throw new IllegalArgumentException("success must be in [0, total]");
        }
        return ((double) success) / total;
    }

    private static double pofod(int failures, int total) {
        if (total <= 0) {
            throw new IllegalArgumentException("total must be > 0");
        }
        if (failures < 0 || failures > total) {
            throw new IllegalArgumentException("failures must be in [0, total]");
        }
        return ((double) failures) / total;
    }
}
