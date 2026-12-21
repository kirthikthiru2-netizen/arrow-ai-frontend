package com.arrowai.app.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * OpenAI-compatible chat message payload DTO for Groq requests.
 */
public class ChatMessageDto {

    @SerializedName("role")
    public String role;

    @SerializedName("content")
    public String content;

    public ChatMessageDto(String role, String content) {
        this.role = role;
        this.content = content;
    }
}
