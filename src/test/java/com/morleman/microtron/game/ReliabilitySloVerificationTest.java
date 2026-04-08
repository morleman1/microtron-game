package com.morleman.microtron.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fast gate tests for SLO formulas and threshold decisions.
 * These tests validate the acceptance logic using measured snapshots, but they do not
 * execute multi-hour soak runs themselves.
 */
@DisplayName("Reliability SLO gate logic tests (Q3/Q4)")
class ReliabilitySloVerificationTest {

    private static final double EPS = 1e-9;

    // Question 3 targets
    private static final double MAX_ROCOF_PER_HOUR = 0.1;
    private static final double MIN_MTTF_HOURS = 10.0;
    private static final double MIN_CORE_AVAILABILITY = 0.99;
    private static final double MAX_SAVE_POFOD = 0.005;

    // Question 4 reference value from NIST for 90% confidence, 0 allowed failures.
    private static final double NIST_FACTOR_90_CONF_ZERO_FAILURES = 2.30;

    private record ReliabilitySnapshot(
            int matchCrashes,
            double matchHours,
            int coreSuccesses,
            int coreTotal,
            int saveFailures,
            int saveTotal) {
    }

    @Test
    @DisplayName("Match stability gate should pass exactly at 1 crash in 10h")
    void testMatchGateAtBoundary() {
        double rocof = rocofPerHour(1, 10.0);
        double mttf = mttfHours(rocof);

        assertEquals(0.1, rocof, EPS);
        assertEquals(10.0, mttf, EPS);
        assertTrue(meetsMatchGate(1, 10.0));
    }

    @Test
    @DisplayName("Match stability gate should fail above threshold")
    void testMatchGateRejectsTooManyCrashes() {
        assertFalse(meetsMatchGate(2, 10.0),
                "Two crashes in ten hours violate both ROCOF and MTTF target");
    }

    @Test
    @DisplayName("Core availability gate should pass at 297/300")
    void testCoreAvailabilityBoundaryPasses() {
        assertEquals(0.99, availability(297, 300), EPS);
        assertTrue(meetsCoreAvailabilityGate(297, 300));
    }

    @Test
    @DisplayName("Core availability gate should fail at 296/300")
    void testCoreAvailabilityBelowThresholdFails() {
        assertFalse(meetsCoreAvailabilityGate(296, 300));
    }

    @Test
    @DisplayName("Save POFOD gate should pass at 10/2000")
    void testSavePofodBoundaryPasses() {
        assertEquals(0.005, pofod(10, 2000), EPS);
        assertTrue(meetsSavePofodGate(10, 2000));
    }

    @Test
    @DisplayName("Save POFOD gate should fail at 11/2000")
    void testSavePofodAboveThresholdFails() {
        assertFalse(meetsSavePofodGate(11, 2000));
    }

    @Test
    @DisplayName("NIST reference test duration should be 23h for MTTF target 10h")
    void testNistReferenceDurationForMttf10h() {
        double requiredHours = nistQualificationDurationHours(MIN_MTTF_HOURS);
        assertEquals(23.0, requiredHours, EPS);
    }

    @Test
    @DisplayName("Release evidence run should require 24h without crash")
    void testReleaseEvidenceRunGate() {
        assertTrue(meetsReleaseEvidenceRun(0, 24.0));
        assertFalse(meetsReleaseEvidenceRun(1, 24.0));
        assertFalse(meetsReleaseEvidenceRun(0, 23.99));
    }

    @Test
    @DisplayName("Combined release candidate gate should require all metrics")
    void testCombinedReleaseGate() {
        ReliabilitySnapshot pass = new ReliabilitySnapshot(
                1,
                10.0,
                297,
                300,
                10,
                2000);

        ReliabilitySnapshot failRocof = new ReliabilitySnapshot(
                2,
                10.0,
                297,
                300,
                10,
                2000);

        ReliabilitySnapshot failAvail = new ReliabilitySnapshot(
                1,
                10.0,
                296,
                300,
                10,
                2000);

        ReliabilitySnapshot failPofod = new ReliabilitySnapshot(
                1,
                10.0,
                297,
                300,
                11,
                2000);

        assertTrue(meetsReleaseCandidateGate(pass));
        assertFalse(meetsReleaseCandidateGate(failRocof));
        assertFalse(meetsReleaseCandidateGate(failAvail));
        assertFalse(meetsReleaseCandidateGate(failPofod));
    }

    private static boolean meetsMatchGate(int crashes, double hours) {
        double rocof = rocofPerHour(crashes, hours);
        double mttf = mttfHours(rocof);
        return rocof <= MAX_ROCOF_PER_HOUR + EPS && mttf + EPS >= MIN_MTTF_HOURS;
    }

    private static boolean meetsCoreAvailabilityGate(int success, int total) {
        return availability(success, total) + EPS >= MIN_CORE_AVAILABILITY;
    }

    private static boolean meetsSavePofodGate(int failures, int total) {
        return pofod(failures, total) <= MAX_SAVE_POFOD + EPS;
    }

    private static boolean meetsReleaseEvidenceRun(int crashes, double hours) {
        return crashes == 0 && hours + EPS >= 24.0;
    }

    private static boolean meetsReleaseCandidateGate(ReliabilitySnapshot snapshot) {
        return meetsMatchGate(snapshot.matchCrashes, snapshot.matchHours)
                && meetsCoreAvailabilityGate(snapshot.coreSuccesses, snapshot.coreTotal)
                && meetsSavePofodGate(snapshot.saveFailures, snapshot.saveTotal);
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

    private static double nistQualificationDurationHours(double targetMttfHours) {
        if (targetMttfHours <= 0.0) {
            throw new IllegalArgumentException("targetMttfHours must be > 0");
        }
        return NIST_FACTOR_90_CONF_ZERO_FAILURES * targetMttfHours;
    }
}
