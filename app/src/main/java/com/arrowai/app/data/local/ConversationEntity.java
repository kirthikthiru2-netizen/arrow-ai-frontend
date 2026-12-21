package com.arrowai.app.data.local;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity representing a persisted chat conversation session.
 */
@Entity(tableName = "conversations")
public class ConversationEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public String title;
    public String modelUsed;
    public long createdAt;
    public long updatedAt;

    public ConversationEntity(String title, String modelUsed, long createdAt, long updatedAt) {
        this.title = title;
        this.modelUsed = modelUsed;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
