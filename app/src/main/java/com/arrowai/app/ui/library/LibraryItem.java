package com.arrowai.app.ui.library;

/**
 * UI model for a saved resource in the ARROW AI Library.
 */
public class LibraryItem {

    public static final String TYPE_CHAT = "CHAT";
    public static final String TYPE_DOCUMENT = "DOCUMENT";
    public static final String TYPE_CODE = "CODE";
    public static final String TYPE_BOOKMARK = "BOOKMARK";

    private long id;
    private String type;
    private String title;
    private String content;
    private String language;
    private String folderName;
    private long referenceConversationId;
    private long createdAt;

    public LibraryItem(
            long id,
            String type,
            String title,
            String content,
            String language,
            String folderName,
            long referenceConversationId,
            long createdAt
    ) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.content = content;
        this.language = language;
        this.folderName = folderName;
        this.referenceConversationId = referenceConversationId;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public String getLanguage() {
        return language;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
    }

    public long getReferenceConversationId() {
        return referenceConversationId;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
