package com.arrowai.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

/**
 * DAO for conversation thread persistence.
 */
@Dao
public interface ConversationDao {

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    LiveData<List<ConversationEntity>> observeAllConversations();

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    ConversationEntity getLatestConversationSync();

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    ConversationEntity getByIdSync(long id);

    @Insert
    long insert(ConversationEntity conversation);

    @Update
    void update(ConversationEntity conversation);

    @Query("UPDATE conversations SET updatedAt = :updatedAt, modelUsed = :modelUsed WHERE id = :id")
    void touchConversation(long id, long updatedAt, String modelUsed);

    @Query("DELETE FROM conversations WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM conversations")
    void deleteAll();
}
