package com.arrowai.app.ui.library;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.arrowai.app.data.local.LibraryFolderEntity;
import com.arrowai.app.data.local.LibraryItemEntity;
import com.arrowai.app.data.repository.LibraryRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * MVVM ViewModel for Library backed by Room SQLite persistence.
 */
public class LibraryViewModel extends AndroidViewModel {

    private final LibraryRepository repository;
    private final MediatorLiveData<List<LibraryItem>> filteredItemsLiveData = new MediatorLiveData<>();
    private final MutableLiveData<List<String>> foldersLiveData = new MutableLiveData<>(new ArrayList<>());

    private List<LibraryItemEntity> cachedEntities = new ArrayList<>();
    private final List<String> editableFolders = new ArrayList<>();

    private String selectedCategory = "ALL";
    private String selectedFolder = "All";
    private String searchQuery = "";

    public LibraryViewModel(@NonNull Application application) {
        super(application);
        this.repository = new LibraryRepository(application);

        LiveData<List<LibraryItemEntity>> itemsSource = repository.observeAllItems();
        filteredItemsLiveData.addSource(itemsSource, entities -> {
            cachedEntities = entities == null ? new ArrayList<>() : entities;
            applyFilters();
        });

        repository.observeAllFolders().observeForever(folderEntities -> {
            List<String> all = new ArrayList<>();
            all.add("All");
            editableFolders.clear();
            if (folderEntities != null) {
                for (LibraryFolderEntity entity : folderEntities) {
                    all.add(entity.name);
                    editableFolders.add(entity.name);
                }
            }
            if (editableFolders.isEmpty()) {
                all.add("General");
                editableFolders.add("General");
            }
            foldersLiveData.setValue(all);
        });
    }

    public LiveData<List<LibraryItem>> getFilteredItems() {
        return filteredItemsLiveData;
    }

    public LiveData<List<String>> getFolders() {
        return foldersLiveData;
    }

    public String getSelectedFolder() {
        return selectedFolder;
    }

    public List<String> getEditableFolders() {
        return new ArrayList<>(editableFolders);
    }

    public void setCategoryFilter(String category) {
        this.selectedCategory = category == null ? "ALL" : category;
        applyFilters();
    }

    public void setFolderFilter(String folderName) {
        this.selectedFolder = folderName == null ? "All" : folderName;
        applyFilters();
    }

    public void setSearchQuery(String query) {
        this.searchQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilters();
    }

    public void createFolder(String folderName) {
        repository.createFolder(folderName);
    }

    public void addItem(String type, String title, String content, String language, String folderName, long convId) {
        repository.addItem(type, title, content, language, folderName, convId);
    }

    public void renameItem(long id, String newTitle) {
        repository.renameItem(id, newTitle);
    }

    public void moveItemToFolder(long id, String folderName) {
        repository.moveItemToFolder(id, folderName);
    }

    public void deleteItem(long id) {
        repository.deleteItem(id);
    }

    public void clearAll() {
        repository.clearAllLibraryData();
    }

    private void applyFilters() {
        List<LibraryItem> out = new ArrayList<>();
        for (LibraryItemEntity e : cachedEntities) {
            if (!"ALL".equals(selectedCategory) && !selectedCategory.equals(e.type)) {
                continue;
            }
            if (!"All".equals(selectedFolder) && !selectedFolder.equalsIgnoreCase(e.folderName)) {
                continue;
            }
            if (!searchQuery.isEmpty()) {
                String haystack = ((e.title == null ? "" : e.title) + " "
                        + (e.content == null ? "" : e.content) + " "
                        + (e.folderName == null ? "" : e.folderName) + " "
                        + (e.language == null ? "" : e.language))
                        .toLowerCase(Locale.ROOT);
                if (!haystack.contains(searchQuery)) {
                    continue;
                }
            }
            out.add(new LibraryItem(
                    e.id,
                    e.type,
                    e.title,
                    e.content,
                    e.language,
                    e.folderName,
                    e.referenceConversationId,
                    e.createdAt
            ));
        }
        filteredItemsLiveData.setValue(out);
    }
}
