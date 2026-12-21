package com.arrowai.app.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * DAO for Library items and folders.
 */
@Dao
public interface LibraryDao {

    @Query("SELECT * FROM library_items ORDER BY createdAt DESC, id DESC")
    LiveData<List<LibraryItemEntity>> observeAllItems();

    @Insert
    long insertItem(LibraryItemEntity item);

    @Query("UPDATE library_items SET title = :title WHERE id = :id")
    void renameItem(long id, String title);

    @Query("UPDATE library_items SET folderName = :folderName WHERE id = :id")
    void moveItemToFolder(long id, String folderName);

    @Query("DELETE FROM library_items WHERE id = :id")
    void deleteItemById(long id);

    @Query("DELETE FROM library_items")
    void deleteAllItems();

    @Query("SELECT * FROM library_folders ORDER BY createdAt ASC, name ASC")
    LiveData<List<LibraryFolderEntity>> observeAllFolders();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertFolder(LibraryFolderEntity folder);

    @Query("DELETE FROM library_folders WHERE name NOT IN ('General', 'Work', 'Code')")
    void deleteCustomFolders();
}
