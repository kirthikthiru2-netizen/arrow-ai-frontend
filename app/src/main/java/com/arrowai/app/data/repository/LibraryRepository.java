package com.arrowai.app.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.arrowai.app.data.local.ArrowDatabase;
import com.arrowai.app.data.local.LibraryDao;
import com.arrowai.app.data.local.LibraryFolderEntity;
import com.arrowai.app.data.local.LibraryItemEntity;
import com.arrowai.app.util.AppExecutors;

import java.util.List;

/**
 * Repository managing Room persistence for Library items and folders.
 */
public class LibraryRepository {

    private final ArrowDatabase database;
    private final LibraryDao libraryDao;
    private final AppExecutors executors;

    public LibraryRepository(@NonNull Context context) {
        this.database = ArrowDatabase.getInstance(context);
        this.libraryDao = database.libraryDao();
        this.executors = AppExecutors.getInstance();
        this.executors.diskIo().execute(() -> ArrowDatabase.seedDefaultFolders(database));
    }

    public LiveData<List<LibraryItemEntity>> observeAllItems() {
        return libraryDao.observeAllItems();
    }

    public LiveData<List<LibraryFolderEntity>> observeAllFolders() {
        return libraryDao.observeAllFolders();
    }

    public void createFolder(String folderName) {
        String clean = folderName == null ? "" : folderName.trim();
        if (clean.isEmpty()) {
            return;
        }
        executors.diskIo().execute(() ->
                libraryDao.insertFolder(new LibraryFolderEntity(clean, System.currentTimeMillis())));
    }

    public void addItem(String type, String title, String content, String language, String folderName, long refConvId) {
        String targetFolder = (folderName == null || folderName.trim().isEmpty()) ? "General" : folderName.trim();
        executors.diskIo().execute(() -> {
            libraryDao.insertFolder(new LibraryFolderEntity(targetFolder, System.currentTimeMillis()));
            libraryDao.insertItem(new LibraryItemEntity(
                    type,
                    title,
                    content,
                    language,
                    targetFolder,
                    refConvId,
                    System.currentTimeMillis()
            ));
        });
    }

    public void renameItem(long id, String newTitle) {
        String clean = newTitle == null ? "" : newTitle.trim();
        if (clean.isEmpty()) {
            return;
        }
        executors.diskIo().execute(() -> libraryDao.renameItem(id, clean));
    }

    public void moveItemToFolder(long id, String folderName) {
        String clean = folderName == null ? "General" : folderName.trim();
        executors.diskIo().execute(() -> {
            libraryDao.insertFolder(new LibraryFolderEntity(clean, System.currentTimeMillis()));
            libraryDao.moveItemToFolder(id, clean);
        });
    }

    public void deleteItem(long id) {
        executors.diskIo().execute(() -> libraryDao.deleteItemById(id));
    }

    public void clearAllLibraryData() {
        executors.diskIo().execute(() -> {
            libraryDao.deleteAllItems();
            libraryDao.deleteCustomFolders();
            ArrowDatabase.seedDefaultFolders(database);
        });
    }
}
