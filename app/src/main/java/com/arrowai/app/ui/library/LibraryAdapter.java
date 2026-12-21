package com.arrowai.app.ui.library;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.arrowai.app.databinding.ItemLibraryItemBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter rendering saved conversations, uploaded documents, code snippets, and bookmarks.
 */
public class LibraryAdapter extends RecyclerView.Adapter<LibraryAdapter.ViewHolder> {

    public interface LibraryActionListener {
        void onOpenItem(LibraryItem item);
        void onRenameItem(LibraryItem item);
        void onMoveItem(LibraryItem item);
        void onDeleteItem(LibraryItem item);
    }

    private final List<LibraryItem> items = new ArrayList<>();
    private final LibraryActionListener listener;

    public LibraryAdapter(@NonNull LibraryActionListener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitItems(List<LibraryItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemLibraryItemBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    final class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemLibraryItemBinding binding;

        ViewHolder(ItemLibraryItemBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(LibraryItem item) {
            String badge = item.getType();
            if (LibraryItem.TYPE_CODE.equals(item.getType())
                    && item.getLanguage() != null
                    && !item.getLanguage().isEmpty()) {
                badge = "CODE · " + item.getLanguage().toUpperCase();
            }
            binding.tvLibraryBadge.setText(badge);
            binding.tvLibraryFolder.setText("Folder: " + (item.getFolderName() == null ? "General" : item.getFolderName()));
            binding.tvLibraryDate.setText(DateUtils.getRelativeTimeSpanString(
                    item.getCreatedAt(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
            binding.tvLibraryTitle.setText(item.getTitle());
            binding.tvLibraryPreview.setText(item.getContent());

            binding.getRoot().setOnClickListener(v -> listener.onOpenItem(item));
            binding.btnLibraryRename.setOnClickListener(v -> listener.onRenameItem(item));
            binding.btnLibraryMove.setOnClickListener(v -> listener.onMoveItem(item));
            binding.btnLibraryDelete.setOnClickListener(v -> listener.onDeleteItem(item));
        }
    }
}
