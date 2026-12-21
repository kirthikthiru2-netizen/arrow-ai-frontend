package com.arrowai.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Room entity representing a Library folder.
 */
@Entity(tableName = "library_folders")
public class LibraryFolderEntity {

    @PrimaryKey
    @NonNull
    public String name;

    public long createdAt;

    public LibraryFolderEntity(@NonNull String name, long createdAt) {
        this.name = name;
        this.createdAt = createdAt;
    }
}
