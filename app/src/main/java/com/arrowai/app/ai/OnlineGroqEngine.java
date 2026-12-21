package com.arrowai.app.ai;

import androidx.annotation.NonNull;

import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.dto.ChatCompletionRequest;
import com.arrowai.app.data.remote.dto.ChatMessageDto;
import com.arrowai.app.ui.chat.ChatMessage;
import com.arrowai.app.util.AppExecutors;

import java.util.ArrayList;
import java.util.List;

/**
 * Executes streaming chat completions against Groq through the secure backend proxy.
 */
public class OnlineGroqEngine implements AiEngine {

    private static final String SYSTEM_PROMPT =
            "You are ARROW AI, a sharp, helpful personal AI companion. Format responses cleanly with Markdown and fenced code blocks when helpful.";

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
        cancelled = false;
        String baseUrl = preferences.getBackendUrl();
        String modelId = preferences.getSelectedOnlineModel();

        List<ChatMessageDto> payloadMessages = buildMessageList(
                conversationHistory, userPrompt, attachmentName, attachmentContent);
        ChatCompletionRequest request = new ChatCompletionRequest(
                modelId, payloadMessages, true, 0.7, 2048);

        executors.networkIo().execute(() -> {
            callback.onStatusChanged("Streaming from Groq (" + modelId + ")…");
            StringBuilder accumulated = new StringBuilder();
            streamClient.streamCompletion(baseUrl, request, new GroqStreamClient.StreamListener() {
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
                        callback.onCompleted(accumulated.toString(), modelId, "Online · Groq");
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

    public static List<ChatMessageDto> buildMessageList(
            List<ChatMessage> history,
            String userPrompt,
            String attachmentName,
            String attachmentContent
    ) {
        List<ChatMessageDto> list = new ArrayList<>();
        list.add(new ChatMessageDto("system", SYSTEM_PROMPT));

        if (history != null) {
            int start = Math.max(0, history.size() - 12);
            for (int i = start; i < history.size(); i++) {
                ChatMessage msg = history.get(i);
                if (msg.getContent() == null || msg.getContent().trim().isEmpty()) {
                    continue;
                }
                String content = msg.getContent();
                if (ChatMessage.ROLE_USER.equals(msg.getRole())
                        && msg.getAttachmentContent() != null
                        && !msg.getAttachmentContent().isEmpty()) {
                    content = content + "\n\n[Attached " + msg.getAttachmentName() + "]:\n" + msg.getAttachmentContent();
                }
                list.add(new ChatMessageDto(msg.getRole(), content));
            }
        }

        String finalUserPrompt = userPrompt == null ? "" : userPrompt;
        if (attachmentName != null && attachmentContent != null && !attachmentContent.isEmpty()) {
            finalUserPrompt = finalUserPrompt + "\n\n[Attached " + attachmentName + "]:\n" + attachmentContent;
        }
        if (!finalUserPrompt.trim().isEmpty()) {
            list.add(new ChatMessageDto("user", finalUserPrompt.trim()));
        }
        return list;
    }
}
