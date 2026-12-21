package com.arrowai.app.ui.chat;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.arrowai.app.R;
import com.arrowai.app.databinding.ItemMessageAssistantBinding;
import com.arrowai.app.databinding.ItemMessageUserBinding;
import com.arrowai.app.util.MarkdownRenderer;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView adapter displaying user and assistant chat bubbles with Markdown, code blocks, and actions.
 */
public class ChatMessageAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_USER = 1;
    private static final int VIEW_TYPE_ASSISTANT = 2;

    public interface MessageActionListener {
        void onCopyMessage(ChatMessage message);
        void onRegenerateMessage(ChatMessage message);
        void onSpeakToggle(ChatMessage message);
        void onBookmarkMessage(ChatMessage message);
        void onSaveCodeSnippet(ChatMessage message);
        void onDeleteMessage(ChatMessage message);
    }

    private final List<ChatMessage> items = new ArrayList<>();
    private final MarkdownRenderer markdownRenderer;
    private final MessageActionListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private long speakingMessageId = -1L;
    private float fontScale = 1.0f;

    public ChatMessageAdapter(@NonNull Context context, @NonNull MessageActionListener listener) {
        this.markdownRenderer = new MarkdownRenderer(context);
        this.listener = listener;
        setHasStableIds(true);
    }

    public void submitMessages(List<ChatMessage> newMessages) {
        items.clear();
        if (newMessages != null) {
            items.addAll(newMessages);
        }
        notifyDataSetChanged();
    }

    public void setSpeakingMessageId(long messageId) {
        this.speakingMessageId = messageId;
        notifyDataSetChanged();
    }

    public void setFontScale(float fontScale) {
        this.fontScale = Math.max(0.85f, Math.min(1.35f, fontScale));
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @Override
    public int getItemViewType(int position) {
        ChatMessage msg = items.get(position);
        return ChatMessage.ROLE_USER.equals(msg.getRole()) ? VIEW_TYPE_USER : VIEW_TYPE_ASSISTANT;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_USER) {
            return new UserViewHolder(ItemMessageUserBinding.inflate(inflater, parent, false));
        }
        return new AssistantViewHolder(ItemMessageAssistantBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage msg = items.get(position);
        if (holder instanceof UserViewHolder) {
            ((UserViewHolder) holder).bind(msg);
        } else if (holder instanceof AssistantViewHolder) {
            ((AssistantViewHolder) holder).bind(msg);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    final class UserViewHolder extends RecyclerView.ViewHolder {
        private final ItemMessageUserBinding binding;

        UserViewHolder(ItemMessageUserBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ChatMessage msg) {
            String displayText = (msg.getContent() == null || msg.getContent().trim().isEmpty())
                    && AttachmentHelper.isImagePath(msg.getAttachmentPath())
                    ? "Analyze attached image"
                    : msg.getContent();
            binding.tvUserMessage.setText(displayText);
            binding.tvUserMessage.setTextSize(15f * fontScale);
            binding.tvUserTime.setText(timeFormat.format(new Date(msg.getCreatedAt())));

            Bitmap thumb = AttachmentHelper.decodeThumbnail(msg.getAttachmentPath(), 320);
            if (thumb != null) {
                binding.ivUserAttachmentImage.setVisibility(View.VISIBLE);
                binding.ivUserAttachmentImage.setImageBitmap(thumb);
            } else {
                binding.ivUserAttachmentImage.setVisibility(View.GONE);
                binding.ivUserAttachmentImage.setImageDrawable(null);
            }

            if (msg.getAttachmentName() != null && !msg.getAttachmentName().trim().isEmpty()) {
                binding.tvUserAttachment.setVisibility(View.VISIBLE);
                binding.tvUserAttachment.setText("Attached: " + msg.getAttachmentName());
            } else {
                binding.tvUserAttachment.setVisibility(View.GONE);
            }

            binding.btnDeleteUserMsg.setOnClickListener(v -> listener.onDeleteMessage(msg));
            binding.bubbleUser.setOnLongClickListener(v -> {
                listener.onCopyMessage(msg);
                return true;
            });
        }
    }

    final class AssistantViewHolder extends RecyclerView.ViewHolder {
        private final ItemMessageAssistantBinding binding;

        AssistantViewHolder(ItemMessageAssistantBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ChatMessage msg) {
            String badge = msg.getModelUsed() == null || msg.getModelUsed().isEmpty()
                    ? "ARROW AI"
                    : msg.getModelUsed();
            if (msg.getSourceMode() != null && !msg.getSourceMode().isEmpty()) {
                badge = msg.getSourceMode() + " · " + badge;
            }
            binding.tvAssistantModelBadge.setText(badge);
            binding.tvAssistantTime.setText(timeFormat.format(new Date(msg.getCreatedAt())));
            binding.tvAssistantMessage.setTextSize(15f * fontScale);

            if (msg.isStreaming()) {
                binding.pbStreaming.setVisibility(View.VISIBLE);
                binding.hsvActions.setVisibility(View.GONE);
                String body = msg.getContent() == null || msg.getContent().isEmpty()
                        ? "Thinking…"
                        : msg.getContent();
                markdownRenderer.render(binding.tvAssistantMessage, body);
            } else {
                binding.pbStreaming.setVisibility(View.GONE);
                binding.hsvActions.setVisibility(View.VISIBLE);
                markdownRenderer.render(binding.tvAssistantMessage, msg.getContent());
            }

            boolean isSpeaking = msg.getId() == speakingMessageId;
            binding.btnSpeak.setImageResource(isSpeaking ? R.drawable.ic_volume_off : R.drawable.ic_volume_up);

            int bookmarkTint = ContextCompat.getColor(
                    binding.getRoot().getContext(),
                    msg.isBookmarked() ? R.color.arrow_cyan : R.color.arrow_text_secondary
            );
            binding.btnBookmark.setColorFilter(bookmarkTint);

            boolean hasCode = MarkdownRenderer.containsCodeBlock(msg.getContent());
            binding.btnSaveCode.setVisibility(hasCode ? View.VISIBLE : View.GONE);

            binding.btnCopy.setOnClickListener(v -> listener.onCopyMessage(msg));
            binding.btnRegenerate.setOnClickListener(v -> listener.onRegenerateMessage(msg));
            binding.btnSpeak.setOnClickListener(v -> listener.onSpeakToggle(msg));
            binding.btnBookmark.setOnClickListener(v -> listener.onBookmarkMessage(msg));
            binding.btnSaveCode.setOnClickListener(v -> listener.onSaveCodeSnippet(msg));
            binding.btnDeleteAssistantMsg.setOnClickListener(v -> listener.onDeleteMessage(msg));
        }
    }
}
