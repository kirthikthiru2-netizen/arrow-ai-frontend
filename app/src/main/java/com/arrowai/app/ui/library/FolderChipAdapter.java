package com.arrowai.app.ui.library;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.arrowai.app.R;
import com.arrowai.app.databinding.ItemFolderChipBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal chip adapter for Library folders.
 */
public class FolderChipAdapter extends RecyclerView.Adapter<FolderChipAdapter.ViewHolder> {

    public interface OnFolderClickListener {
        void onFolderSelected(String folderName);
    }

    private final List<String> folders = new ArrayList<>();
    private final OnFolderClickListener listener;
    private String selectedFolder = "All";

    public FolderChipAdapter(@NonNull OnFolderClickListener listener) {
        this.listener = listener;
    }

    public void submitFolders(List<String> newFolders, String activeFolder) {
        folders.clear();
        if (newFolders != null) {
            folders.addAll(newFolders);
        }
        selectedFolder = activeFolder == null ? "All" : activeFolder;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemFolderChipBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(folders.get(position));
    }

    @Override
    public int getItemCount() {
        return folders.size();
    }

    final class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemFolderChipBinding binding;

        ViewHolder(ItemFolderChipBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(String folderName) {
            binding.tvFolderName.setText(folderName);
            boolean active = folderName.equals(selectedFolder);
            binding.getRoot().setBackgroundResource(
                    active ? R.drawable.bg_drawer_item_selected : R.drawable.bg_pill_status);
            binding.tvFolderName.setTextColor(ContextCompat.getColor(
                    binding.getRoot().getContext(),
                    active ? R.color.arrow_cyan : R.color.arrow_text_primary));
            binding.getRoot().setOnClickListener(v -> listener.onFolderSelected(folderName));
        }
    }
}
