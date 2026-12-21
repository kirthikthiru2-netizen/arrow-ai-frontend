package com.arrowai.app.ui.main;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.arrowai.app.R;
import com.arrowai.app.databinding.ItemRecentConversationBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * Drawer RecyclerView adapter listing recent conversations with click-to-resume and delete actions.
 */
public class RecentConversationsAdapter extends RecyclerView.Adapter<RecentConversationsAdapter.ViewHolder> {

    public interface Listener {
        void onConversationSelected(RecentConversationItem item);
        void onConversationDelete(RecentConversationItem item);
    }

    private final List<RecentConversationItem> items = new ArrayList<>();
    private final Listener listener;
    private long selectedConversationId = -1L;

    public RecentConversationsAdapter(@NonNull Listener listener) {
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitList(List<RecentConversationItem> list) {
        items.clear();
        if (list != null) {
            items.addAll(list);
        }
        notifyDataSetChanged();
    }

    public void setSelectedConversationId(long id) {
        this.selectedConversationId = id;
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemRecentConversationBinding.inflate(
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
        private final ItemRecentConversationBinding binding;

        ViewHolder(ItemRecentConversationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(RecentConversationItem item) {
            binding.tvRecentTitle.setText(item.getTitle());
            CharSequence relTime = DateUtils.getRelativeTimeSpanString(
                    item.getUpdatedAt(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            String meta = item.getModelBadge() != null && !item.getModelBadge().isEmpty()
                    ? item.getModelBadge() + " · " + relTime
                    : relTime.toString();
            binding.tvRecentMeta.setText(meta);

            boolean selected = item.getId() == selectedConversationId;
            binding.getRoot().setBackground(selected
                    ? ContextCompat.getDrawable(binding.getRoot().getContext(), R.drawable.bg_drawer_item_selected)
                    : null);

            binding.getRoot().setOnClickListener(v -> listener.onConversationSelected(item));
            binding.btnDeleteConversation.setOnClickListener(v -> listener.onConversationDelete(item));
        }
    }
}
