package com.arrowai.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.ai.DeviceCompatibilityChecker;

import org.junit.Test;

/**
 * Stage 6 unit tests verifying strict Gemma 4 E4B-it hardware compatibility guardrails.
 */
public class Stage6OfflineCompatibilityTest {

    @Test
    public void deviceWith4GbOr6GbRam_isRejectedGracefully() {
        long fourGb = 4L * 1024L * 1024L * 1024L;
        long sixGb = 6L * 1024L * 1024L * 1024L;
        long tenGbStorage = 10L * 1024L * 1024L * 1024L;

        DeviceCompatibilityChecker.Report r4 =
                DeviceCompatibilityChecker.evaluateValues(fourGb, 2L * 1024L * 1024L * 1024L, tenGbStorage, "arm64-v8a");
        assertFalse(r4.compatible);
        assertTrue(r4.message.contains("Insufficient device RAM"));

        DeviceCompatibilityChecker.Report r6 =
                DeviceCompatibilityChecker.evaluateValues(sixGb, 3L * 1024L * 1024L * 1024L, tenGbStorage, "arm64-v8a");
        assertFalse(r6.compatible);
    }

    @Test
    public void deviceWith8GbArm64_isCompatible() {
        long eightGb = 8L * 1024L * 1024L * 1024L;
        long avail = 4L * 1024L * 1024L * 1024L;
        long storage = 12L * 1024L * 1024L * 1024L;

        DeviceCompatibilityChecker.Report r8 =
                DeviceCompatibilityChecker.evaluateValues(eightGb, avail, storage, "arm64-v8a");
        assertTrue(r8.compatible);
        assertFalse(r8.lowFreeMemoryNow);
        assertTrue(r8.hasEnoughStorageForDownload);
    }
}
