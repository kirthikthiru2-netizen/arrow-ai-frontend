package com.arrowai.app.ui.chat;

/**
 * UI representation of a single message turn in an ARROW AI conversation.
 */
public class ChatMessage {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    private long id;
    private long conversationId;
    private String role;
    private String content;
    private String modelUsed;
    private String sourceMode;
    private String attachmentName;
    private String attachmentContent;
    private String attachmentPath;
    private long createdAt;
    private boolean streaming;
    private boolean bookmarked;

    public ChatMessage(
            long id,
            long conversationId,
            String role,
            String content,
            String modelUsed,
            String sourceMode,
            String attachmentName,
            String attachmentContent,
            long createdAt,
            boolean streaming,
            boolean bookmarked
    ) {
        this(id, conversationId, role, content, modelUsed, sourceMode,
                attachmentName, attachmentContent, null, createdAt, streaming, bookmarked);
    }

    public ChatMessage(
            long id,
            long conversationId,
            String role,
            String content,
            String modelUsed,
            String sourceMode,
            String attachmentName,
            String attachmentContent,
            String attachmentPath,
            long createdAt,
            boolean streaming,
            boolean bookmarked
    ) {
        this.id = id;
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.modelUsed = modelUsed;
        this.sourceMode = sourceMode;
        this.attachmentName = attachmentName;
        this.attachmentContent = attachmentContent;
        this.attachmentPath = attachmentPath;
        this.createdAt = createdAt;
        this.streaming = streaming;
        this.bookmarked = bookmarked;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getConversationId() {
        return conversationId;
    }

    public void setConversationId(long conversationId) {
        this.conversationId = conversationId;
    }

    public String getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getModelUsed() {
        return modelUsed;
    }

    public void setModelUsed(String modelUsed) {
        this.modelUsed = modelUsed;
    }

    public String getSourceMode() {
        return sourceMode;
    }

    public void setSourceMode(String sourceMode) {
        this.sourceMode = sourceMode;
    }

    public String getAttachmentName() {
        return attachmentName;
    }

    public String getAttachmentContent() {
        return attachmentContent;
    }

    public String getAttachmentPath() {
        return attachmentPath;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public boolean isStreaming() {
        return streaming;
    }

    public void setStreaming(boolean streaming) {
        this.streaming = streaming;
    }

    public boolean isBookmarked() {
        return bookmarked;
    }

    public void setBookmarked(boolean bookmarked) {
        this.bookmarked = bookmarked;
    }
}
