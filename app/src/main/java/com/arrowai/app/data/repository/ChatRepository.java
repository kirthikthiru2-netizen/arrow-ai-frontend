package com.arrowai.app.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.arrowai.app.data.local.ArrowDatabase;
import com.arrowai.app.data.local.ConversationDao;
import com.arrowai.app.data.local.ConversationEntity;
import com.arrowai.app.data.local.LibraryDao;
import com.arrowai.app.data.local.LibraryItemEntity;
import com.arrowai.app.data.local.MessageDao;
import com.arrowai.app.data.local.MessageEntity;
import com.arrowai.app.ui.chat.ChatMessage;
import com.arrowai.app.ui.library.LibraryItem;
import com.arrowai.app.util.AppExecutors;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository coordinating Room persistence for conversations, message turns, attachments, and history restore.
 */
public class ChatRepository {

    public interface LoadConversationCallback {
        void onLoaded(long conversationId, List<ChatMessage> messages);
    }

    public interface TurnCreatedCallback {
        void onCreated(long conversationId, long userMsgId, long assistantMsgId);
    }

    private final ConversationDao conversationDao;
    private final MessageDao messageDao;
    private final LibraryDao libraryDao;
    private final AppExecutors executors;

    public ChatRepository(@NonNull Context context) {
        ArrowDatabase db = ArrowDatabase.getInstance(context);
        this.conversationDao = db.conversationDao();
        this.messageDao = db.messageDao();
        this.libraryDao = db.libraryDao();
        this.executors = AppExecutors.getInstance();
    }

    public LiveData<List<ConversationEntity>> observeRecentConversations() {
        return conversationDao.observeAllConversations();
    }

    public void loadConversation(long conversationId, @NonNull LoadConversationCallback callback) {
        executors.diskIo().execute(() -> {
            long targetId = conversationId;
            if (targetId <= 0) {
                ConversationEntity latest = conversationDao.getLatestConversationSync();
                if (latest == null) {
                    executors.mainThread().execute(() -> callback.onLoaded(-1L, new ArrayList<>()));
                    return;
                }
                targetId = latest.id;
            }
            List<MessageEntity> entities = messageDao.getMessagesForConversationSync(targetId);
            List<ChatMessage> mapped = new ArrayList<>();
            for (MessageEntity e : entities) {
                mapped.add(toUiMessage(e));
            }
            long finalId = targetId;
            executors.mainThread().execute(() -> callback.onLoaded(finalId, mapped));
        });
    }

    public void createTurn(
            long existingConversationId,
            @NonNull String prompt,
            String attachmentName,
            String attachmentContent,
            String targetModel,
            String sourceMode,
            @NonNull TurnCreatedCallback callback
    ) {
        createTurn(existingConversationId, prompt, attachmentName, attachmentContent, null, targetModel, sourceMode, callback);
    }

    public void createTurn(
            long existingConversationId,
            @NonNull String prompt,
            String attachmentName,
            String attachmentContent,
            String attachmentPath,
            String targetModel,
            String sourceMode,
            @NonNull TurnCreatedCallback callback
    ) {
        executors.diskIo().execute(() -> {
            long now = System.currentTimeMillis();
            long convId = existingConversationId;
            if (convId <= 0) {
                String titleSource = prompt.isEmpty() && attachmentName != null ? attachmentName : prompt;
                String title = deriveTitle(titleSource);
                convId = conversationDao.insert(new ConversationEntity(title, targetModel, now, now));
            } else {
                conversationDao.touchConversation(convId, now, targetModel);
            }

            MessageEntity userEntity = new MessageEntity(
                    convId,
                    ChatMessage.ROLE_USER,
                    prompt,
                    "",
                    "",
                    attachmentName,
                    attachmentContent,
                    attachmentPath,
                    now,
                    false
            );
            long userMsgId = messageDao.insert(userEntity);

            if (attachmentName != null && !attachmentName.trim().isEmpty()) {
                String docBody = attachmentContent == null || attachmentContent.isEmpty()
                        ? "(Binary or metadata attachment: " + attachmentName + ")"
                        : attachmentContent;
                libraryDao.insertItem(new LibraryItemEntity(
                        LibraryItem.TYPE_DOCUMENT,
                        attachmentName,
                        docBody,
                        "",
                        "General",
                        convId,
                        now
                ));
            }

            MessageEntity assistantEntity = new MessageEntity(
                    convId,
                    ChatMessage.ROLE_ASSISTANT,
                    "",
                    targetModel,
                    sourceMode,
                    null,
                    null,
                    null,
                    now + 1,
                    false
            );
            long assistantMsgId = messageDao.insert(assistantEntity);

            long finalConvId = convId;
            executors.mainThread().execute(() -> callback.onCreated(finalConvId, userMsgId, assistantMsgId));
        });
    }

    public void updateAssistantResponse(long conversationId, long messageId, String content, String modelUsed, String sourceMode) {
        executors.diskIo().execute(() -> {
            messageDao.updateContentAndModel(messageId, content, modelUsed, sourceMode);
            if (conversationId > 0) {
                conversationDao.touchConversation(conversationId, System.currentTimeMillis(), modelUsed);
            }
        });
    }

    public void updateBookmark(long messageId, boolean bookmarked) {
        executors.diskIo().execute(() -> messageDao.updateBookmarked(messageId, bookmarked));
    }

    public void deleteMessage(long messageId) {
        executors.diskIo().execute(() -> messageDao.deleteById(messageId));
    }

    public void deleteConversation(long conversationId) {
        executors.diskIo().execute(() -> conversationDao.deleteById(conversationId));
    }

    public void clearAllConversations() {
        executors.diskIo().execute(() -> {
            messageDao.deleteAll();
            conversationDao.deleteAll();
        });
    }

    public void saveConversationToLibrary(long conversationId) {
        if (conversationId <= 0) {
            return;
        }
        executors.diskIo().execute(() -> {
            ConversationEntity conv = conversationDao.getByIdSync(conversationId);
            if (conv == null) {
                return;
            }
            List<MessageEntity> msgs = messageDao.getMessagesForConversationSync(conversationId);
            StringBuilder summary = new StringBuilder();
            for (MessageEntity m : msgs) {
                summary.append(ChatMessage.ROLE_USER.equals(m.role) ? "You: " : "ARROW AI: ")
                        .append(m.content)
                        .append("\n\n");
            }
            libraryDao.insertItem(new LibraryItemEntity(
                    LibraryItem.TYPE_CHAT,
                    conv.title,
                    summary.toString().trim(),
                    "",
                    "General",
                    conversationId,
                    System.currentTimeMillis()
            ));
        });
    }

    private ChatMessage toUiMessage(MessageEntity e) {
        return new ChatMessage(
                e.id,
                e.conversationId,
                e.role,
                e.content,
                e.modelUsed,
                e.sourceMode,
                e.attachmentName,
                e.attachmentContent,
                e.attachmentPath,
                e.createdAt,
                false,
                e.bookmarked
        );
    }

    public static String deriveTitle(String rawText) {
        if (rawText == null) {
            return "New Conversation";
        }
        String singleLine = rawText.replaceAll("\\s+", " ").trim();
        if (singleLine.isEmpty()) {
            return "New Conversation";
        }
        return singleLine.length() > 44 ? singleLine.substring(0, 44) + "…" : singleLine;
    }
}
