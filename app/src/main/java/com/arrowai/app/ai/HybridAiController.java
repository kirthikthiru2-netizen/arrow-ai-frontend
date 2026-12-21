package com.arrowai.app.ai;

import androidx.annotation.NonNull;

import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.ui.chat.ChatMessage;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates automatic online/offline routing between Groq Cloud and local LiteRT-LM Gemma 4 E4B-it.
 */
public class HybridAiController {

    public interface EnvironmentProbe {
        String getRoutingMode();
        boolean isInternetAvailable();
        boolean isOfflineModelReady();
        String getOfflineUnavailableReason();
    }

    private final AiEngine onlineEngine;
    private final AiEngine offlineEngine;
    private final EnvironmentProbe probe;
    private volatile AiEngine activeEngine;

    public HybridAiController(
            @NonNull PreferencesManager preferences,
            @NonNull com.arrowai.app.util.NetworkMonitor networkMonitor,
            @NonNull OnlineGroqEngine onlineEngine,
            @NonNull OfflineGemmaEngine offlineEngine
    ) {
        this(onlineEngine, offlineEngine, new EnvironmentProbe() {
            @Override
            public String getRoutingMode() {
                return preferences.getRoutingMode();
            }

            @Override
            public boolean isInternetAvailable() {
                return networkMonitor.isInternetCurrentlyAvailable();
            }

            @Override
            public boolean isOfflineModelReady() {
                return offlineEngine.isAvailableForInference();
            }

            @Override
            public String getOfflineUnavailableReason() {
                return offlineEngine.getUnavailableReason();
            }
        });
    }

    public HybridAiController(
            @NonNull AiEngine onlineEngine,
            @NonNull AiEngine offlineEngine,
            @NonNull EnvironmentProbe probe
    ) {
        this.onlineEngine = onlineEngine;
        this.offlineEngine = offlineEngine;
        this.probe = probe;
    }

    public void generate(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            @NonNull AiEngine.GenerationCallback callback
    ) {
        generate(conversationHistory, userPrompt, attachmentName, attachmentContent, null, callback);
    }

    public void generate(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            String attachmentImagePath,
            @NonNull AiEngine.GenerationCallback callback
    ) {
        String mode = probe.getRoutingMode();
        boolean hasInternet = probe.isInternetAvailable();

        if (PreferencesManager.MODE_OFFLINE.equals(mode)) {
            runOffline(conversationHistory, userPrompt, attachmentName, attachmentContent,
                    attachmentImagePath, null, callback);
            return;
        }

        if (PreferencesManager.MODE_ONLINE.equals(mode)) {
            if (!hasInternet) {
                callback.onError(-10,
                        "Online mode is selected, but internet connectivity is unavailable. Switch to Auto or Offline mode to use Gemma 4 E4B-it.");
                return;
            }
            activeEngine = onlineEngine;
            onlineEngine.generateResponse(
                    conversationHistory, userPrompt, attachmentName, attachmentContent,
                    attachmentImagePath, callback);
            return;
        }

        // Auto hybrid routing
        if (!hasInternet) {
            callback.onStatusChanged("Offline · Switching to local Gemma 4 E4B-it…");
            runOffline(conversationHistory, userPrompt, attachmentName, attachmentContent,
                    attachmentImagePath, "No internet connection detected", callback);
            return;
        }

        activeEngine = onlineEngine;
        AtomicBoolean receivedAnyToken = new AtomicBoolean(false);
        onlineEngine.generateResponse(
                conversationHistory,
                userPrompt,
                attachmentName,
                attachmentContent,
                attachmentImagePath,
                new AiEngine.GenerationCallback() {
                    @Override
                    public void onStatusChanged(String statusMessage) {
                        callback.onStatusChanged(statusMessage);
                    }

                    @Override
                    public void onToken(String partialDelta) {
                        if (partialDelta != null && !partialDelta.isEmpty()) {
                            receivedAnyToken.set(true);
                        }
                        callback.onToken(partialDelta);
                    }

                    @Override
                    public void onCompleted(String fullResponse, String modelUsed, String sourceMode) {
                        callback.onCompleted(fullResponse, modelUsed, sourceMode);
                    }

                    @Override
                    public void onError(int errorCode, String errorMessage) {
                        if (receivedAnyToken.get()) {
                            callback.onError(errorCode, errorMessage);
                            return;
                        }
                        callback.onStatusChanged("Groq unavailable · Falling back to local Gemma 4 E4B-it…");
                        runOffline(conversationHistory, userPrompt, attachmentName, attachmentContent,
                                attachmentImagePath, "Groq failed (" + errorMessage + ")", callback);
                    }
                }
        );
    }

    private void runOffline(
            List<ChatMessage> history,
            String prompt,
            String attachmentName,
            String attachmentContent,
            String attachmentImagePath,
            String priorReason,
            AiEngine.GenerationCallback callback
    ) {
        if (!probe.isOfflineModelReady()) {
            String offlineReason = probe.getOfflineUnavailableReason();
            String combined = (priorReason == null || priorReason.isEmpty())
                    ? offlineReason
                    : priorReason + ". Offline Gemma 4 E4B-it is unavailable: " + offlineReason;
            callback.onError(-11, combined);
            return;
        }
        activeEngine = offlineEngine;
        offlineEngine.generateResponse(
                history, prompt, attachmentName, attachmentContent, attachmentImagePath, callback);
    }

    public void stopGeneration() {
        AiEngine engine = activeEngine;
        if (engine != null) {
            engine.stopGeneration();
        }
        onlineEngine.stopGeneration();
        offlineEngine.stopGeneration();
    }
}
