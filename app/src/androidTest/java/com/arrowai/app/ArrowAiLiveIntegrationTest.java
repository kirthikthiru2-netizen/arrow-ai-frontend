package com.arrowai.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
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

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import retrofit2.Response;

/**
 * Live end-to-end integration test for 8 GB RAM Gemma 4 E4B-it LiteRT-LM inference and live Groq proxy.
 */
@RunWith(AndroidJUnit4.class)
public class ArrowAiLiveIntegrationTest {

    private static final String TAG = "ArrowLiveTest";

    @Test
    public void liveGroqProxy_streamsResponseFromShieldNetXEnv() throws Exception {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PreferencesManager prefs = new PreferencesManager(ctx);
        prefs.setBackendUrl(PreferencesManager.DEFAULT_BACKEND_URL);
        prefs.setSelectedOnlineModel("openai/gpt-oss-20b");

        GroqStreamClient client = new GroqStreamClient();
        Response<HealthResponse> health = client.createProxyService(prefs.getBackendUrl()).checkHealth().execute();
        assertTrue("Proxy /health must succeed", health.isSuccessful() && health.body() != null);
        assertTrue("Proxy must load Groq keys", health.body().groqConfigured);

        OnlineGroqEngine onlineEngine = new OnlineGroqEngine(prefs, client);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> replyRef = new AtomicReference<>("");
        AtomicReference<String> errRef = new AtomicReference<>(null);

        onlineEngine.generateResponse(
                Collections.emptyList(),
                "Reply with exactly two words: GROQ READY",
                null,
                null,
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) { Log.i(TAG, "Groq status: " + s); }
                    @Override public void onToken(String d) {}
                    @Override public void onCompleted(String full, String model, String src) {
                        replyRef.set(full);
                        latch.countDown();
                    }
                    @Override public void onError(int code, String err) {
                        errRef.set("HTTP " + code + ": " + err);
                        latch.countDown();
                    }
                }
        );

        assertTrue("Timed out waiting for Groq response", latch.await(45, TimeUnit.SECONDS));
        assertTrue("Groq error: " + errRef.get(), errRef.get() == null);
        assertFalse("Groq reply should be non-empty", replyRef.get().trim().isEmpty());
        Log.i(TAG, "LIVE_GROQ_REPLY=" + replyRef.get());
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
}
