package com.arrowai.app.ai;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.dto.ChatCompletionRequest;
import com.arrowai.app.data.remote.dto.ChatMessageDto;
import com.arrowai.app.ui.chat.AttachmentHelper;
import com.arrowai.app.ui.chat.ChatMessage;
import com.arrowai.app.util.AppExecutors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Executes streaming text and multimodal vision completions against Groq through the secure backend proxy.
 */
public class OnlineGroqEngine implements AiEngine {

    private static final String SYSTEM_PROMPT =
            "You are ARROW AI, a sharp, helpful personal AI companion. Format responses cleanly with Markdown and fenced code blocks when helpful.";
    public static final String VISION_FALLBACK_MODEL = "qwen/qwen3.8-27b";

    private final PreferencesManager preferences;
    private final GroqStreamClient streamClient;
    private final AppExecutors executors;
    private volatile boolean cancelled = false;

    public OnlineGroqEngine(@NonNull PreferencesManager preferences, @NonNull GroqStreamClient streamClient) {
        this.preferences = preferences;
        this.streamClient = streamClient;
        this.executors = AppExecutors.getInstance();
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
        cancelled = false;
        String baseUrl = preferences.getBackendUrl();
        String authToken = preferences.getProxyAuthToken();
        String configuredModel = preferences.getSelectedOnlineModel();

        boolean hasCurrentImage = AttachmentHelper.isImagePath(attachmentImagePath);
        String effectiveModel = (hasCurrentImage && !isLikelyVisionModel(configuredModel))
                ? VISION_FALLBACK_MODEL
                : configuredModel;
        boolean includeImages = isLikelyVisionModel(effectiveModel);

        List<ChatMessageDto> payloadMessages = buildMessageList(
                conversationHistory,
                userPrompt,
                attachmentName,
                attachmentContent,
                attachmentImagePath,
                includeImages
        );
        ChatCompletionRequest request = new ChatCompletionRequest(
                effectiveModel, payloadMessages, true, 0.7, 2048);

        executors.networkIo().execute(() -> {
            if (hasCurrentImage && !effectiveModel.equals(configuredModel)) {
                callback.onStatusChanged("Vision attachment · Using Groq " + effectiveModel + "…");
            } else {
                callback.onStatusChanged("Streaming from Groq (" + effectiveModel + ")…");
            }
            StringBuilder accumulated = new StringBuilder();
            streamClient.streamCompletion(baseUrl, authToken, request, new GroqStreamClient.StreamListener() {
                @Override
                public void onToken(String deltaText) {
                    if (cancelled) {
                        return;
                    }
                    accumulated.append(deltaText);
                    callback.onToken(deltaText);
                }

                @Override
                public void onComplete() {
                    if (!cancelled) {
                        callback.onCompleted(accumulated.toString(), effectiveModel, "Online · Groq");
                    }
                }

                @Override
                public void onError(int statusCode, String message) {
                    if (!cancelled) {
                        callback.onError(statusCode, message);
                    }
                }
            });
        });
    }

    @Override
    public void stopGeneration() {
        cancelled = true;
        streamClient.cancelActiveStream();
    }

    public static boolean isLikelyVisionModel(@Nullable String modelId) {
        if (modelId == null) {
            return false;
        }
        String lower = modelId.toLowerCase(Locale.US);
        return lower.contains("qwen")
                || lower.contains("vision")
                || lower.contains("-vl")
                || lower.contains("llama-4");
    }

    public static List<ChatMessageDto> buildMessageList(
            List<ChatMessage> history,
            String userPrompt,
            String attachmentName,
            String attachmentContent
    ) {
        return buildMessageList(history, userPrompt, attachmentName, attachmentContent, null, false);
    }

    public static List<ChatMessageDto> buildMessageList(
            List<ChatMessage> history,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            @Nullable String attachmentImagePath,
            boolean includeImages
    ) {
        List<ChatMessageDto> list = new ArrayList<>();
        list.add(new ChatMessageDto("system", SYSTEM_PROMPT));

        if (history != null) {
            int start = Math.max(0, history.size() - 12);
            for (int i = start; i < history.size(); i++) {
                ChatMessage msg = history.get(i);
                if (msg.getContent() == null || msg.getContent().trim().isEmpty()) {
                    if (!ChatMessage.ROLE_USER.equals(msg.getRole()) || !AttachmentHelper.isImagePath(msg.getAttachmentPath())) {
                        continue;
                    }
                }
                String content = msg.getContent() == null ? "" : msg.getContent();
                if (ChatMessage.ROLE_USER.equals(msg.getRole())) {
                    String dataUrl = includeImages ? AttachmentHelper.encodeImageAsDataUrl(msg.getAttachmentPath()) : null;
                    if (dataUrl != null) {
                        list.add(ChatMessageDto.multimodal(msg.getRole(), content, dataUrl));
                        continue;
                    }
                    if (msg.getAttachmentContent() != null && !msg.getAttachmentContent().isEmpty()) {
                        content = content + "\n\n[Attached " + msg.getAttachmentName() + "]:\n" + msg.getAttachmentContent();
                    }
                }
                list.add(new ChatMessageDto(msg.getRole(), content));
            }
        }

        String finalUserPrompt = userPrompt == null ? "" : userPrompt.trim();
        String currentDataUrl = includeImages ? AttachmentHelper.encodeImageAsDataUrl(attachmentImagePath) : null;
        if (currentDataUrl != null) {
            list.add(ChatMessageDto.multimodal("user", finalUserPrompt, currentDataUrl));
            return list;
        }

        if (attachmentName != null && attachmentContent != null && !attachmentContent.isEmpty()) {
            finalUserPrompt = finalUserPrompt + "\n\n[Attached " + attachmentName + "]:\n" + attachmentContent;
        }
        if (!finalUserPrompt.trim().isEmpty()) {
            list.add(new ChatMessageDto("user", finalUserPrompt.trim()));
        }
        return list;
    }
}
