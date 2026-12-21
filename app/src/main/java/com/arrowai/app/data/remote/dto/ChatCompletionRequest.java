package com.arrowai.app.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * Groq-compatible chat completions request DTO (omits unsupported OpenAI fields).
 */
public class ChatCompletionRequest {

    @SerializedName("model")
    public String model;

    @SerializedName("messages")
    public List<ChatMessageDto> messages;

    @SerializedName("stream")
    public boolean stream;

    @SerializedName("temperature")
    public double temperature;

    @SerializedName("max_completion_tokens")
    public int maxCompletionTokens;

    public ChatCompletionRequest(
            String model,
            List<ChatMessageDto> messages,
            boolean stream,
            double temperature,
            int maxCompletionTokens
    ) {
        this.model = model;
        this.messages = messages;
        this.stream = stream;
        this.temperature = temperature;
        this.maxCompletionTokens = maxCompletionTokens;
    }
}
