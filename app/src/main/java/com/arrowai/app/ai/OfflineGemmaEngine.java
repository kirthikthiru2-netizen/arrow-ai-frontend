package com.arrowai.app.ai;

import android.content.Context;

import androidx.annotation.NonNull;

import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.ModelDownloadManager;
import com.arrowai.app.ui.chat.AttachmentHelper;
import com.arrowai.app.ui.chat.ChatMessage;
import com.arrowai.app.util.AppExecutors;
import com.google.ai.edge.litertlm.Backend;
import com.google.ai.edge.litertlm.Content;
import com.google.ai.edge.litertlm.Contents;
import com.google.ai.edge.litertlm.Conversation;
import com.google.ai.edge.litertlm.ConversationConfig;
import com.google.ai.edge.litertlm.Engine;
import com.google.ai.edge.litertlm.EngineConfig;
import com.google.ai.edge.litertlm.Message;
import com.google.ai.edge.litertlm.MessageCallback;
import com.google.ai.edge.litertlm.SamplerConfig;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Native on-device Gemma 4 E4B-it inference engine powered by Google LiteRT-LM (text + multimodal vision).
 */
public class OfflineGemmaEngine implements AiEngine {

    public interface ModelStateListener {
        void onModelStateChanged(boolean loaded, String description);
    }

    private static final String OFFLINE_SYSTEM_PROMPT =
            "You are ARROW AI running locally on-device with Gemma 4 E4B-it. Be concise, accurate, and format code cleanly in Markdown.";
    private static final int MAX_TOKENS_8GB_CLASS = 1536;
    private static final int MAX_TOKENS_HIGH_RAM = 2048;

    private final Context appContext;
    private final PreferencesManager preferences;
    private final ModelDownloadManager downloadManager;
    private final AppExecutors executors;

    private Engine engine;
    private Conversation activeConversation;
    private String loadedAccelerator = "";
    private boolean loadedWithVision = false;
    private final AtomicBoolean generating = new AtomicBoolean(false);
    private volatile boolean stopRequested = false;
    private ModelStateListener stateListener;

    public OfflineGemmaEngine(
            @NonNull Context context,
            @NonNull PreferencesManager preferences,
            @NonNull ModelDownloadManager downloadManager
    ) {
        this.appContext = context.getApplicationContext();
        this.preferences = preferences;
        this.downloadManager = downloadManager;
        this.executors = AppExecutors.getInstance();
    }

    public void setModelStateListener(ModelStateListener listener) {
        this.stateListener = listener;
    }

    public boolean isModelLoaded() {
        return engine != null && engine.isInitialized();
    }

    public boolean isAvailableForInference() {
        DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(appContext);
        return report.compatible && downloadManager.isModelDownloaded();
    }

    public String getUnavailableReason() {
        DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(appContext);
        if (!report.compatible) {
            return report.message;
        }
        if (!downloadManager.isModelDownloaded()) {
            return "Gemma 4 E4B-it (.litertlm) is not downloaded yet. Open Settings → AI Models to download or import gemma-4-E4B-it.litertlm.";
        }
        return "";
    }

    @Override
    public void generateResponse(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            GenerationCallback callback
    ) {
        generateResponse(conversationHistory, userPrompt, attachmentName, attachmentContent, null, callback);
    }

    @Override
    public void generateResponse(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            String attachmentImagePath,
            GenerationCallback callback
    ) {
        stopRequested = false;
        executors.inference().execute(() -> {
            DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(appContext);
            if (!report.compatible) {
                callback.onError(-2, report.message);
                return;
            }
            if (!downloadManager.isModelDownloaded()) {
                callback.onError(-3, getUnavailableReason());
                return;
            }

            byte[] currentImageBytes = AttachmentHelper.readImageBytes(attachmentImagePath);
            boolean needsVision = currentImageBytes != null && currentImageBytes.length > 0;

            try {
                if (!ensureEngineLoaded(callback, needsVision)) {
                    return;
                }
                if (stopRequested) {
                    callback.onCompleted("_Generation stopped._", PreferencesManager.OFFLINE_MODEL_ID, "Offline · Gemma 4");
                    return;
                }

                callback.onStatusChanged(needsVision
                        ? "Preparing Gemma 4 E4B-it multimodal vision context…"
                        : "Preparing Gemma 4 E4B-it context…");
                closeActiveConversation();

                List<Message> initialMessages = buildLiteRtHistory(conversationHistory);
                ConversationConfig convConfig = new ConversationConfig(
                        Contents.Companion.of(OFFLINE_SYSTEM_PROMPT),
                        initialMessages,
                        Collections.emptyList(),
                        new SamplerConfig(40, 0.95, 0.7, 0)
                );
                activeConversation = engine.createConversation(convConfig);

                String fullPrompt = userPrompt == null ? "" : userPrompt.trim();
                if (currentImageBytes == null
                        && attachmentName != null
                        && attachmentContent != null
                        && !attachmentContent.isEmpty()) {
                    fullPrompt = fullPrompt + "\n\n[Attached " + attachmentName + "]:\n" + attachmentContent;
                }
                if (fullPrompt.isEmpty() && currentImageBytes != null) {
                    fullPrompt = "Describe and analyze this image.";
                }

                generating.set(true);
                callback.onStatusChanged("Generating on-device with Gemma 4 E4B-it (" + loadedAccelerator + ")…");

                StringBuilder accumulated = new StringBuilder();
                CountDownLatch doneLatch = new CountDownLatch(1);
                final Throwable[] streamFailure = new Throwable[1];

                MessageCallback streamCallback = new MessageCallback() {
                    @Override
                    public void onMessage(@NonNull Message message) {
                        if (stopRequested) {
                            return;
                        }
                        String chunk = extractText(message);
                        if (!chunk.isEmpty()) {
                            accumulated.append(chunk);
                            callback.onToken(chunk);
                        }
                    }

                    @Override
                    public void onDone() {
                        doneLatch.countDown();
                    }

                    @Override
                    public void onError(@NonNull Throwable throwable) {
                        streamFailure[0] = throwable;
                        doneLatch.countDown();
                    }
                };

                if (currentImageBytes != null) {
                    List<Content> parts = new ArrayList<>();
                    parts.add(new Content.ImageBytes(currentImageBytes));
                    parts.add(new Content.Text(fullPrompt));
                    activeConversation.sendMessageStream(Contents.Companion.of(parts), streamCallback);
                } else {
                    activeConversation.sendMessageStream(fullPrompt, streamCallback);
                }

                doneLatch.await();
                generating.set(false);

                if (streamFailure[0] != null) {
                    callback.onError(-4, "LiteRT-LM inference error: " + streamFailure[0].getMessage());
                } else {
                    callback.onCompleted(
                            accumulated.toString(),
                            PreferencesManager.OFFLINE_MODEL_ID,
                            "Offline · Gemma 4 (" + loadedAccelerator + ")"
                    );
                }
            } catch (OutOfMemoryError oom) {
                generating.set(false);
                unloadModelSync();
                callback.onError(-5, "Out of memory while running Gemma 4 E4B-it. Model unloaded to protect app stability.");
            } catch (Throwable t) {
                generating.set(false);
                callback.onError(-6, "Offline inference failed: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
            }
        });
    }

    @Override
    public void stopGeneration() {
        stopRequested = true;
        Conversation conv = activeConversation;
        if (conv != null) {
            try {
                conv.cancelProcess();
            } catch (Exception ignored) {
            }
        }
    }

    public void unloadModel() {
        executors.inference().execute(this::unloadModelSync);
    }

    public void onLowMemoryTrim() {
        if (!generating.get() && isModelLoaded()) {
            unloadModel();
        }
    }

    private void unloadModelSync() {
        closeActiveConversation();
        if (engine != null) {
            try {
                engine.close();
            } catch (Exception ignored) {
            }
            engine = null;
        }
        loadedAccelerator = "";
        loadedWithVision = false;
        notifyState(false, "Model unloaded from RAM");
    }

    private void closeActiveConversation() {
        if (activeConversation != null) {
            try {
                activeConversation.close();
            } catch (Exception ignored) {
            }
            activeConversation = null;
        }
    }

    private boolean ensureEngineLoaded(GenerationCallback callback, boolean needsVision) {
        String desiredAccel = preferences.getOfflineAccelerator();
        boolean visionSatisfied = !needsVision || loadedWithVision;
        if (engine != null && engine.isInitialized() && desiredAccel.equals(loadedAccelerator) && visionSatisfied) {
            return true;
        }
        unloadModelSync();

        File modelFile = downloadManager.getModelFile();
        callback.onStatusChanged("Loading Gemma 4 E4B-it (" + desiredAccel + (needsVision ? " + Vision" : "") + ") into memory…");

        Backend primaryBackend = resolveBackend(desiredAccel);
        Backend visionBackend = needsVision ? new Backend.CPU() : null;
        try {
            initializeWithBackend(modelFile.getAbsolutePath(), primaryBackend, visionBackend, desiredAccel, needsVision);
            return true;
        } catch (Throwable primaryErr) {
            if (!"CPU".equals(desiredAccel)) {
                callback.onStatusChanged("Accelerator " + desiredAccel + " unavailable, falling back to CPU…");
                try {
                    initializeWithBackend(modelFile.getAbsolutePath(), new Backend.CPU(), visionBackend, "CPU", needsVision);
                    return true;
                } catch (Throwable cpuErr) {
                    callback.onError(-7, "Failed to initialize LiteRT-LM Gemma 4 E4B-it: " + cpuErr.getMessage());
                    return false;
                }
            }
            callback.onError(-7, "Failed to initialize LiteRT-LM Gemma 4 E4B-it: " + primaryErr.getMessage());
            return false;
        }
    }

    private void initializeWithBackend(
            String modelPath,
            Backend backend,
            Backend visionBackend,
            String accelLabel,
            boolean enableVision
    ) {
        String cacheDir = appContext.getCacheDir() != null ? appContext.getCacheDir().getAbsolutePath() : null;
        DeviceCompatibilityChecker.Report compat = DeviceCompatibilityChecker.evaluate(appContext);
        int maxTokens = compat.totalRamGb < 9.5 ? MAX_TOKENS_8GB_CLASS : MAX_TOKENS_HIGH_RAM;
        Integer maxImages = enableVision ? 2 : null;
        EngineConfig config = new EngineConfig(
                modelPath,
                backend,
                visionBackend,
                null,
                maxTokens,
                maxImages,
                cacheDir
        );
        Engine newEngine = new Engine(config);
        newEngine.initialize();
        this.engine = newEngine;
        this.loadedAccelerator = accelLabel;
        this.loadedWithVision = enableVision;
        notifyState(true, "Loaded in RAM (" + accelLabel + (enableVision ? "+Vision" : "") + ")");
    }

    private Backend resolveBackend(String accelerator) {
        if ("GPU".equalsIgnoreCase(accelerator)) {
            return new Backend.GPU();
        }
        if ("NPU".equalsIgnoreCase(accelerator)) {
            return new Backend.NPU();
        }
        return new Backend.CPU();
    }

    private List<Message> buildLiteRtHistory(List<ChatMessage> history) {
        List<Message> list = new ArrayList<>();
        if (history == null) {
            return list;
        }
        int start = Math.max(0, history.size() - 8);
        for (int i = start; i < history.size(); i++) {
            ChatMessage item = history.get(i);
            String body = item.getContent() == null ? "" : item.getContent().trim();
            if (body.isEmpty() && item.getAttachmentName() != null) {
                body = "[Attached " + item.getAttachmentName() + "]";
            }
            if (body.isEmpty()) {
                continue;
            }
            if (ChatMessage.ROLE_USER.equals(item.getRole())) {
                list.add(Message.Companion.user(body));
            } else {
                list.add(Message.Companion.model(body));
            }
        }
        return list;
    }

    private String extractText(Message message) {
        Contents contents = message.getContents();
        if (contents == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Content content : contents.getContents()) {
            if (content instanceof Content.Text) {
                sb.append(((Content.Text) content).getText());
            }
        }
        return sb.toString();
    }

    private void notifyState(boolean loaded, String desc) {
        if (stateListener != null) {
            AppExecutors.getInstance().mainThread().execute(() -> stateListener.onModelStateChanged(loaded, desc));
        }
    }
}
