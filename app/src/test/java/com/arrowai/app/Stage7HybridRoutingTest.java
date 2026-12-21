package com.arrowai.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.arrowai.app.ai.AiEngine;
import com.arrowai.app.ai.HybridAiController;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.ui.chat.ChatMessage;

import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stage 7 unit tests validating all HybridAiController online/offline switching and fallback paths.
 */
public class Stage7HybridRoutingTest {

    private static class FakeEngine implements AiEngine {
        private final boolean shouldFail;
        private final String reply;
        private final String source;
        String lastImagePath;

        FakeEngine(boolean shouldFail, String reply, String source) {
            this.shouldFail = shouldFail;
            this.reply = reply;
            this.source = source;
        }

        @Override
        public void generateResponse(List<ChatMessage> h, String p, String an, String ac, GenerationCallback cb) {
            generateResponse(h, p, an, ac, null, cb);
        }

        @Override
        public void generateResponse(List<ChatMessage> h, String p, String an, String ac, String imagePath, GenerationCallback cb) {
            this.lastImagePath = imagePath;
            if (shouldFail) {
                cb.onError(503, "Proxy unreachable");
            } else {
                cb.onToken(reply);
                cb.onCompleted(reply, source, source);
            }
        }

        @Override
        public void stopGeneration() {
        }
    }

    @Test
    public void autoMode_fallsBackToLocalGemmaWhenGroqFails() {
        HybridAiController controller = new HybridAiController(
                new FakeEngine(true, "", "Groq"),
                new FakeEngine(false, "Local Gemma reply", "Gemma 4 E4B-it"),
                new HybridAiController.EnvironmentProbe() {
                    @Override public String getRoutingMode() { return PreferencesManager.MODE_AUTO; }
                    @Override public boolean isInternetAvailable() { return true; }
                    @Override public boolean isOfflineModelReady() { return true; }
                    @Override public String getOfflineUnavailableReason() { return ""; }
                }
        );

        AtomicReference<String> result = new AtomicReference<>();
        controller.generate(Collections.emptyList(), "hi", null, null, new AiEngine.GenerationCallback() {
            @Override public void onStatusChanged(String s) {}
            @Override public void onToken(String d) {}
            @Override public void onCompleted(String full, String model, String src) { result.set(full); }
            @Override public void onError(int code, String err) { result.set("ERR:" + err); }
        });
        assertEquals("Local Gemma reply", result.get());
    }

    @Test
    public void autoMode_explainsWhenOfflineAndGemmaIncompatible() {
        HybridAiController controller = new HybridAiController(
                new FakeEngine(false, "Online", "Groq"),
                new FakeEngine(false, "Offline", "Gemma"),
                new HybridAiController.EnvironmentProbe() {
                    @Override public String getRoutingMode() { return PreferencesManager.MODE_AUTO; }
                    @Override public boolean isInternetAvailable() { return false; }
                    @Override public boolean isOfflineModelReady() { return false; }
                    @Override public String getOfflineUnavailableReason() {
                        return "Insufficient device RAM (4.0 GB detected).";
                    }
                }
        );

        AtomicReference<String> errorOut = new AtomicReference<>();
        controller.generate(Collections.emptyList(), "hi", null, null, new AiEngine.GenerationCallback() {
            @Override public void onStatusChanged(String s) {}
            @Override public void onToken(String d) {}
            @Override public void onCompleted(String full, String model, String src) {}
            @Override public void onError(int code, String err) { errorOut.set(err); }
        });
        assertTrue(errorOut.get().contains("Insufficient device RAM"));
    }

    @Test
    public void manualOnlineMode_withoutInternet_reportsClearError() {
        HybridAiController controller = new HybridAiController(
                new FakeEngine(false, "Online", "Groq"),
                new FakeEngine(false, "Offline", "Gemma"),
                new HybridAiController.EnvironmentProbe() {
                    @Override public String getRoutingMode() { return PreferencesManager.MODE_ONLINE; }
                    @Override public boolean isInternetAvailable() { return false; }
                    @Override public boolean isOfflineModelReady() { return true; }
                    @Override public String getOfflineUnavailableReason() { return ""; }
                }
        );

        AtomicReference<String> errorOut = new AtomicReference<>();
        controller.generate(Collections.emptyList(), "hi", null, null, new AiEngine.GenerationCallback() {
            @Override public void onStatusChanged(String s) {}
            @Override public void onToken(String d) {}
            @Override public void onCompleted(String full, String model, String src) {}
            @Override public void onError(int code, String err) { errorOut.set(err); }
        });
        assertTrue(errorOut.get().contains("Online mode is selected"));
    }

    @Test
    public void autoMode_preservesImageAttachmentPathDuringFallback() {
        FakeEngine online = new FakeEngine(true, "", "Groq");
        FakeEngine offline = new FakeEngine(false, "Described image", "Gemma");
        HybridAiController controller = new HybridAiController(
                online,
                offline,
                new HybridAiController.EnvironmentProbe() {
                    @Override public String getRoutingMode() { return PreferencesManager.MODE_AUTO; }
                    @Override public boolean isInternetAvailable() { return true; }
                    @Override public boolean isOfflineModelReady() { return true; }
                    @Override public String getOfflineUnavailableReason() { return ""; }
                }
        );

        AtomicReference<String> result = new AtomicReference<>();
        controller.generate(Collections.emptyList(), "Describe", "pic.jpg", "[Image]", "/tmp/pic.jpg",
                new AiEngine.GenerationCallback() {
                    @Override public void onStatusChanged(String s) {}
                    @Override public void onToken(String d) {}
                    @Override public void onCompleted(String full, String model, String src) { result.set(full); }
                    @Override public void onError(int code, String err) { result.set("ERR:" + err); }
                });
        assertEquals("Described image", result.get());
        assertEquals("/tmp/pic.jpg", offline.lastImagePath);
    }
}
