package com.arrowai.app.data.remote.dto;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/**
 * OpenAI-compatible chat message payload DTO supporting plain text and multimodal image content parts.
 */
public class ChatMessageDto {

    @SerializedName("role")
    public String role;

    // String for plain text, or List<ContentPart> for multimodal messages
    @SerializedName("content")
    public Object content;

    public ChatMessageDto(String role, String content) {
        this.role = role;
        this.content = content;
    }

    public ChatMessageDto(String role, List<ContentPart> parts) {
        this.role = role;
        this.content = parts;
    }

    public static ChatMessageDto multimodal(@NonNull String role, @Nullable String text, @NonNull String imageDataUrl) {
        List<ContentPart> parts = new ArrayList<>();
        String cleanText = (text == null || text.trim().isEmpty())
                ? "Analyze this attached image."
                : text.trim();
        parts.add(ContentPart.textPart(cleanText));
        parts.add(ContentPart.imagePart(imageDataUrl));
        return new ChatMessageDto(role, parts);
    }

    public static final class ContentPart {
        @SerializedName("type")
        public String type;

        @SerializedName("text")
        public String text;

        @SerializedName("image_url")
        public ImageUrl imageUrl;

        public static ContentPart textPart(String text) {
            ContentPart part = new ContentPart();
            part.type = "text";
            part.text = text;
            return part;
        }

        public static ContentPart imagePart(String url) {
            ContentPart part = new ContentPart();
            part.type = "image_url";
            part.imageUrl = new ImageUrl(url);
            return part;
        }
    }

    public static final class ImageUrl {
        @SerializedName("url")
        public String url;

        public ImageUrl(String url) {
            this.url = url;
        }
    }
}
