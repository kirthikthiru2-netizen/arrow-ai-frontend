package com.arrowai.app.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * Response DTO for available Groq models queried through the proxy.
 */
public class GroqModelsResponse {

    @SerializedName("data")
    public List<GroqModelDto> data;

    public static class GroqModelDto {
        @SerializedName("id")
        public String id;

        @SerializedName("owned_by")
        public String ownedBy;

        @SerializedName("context_window")
        public int contextWindow;
    }
}
