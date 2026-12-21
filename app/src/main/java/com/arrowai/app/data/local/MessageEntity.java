package com.arrowai.app.data.local;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room entity representing a persisted message inside a conversation.
 */
@Entity(
        tableName = "messages",
        foreignKeys = @ForeignKey(
                entity = ConversationEntity.class,
                parentColumns = "id",
                childColumns = "conversationId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index("conversationId")}
)
public class MessageEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long conversationId;
    public String role;
    public String content;
    public String modelUsed;
    public String sourceMode;
    public String attachmentName;
    public String attachmentContent;
    public String attachmentPath;
    public long createdAt;
    public boolean bookmarked;

    @Ignore
    public MessageEntity(
            long conversationId,
            String role,
            String content,
            String modelUsed,
            String sourceMode,
            String attachmentName,
            String attachmentContent,
            long createdAt,
            boolean bookmarked
    ) {
        this(conversationId, role, content, modelUsed, sourceMode,
                attachmentName, attachmentContent, null, createdAt, bookmarked);
    }

    public MessageEntity(
            long conversationId,
            String role,
            String content,
            String modelUsed,
            String sourceMode,
            String attachmentName,
            String attachmentContent,
            String attachmentPath,
            long createdAt,
            boolean bookmarked
    ) {
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.modelUsed = modelUsed;
        this.sourceMode = sourceMode;
        this.attachmentName = attachmentName;
        this.attachmentContent = attachmentContent;
        this.attachmentPath = attachmentPath;
        this.createdAt = createdAt;
        this.bookmarked = bookmarked;
    }
}
