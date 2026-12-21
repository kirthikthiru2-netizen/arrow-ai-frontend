package com.arrowai.app.ui.library;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.arrowai.app.R;
import com.arrowai.app.databinding.FragmentLibraryBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Library screen displaying saved chats, uploaded documents, code snippets, bookmarks, and folders.
 */
public class LibraryFragment extends Fragment implements LibraryAdapter.LibraryActionListener {

    public interface OnOpenConversationRequested {
        void openConversationFromLibrary(long conversationId);
    }

    private FragmentLibraryBinding binding;
    private LibraryViewModel viewModel;
    private LibraryAdapter libraryAdapter;
    private FolderChipAdapter folderAdapter;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLibraryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        setupLists();
        setupSearchAndFilters();
        observeViewModel();
    }

    private void setupLists() {
        folderAdapter = new FolderChipAdapter(folderName -> {
            viewModel.setFolderFilter(folderName);
            folderAdapter.submitFolders(viewModel.getFolders().getValue(), folderName);
        });
        binding.rvFolders.setLayoutManager(
                new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvFolders.setAdapter(folderAdapter);

        libraryAdapter = new LibraryAdapter(this);
        binding.rvLibraryItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLibraryItems.setAdapter(libraryAdapter);
    }

    private void setupSearchAndFilters() {
        binding.btnNewFolder.setOnClickListener(v -> showCreateFolderDialog());

        binding.etLibrarySearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s == null ? "" : s.toString();
                binding.btnClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                viewModel.setSearchQuery(query);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.btnClearSearch.setOnClickListener(v -> binding.etLibrarySearch.setText(""));

        binding.chipGroupCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipCatChats)) {
                viewModel.setCategoryFilter(LibraryItem.TYPE_CHAT);
            } else if (checkedIds.contains(R.id.chipCatDocs)) {
                viewModel.setCategoryFilter(LibraryItem.TYPE_DOCUMENT);
            } else if (checkedIds.contains(R.id.chipCatCode)) {
                viewModel.setCategoryFilter(LibraryItem.TYPE_CODE);
            } else if (checkedIds.contains(R.id.chipCatBookmarks)) {
                viewModel.setCategoryFilter(LibraryItem.TYPE_BOOKMARK);
            } else {
                viewModel.setCategoryFilter("ALL");
            }
        });
    }

    private void observeViewModel() {
        viewModel.getFolders().observe(getViewLifecycleOwner(), folders ->
                folderAdapter.submitFolders(folders, viewModel.getSelectedFolder()));

        viewModel.getFilteredItems().observe(getViewLifecycleOwner(), items -> {
            boolean empty = items == null || items.isEmpty();
            binding.llLibraryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.rvLibraryItems.setVisibility(empty ? View.GONE : View.VISIBLE);
            libraryAdapter.submitItems(items);
        });
    }

    private void showCreateFolderDialog() {
        EditText input = new EditText(requireContext());
        input.setHint("Folder name (e.g., Research, Android)");
        input.setPadding(48, 32, 48, 24);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Create Folder")
                .setView(input)
                .setPositiveButton("Create", (dialog, which) ->
                        viewModel.createFolder(input.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onOpenItem(LibraryItem item) {
        if (LibraryItem.TYPE_CHAT.equals(item.getType()) && item.getReferenceConversationId() > 0
                && requireActivity() instanceof OnOpenConversationRequested) {
            ((OnOpenConversationRequested) requireActivity())
                    .openConversationFromLibrary(item.getReferenceConversationId());
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.getTitle())
                .setMessage(item.getContent())
                .setPositiveButton("Copy", (dialog, which) -> {
                    ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(item.getTitle(), item.getContent()));
                        Toast.makeText(requireContext(), R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    @Override
    public void onRenameItem(LibraryItem item) {
        EditText input = new EditText(requireContext());
        input.setText(item.getTitle());
        input.setPadding(48, 32, 48, 24);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Rename Item")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) ->
                        viewModel.renameItem(item.getId(), input.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onMoveItem(LibraryItem item) {
        List<String> editable = viewModel.getEditableFolders();
        String[] choices = editable.toArray(new String[0]);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Move to Folder")
                .setItems(choices, (dialog, which) ->
                        viewModel.moveItemToFolder(item.getId(), choices[which]))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDeleteItem(LibraryItem item) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Item")
                .setMessage("Remove \"" + item.getTitle() + "\" from Library?")
                .setPositiveButton("Delete", (dialog, which) -> viewModel.deleteItem(item.getId()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
