package com.arrowai.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * DAO for chat message persistence.
 */
@Dao
public interface MessageDao {

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    LiveData<List<MessageEntity>> observeMessagesForConversation(long conversationId);

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    List<MessageEntity> getMessagesForConversationSync(long conversationId);

    @Insert
    long insert(MessageEntity message);

    @Update
    void update(MessageEntity message);

    @Query("UPDATE messages SET content = :content, modelUsed = :modelUsed, sourceMode = :sourceMode WHERE id = :id")
    void updateContentAndModel(long id, String content, String modelUsed, String sourceMode);

    @Query("UPDATE messages SET bookmarked = :bookmarked WHERE id = :id")
    void updateBookmarked(long id, boolean bookmarked);

    @Query("DELETE FROM messages WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM messages")
    void deleteAll();
}
