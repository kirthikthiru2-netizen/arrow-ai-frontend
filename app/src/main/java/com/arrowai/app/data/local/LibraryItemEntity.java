package com.arrowai.app.data.local;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity representing a saved Library item (chat, document, code snippet, or bookmark).
 */
@Entity(tableName = "library_items")
public class LibraryItemEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String type;
    public String title;
    public String content;
    public String language;
    public String folderName;
    public long referenceConversationId;
    public long createdAt;

    public LibraryItemEntity(
            String type,
            String title,
            String content,
            String language,
            String folderName,
            long referenceConversationId,
            long createdAt
    ) {
        this.type = type;
        this.title = title;
        this.content = content;
        this.language = language;
        this.folderName = folderName;
        this.referenceConversationId = referenceConversationId;
        this.createdAt = createdAt;
    }
}
