package com.arrowai.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.arrowai.app.ai.AiEngine;
import com.arrowai.app.ai.DeviceCompatibilityChecker;
import com.arrowai.app.ai.OfflineGemmaEngine;
import com.arrowai.app.ai.OnlineGroqEngine;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.ModelDownloadManager;
import com.arrowai.app.data.remote.dto.HealthResponse;
import com.arrowai.app.ui.chat.AttachmentHelper;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import retrofit2.Response;

/**
 * Live end-to-end integration tests for authenticated Groq text/vision streaming
 * and on-device 8 GB RAM Gemma 4 E4B-it LiteRT-LM inference.
 */
@RunWith(AndroidJUnit4.class)
public class ArrowAiLiveIntegrationTest {

    private static final String TAG = "ArrowLiveTest";

    @Test
    public void liveGroqProxy_streamsTextAndVisionWithAuth() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String proxyToken = InstrumentationRegistry.getArguments().getString("proxyToken", "");

        PreferencesManager prefs = new PreferencesManager(ctx);
        prefs.setBackendUrl(PreferencesManager.DEFAULT_BACKEND_URL);
        prefs.setProxyAuthToken(proxyToken);
        prefs.setSelectedOnlineModel("openai/gpt-oss-20b");

        GroqStreamClient client = new GroqStreamClient();
        Response<HealthResponse> health = client.createProxyService(prefs.getBackendUrl(), proxyToken)
                .checkHealth()
                .execute();
        assertTrue("Proxy /health must succeed", health.isSuccessful() && health.body() != null);
        assertTrue("Proxy must load Groq keys", health.body().groqConfigured);

        // 1. Live streaming text test
        OnlineGroqEngine onlineEngine = new OnlineGroqEngine(prefs, client);
        CountDownLatch textLatch = new CountDownLatch(1);
        AtomicReference<String> textReply = new AtomicReference<>("");
        AtomicReference<String> textErr = new AtomicReference<>(null);

        onlineEngine.generateResponse(
                Collections.emptyList(),
                "Reply with exactly two words: GROQ READY",
                null,
                null,
                null,
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) { Log.i(TAG, "Groq status: " + s); }
                    @Override public void onToken(String d) {}
                    @Override public void onCompleted(String full, String model, String src) {
                        textReply.set(full);
                        textLatch.countDown();
                    }
                    @Override public void onError(int code, String err) {
                        textErr.set("HTTP " + code + ": " + err);
                        textLatch.countDown();
                    }
                }
        );

        assertTrue("Timed out waiting for Groq response", textLatch.await(45, TimeUnit.SECONDS));
        assertTrue("Groq text error: " + textErr.get(), textErr.get() == null);
        assertFalse("Groq reply should be non-empty", textReply.get().trim().isEmpty());
        Log.i(TAG, "LIVE_GROQ_REPLY=" + textReply.get());

        // 2. Live multimodal image understanding test (with auto vision-model routing from openai/gpt-oss-20b -> qwen/qwen3.8-27b)
        File rawPng = new File(ctx.getCacheDir(), "test_red_square.png");
        Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.RED);
        try (FileOutputStream fos = new FileOutputStream(rawPng)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } finally {
            bmp.recycle();
        }
        AttachmentHelper.AttachmentData imgData = AttachmentHelper.readFromUri(ctx, Uri.fromFile(rawPng));
        assertNotNull("AttachmentHelper should process image URI", imgData);
        assertTrue("AttachmentData should mark isImage=true", imgData.isImage);
        assertNotNull("AttachmentData should write local JPEG path", imgData.imagePath);

        CountDownLatch visionLatch = new CountDownLatch(1);
        AtomicReference<String> visionReply = new AtomicReference<>("");
        AtomicReference<String> visionModel = new AtomicReference<>("");
        AtomicReference<String> visionErr = new AtomicReference<>(null);

        onlineEngine.generateResponse(
                Collections.emptyList(),
                "What single color dominates this square image? Reply with one word.",
                imgData.displayName,
                imgData.extractedText,
                imgData.imagePath,
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) { Log.i(TAG, "Vision status: " + s); }
                    @Override public void onToken(String d) {}
                    @Override public void onCompleted(String full, String model, String src) {
                        visionReply.set(full);
                        visionModel.set(model);
                        visionLatch.countDown();
                    }
                    @Override public void onError(int code, String err) {
                        visionErr.set("HTTP " + code + ": " + err);
                        visionLatch.countDown();
                    }
                }
        );

        assertTrue("Timed out waiting for Groq Vision response", visionLatch.await(45, TimeUnit.SECONDS));
        assertTrue("Groq Vision error: " + visionErr.get(), visionErr.get() == null);
        assertTrue("Expected red color recognition, got: " + visionReply.get(),
                visionReply.get().toLowerCase().contains("red"));
        assertTrue("Expected auto-routed vision model", OnlineGroqEngine.isLikelyVisionModel(visionModel.get()));
        Log.i(TAG, "LIVE_GROQ_VISION_MODEL=" + visionModel.get() + " REPLY=" + visionReply.get());
    }

    @Test
    public void liveOfflineGemma4E4B_runsOn8GbRamDevice() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DeviceCompatibilityChecker.Report compat = DeviceCompatibilityChecker.evaluate(ctx);
        Log.i(TAG, "COMPAT_REPORT=" + compat.message);
        assertTrue("8 GB device should pass Gemma 4 E4B-it compatibility: " + compat.message, compat.compatible);

        ModelDownloadManager dlMgr = new ModelDownloadManager(ctx);
        assertTrue("Expected gemma-4-E4B-it.litertlm in files/models/", dlMgr.isModelDownloaded());

        PreferencesManager prefs = new PreferencesManager(ctx);
        prefs.setOfflineAccelerator("CPU");

        OfflineGemmaEngine gemmaEngine = new OfflineGemmaEngine(ctx, prefs, dlMgr);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> replyRef = new AtomicReference<>("");
        AtomicReference<String> errRef = new AtomicReference<>(null);

        gemmaEngine.generateResponse(
                Collections.emptyList(),
                "Say hello in 5 words.",
                null,
                null,
                null,
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) { Log.i(TAG, "Gemma status: " + s); }
                    @Override public void onToken(String d) { Log.i(TAG, "Gemma chunk: " + d); }
                    @Override public void onCompleted(String full, String model, String src) {
                        replyRef.set(full);
                        latch.countDown();
                    }
                    @Override public void onError(int code, String err) {
                        errRef.set("Code " + code + ": " + err);
                        latch.countDown();
                    }
                }
        );

        assertTrue("Timed out waiting for Gemma 4 E4B-it inference", latch.await(600, TimeUnit.SECONDS));
        gemmaEngine.unloadModel();

        assertNotNull(replyRef.get());
        assertTrue("Gemma error: " + errRef.get(), errRef.get() == null);
        assertFalse("Gemma reply should be non-empty", replyRef.get().trim().isEmpty());
        Log.i(TAG, "LIVE_GEMMA_REPLY=" + replyRef.get());
    }

    @Test
    public void liveOfflineGemma4E4BVision_analyzesImageOn8GbDevice() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        DeviceCompatibilityChecker.Report compat = DeviceCompatibilityChecker.evaluate(ctx);
        assertTrue("8 GB device should pass Gemma 4 E4B-it compatibility: " + compat.message, compat.compatible);

        ModelDownloadManager dlMgr = new ModelDownloadManager(ctx);
        assertTrue("Expected gemma-4-E4B-it.litertlm in files/models/", dlMgr.isModelDownloaded());

        File rawPng = new File(ctx.getCacheDir(), "offline_test_red.png");
        Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.RED);
        try (FileOutputStream fos = new FileOutputStream(rawPng)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } finally {
            bmp.recycle();
        }
        AttachmentHelper.AttachmentData imgData = AttachmentHelper.readFromUri(ctx, Uri.fromFile(rawPng));
        assertNotNull("AttachmentHelper should process image URI", imgData);
        assertTrue("AttachmentData should mark isImage=true", imgData.isImage);

        PreferencesManager prefs = new PreferencesManager(ctx);
        prefs.setOfflineAccelerator("CPU");

        OfflineGemmaEngine gemmaEngine = new OfflineGemmaEngine(ctx, prefs, dlMgr);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> replyRef = new AtomicReference<>("");
        AtomicReference<String> errRef = new AtomicReference<>(null);

        gemmaEngine.generateResponse(
                Collections.emptyList(),
                "What color is this image? Reply in one word.",
                imgData.displayName,
                imgData.extractedText,
                imgData.imagePath,
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) { Log.i(TAG, "Gemma vision status: " + s); }
                    @Override public void onToken(String d) { Log.i(TAG, "Gemma vision chunk: " + d); }
                    @Override public void onCompleted(String full, String model, String src) {
                        replyRef.set(full);
                        latch.countDown();
                    }
                    @Override public void onError(int code, String err) {
                        errRef.set("Code " + code + ": " + err);
                        latch.countDown();
                    }
                }
        );

        assertTrue("Timed out waiting for Gemma 4 E4B-it vision inference", latch.await(600, TimeUnit.SECONDS));
        gemmaEngine.unloadModel();

        assertTrue("Gemma vision error: " + errRef.get(), errRef.get() == null);
        assertFalse("Gemma vision reply should be non-empty", replyRef.get().trim().isEmpty());
        Log.i(TAG, "LIVE_GEMMA_VISION_REPLY=" + replyRef.get());
    }
}
