package com.arrowai.app.ai;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;

import java.io.File;
import java.util.Locale;

/**
 * Evaluates device RAM, CPU ABI, and storage against Gemma 4 E4B-it LiteRT-LM requirements.
 * Prevents OOM crashes by declining < 8 GB devices and distinguishing Google's 12+ GB recommended tier
 * from tight-memory 8 GB operation.
 */
public final class DeviceCompatibilityChecker {

    // Minimum floor for 8 GB class devices (~6.25 GiB reported kernel memory) so offline testing remains possible,
    // while 4-6 GB devices are strictly blocked.
    public static final long MIN_TOTAL_RAM_BYTES = 6_400L * 1024L * 1024L;
    // Google's published LiteRT-LM recommendation for smooth Gemma 4 E4B-it is 12+ GB physical RAM (~10.25 GiB kernel).
    public static final long RECOMMENDED_TOTAL_RAM_BYTES = 10_500L * 1024L * 1024L;
    public static final long MIN_AVAIL_RAM_BYTES = 2_200L * 1024L * 1024L;
    public static final long REQUIRED_STORAGE_BYTES = 3_800L * 1024L * 1024L;

    private DeviceCompatibilityChecker() {
    }

    public static final class Report {
        public final boolean compatible;
        public final boolean recommendedRamTier;
        public final boolean lowFreeMemoryNow;
        public final boolean hasEnoughStorageForDownload;
        public final double totalRamGb;
        public final double availRamGb;
        public final double freeStorageGb;
        public final String primaryAbi;
        public final String message;

        public Report(
                boolean compatible,
                boolean lowFreeMemoryNow,
                boolean hasEnoughStorageForDownload,
                double totalRamGb,
                double availRamGb,
                double freeStorageGb,
                String primaryAbi,
                String message
        ) {
            this(
                    compatible,
                    compatible && totalRamGb >= 10.25,
                    lowFreeMemoryNow,
                    hasEnoughStorageForDownload,
                    totalRamGb,
                    availRamGb,
                    freeStorageGb,
                    primaryAbi,
                    message
            );
        }

        public Report(
                boolean compatible,
                boolean recommendedRamTier,
                boolean lowFreeMemoryNow,
                boolean hasEnoughStorageForDownload,
                double totalRamGb,
                double availRamGb,
                double freeStorageGb,
                String primaryAbi,
                String message
        ) {
            this.compatible = compatible;
            this.recommendedRamTier = recommendedRamTier;
            this.lowFreeMemoryNow = lowFreeMemoryNow;
            this.hasEnoughStorageForDownload = hasEnoughStorageForDownload;
            this.totalRamGb = totalRamGb;
            this.availRamGb = availRamGb;
            this.freeStorageGb = freeStorageGb;
            this.primaryAbi = primaryAbi;
            this.message = message;
        }
    }

    @NonNull
    public static Report evaluate(@NonNull Context context) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        long totalBytes = 0L;
        long availBytes = 0L;
        if (am != null) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            totalBytes = info.totalMem;
            availBytes = info.availMem;
        }

        File filesDir = context.getFilesDir();
        long freeStorageBytes = filesDir != null ? filesDir.getUsableSpace() : 0L;
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown";

        return evaluateValues(totalBytes, availBytes, freeStorageBytes, abi);
    }

    @NonNull
    public static Report evaluateValues(long totalRamBytes, long availRamBytes, long freeStorageBytes, String primaryAbi) {
        double totalGb = totalRamBytes / (1024.0 * 1024.0 * 1024.0);
        double availGb = availRamBytes / (1024.0 * 1024.0 * 1024.0);
        double storageGb = freeStorageBytes / (1024.0 * 1024.0 * 1024.0);

        boolean abiSupported = "arm64-v8a".equals(primaryAbi) || "x86_64".equals(primaryAbi);
        boolean ramOk = totalRamBytes >= MIN_TOTAL_RAM_BYTES;
        boolean recommendedTier = totalRamBytes >= RECOMMENDED_TOTAL_RAM_BYTES;
        boolean freeMemLow = availRamBytes < MIN_AVAIL_RAM_BYTES;
        boolean storageOk = freeStorageBytes >= REQUIRED_STORAGE_BYTES;

        String msg;
        if (!abiSupported) {
            msg = String.format(Locale.US,
                    "Incompatible CPU ABI (%s). LiteRT-LM Gemma 4 E4B-it requires 64-bit arm64-v8a (or x86_64).",
                    primaryAbi);
        } else if (!ramOk) {
            msg = String.format(Locale.US,
                    "Insufficient device RAM (%.1f GB detected). Gemma 4 E4B-it requires at least 8 GB RAM (12+ GB recommended by Google LiteRT-LM); disabled on 4–6 GB devices to prevent OOM crashes.",
                    totalGb);
        } else if (freeMemLow) {
            msg = String.format(Locale.US,
                    "Tight memory: %.1f GB total, %.1f GB currently free (12+ GB recommended). Close background apps before loading Gemma 4 E4B-it.",
                    totalGb, availGb);
        } else if (recommendedTier) {
            msg = String.format(Locale.US,
                    "Compatible (Recommended 12+ GB tier): %.1f GB RAM (%.1f GB free), %s, %.1f GB storage free.",
                    totalGb, availGb, primaryAbi, storageGb);
        } else {
            msg = String.format(Locale.US,
                    "Experimental 8 GB compatibility (%.1f GB RAM, %.1f GB free, %s, %.1f GB storage free). Google recommends 12+ GB RAM for Gemma 4 E4B-it; Android may terminate inference under heavy load.",
                    totalGb, availGb, primaryAbi, storageGb);
        }

        return new Report(
                abiSupported && ramOk,
                abiSupported && recommendedTier,
                freeMemLow,
                storageOk,
                totalGb,
                availGb,
                storageGb,
                primaryAbi,
                msg
        );
    }
}
