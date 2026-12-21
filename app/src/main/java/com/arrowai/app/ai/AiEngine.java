package com.arrowai.app.ai;

import com.arrowai.app.ui.chat.ChatMessage;

import java.util.List;

/**
 * Common abstraction for online Groq and offline LiteRT-LM inference engines.
 */
public interface AiEngine {

    interface GenerationCallback {
        void onStatusChanged(String statusMessage);
        void onToken(String partialDelta);
        void onCompleted(String fullResponse, String modelUsed, String sourceMode);
        void onError(int errorCode, String errorMessage);
    }

    void generateResponse(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            GenerationCallback callback
    );

    default void generateResponse(
            List<ChatMessage> conversationHistory,
            String userPrompt,
            String attachmentName,
            String attachmentContent,
            String attachmentImagePath,
            GenerationCallback callback
    ) {
        generateResponse(conversationHistory, userPrompt, attachmentName, attachmentContent, callback);
    }

    void stopGeneration();
}
