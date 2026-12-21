package com.arrowai.app.ui.chat;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.arrowai.app.ArrowApplication;
import com.arrowai.app.ai.AiEngine;
import com.arrowai.app.ai.HybridAiController;
import com.arrowai.app.ai.OfflineGemmaEngine;
import com.arrowai.app.data.local.ConversationEntity;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.repository.ChatRepository;
import com.arrowai.app.util.AppExecutors;
import com.arrowai.app.voice.VoiceOutputManager;

import java.util.ArrayList;
import java.util.List;

/**
 * MVVM ViewModel coordinating Room-backed chat conversations, streaming inference, attachments, and routing.
 */
public class ChatViewModel extends AndroidViewModel {

    private final PreferencesManager preferences;
    private final ChatRepository chatRepository;
    private final HybridAiController hybridController;
    private final OfflineGemmaEngine offlineGemmaEngine;
    private final VoiceOutputManager voiceOutputManager;
    private final AppExecutors executors;

    private final MutableLiveData<List<ChatMessage>> messagesLiveData = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> isGeneratingLiveData = new MutableLiveData<>(false);
    private final MutableLiveData<String> modelBannerLiveData = new MutableLiveData<>(null);
    private final MutableLiveData<String> statusSubtitleLiveData = new MutableLiveData<>();
    private final MutableLiveData<String> pendingAttachmentName = new MutableLiveData<>(null);
    private final MutableLiveData<String> pendingAttachmentContent = new MutableLiveData<>(null);
    private final MutableLiveData<String> pendingAttachmentPath = new MutableLiveData<>(null);
    private final MutableLiveData<Long> activeConversationId = new MutableLiveData<>(-1L);

    private volatile boolean stopRequested = false;
    private long lastStreamRenderMs = 0L;

    public ChatViewModel(@NonNull Application application) {
        super(application);
        ArrowApplication app = (ArrowApplication) application;
        this.preferences = app.getPreferencesManager();
        this.chatRepository = new ChatRepository(application);
        this.hybridController = app.getHybridAiController();
        this.offlineGemmaEngine = app.getOfflineGemmaEngine();
        this.voiceOutputManager = app.getVoiceOutputManager();
        this.executors = AppExecutors.getInstance();
        refreshHeaderStatus();

        if (preferences.isMemoryContextEnabled()) {
            long lastId = preferences.getLastConversationId();
            if (lastId > 0) {
                loadConversation(lastId);
            }
        }
    }

    public LiveData<List<ConversationEntity>> getRecentConversations() {
        return chatRepository.observeRecentConversations();
    }

    public LiveData<List<ChatMessage>> getMessages() {
        return messagesLiveData;
    }

    public LiveData<Boolean> isGenerating() {
        return isGeneratingLiveData;
    }

    public LiveData<String> getModelBanner() {
        return modelBannerLiveData;
    }

    public LiveData<String> getStatusSubtitle() {
        return statusSubtitleLiveData;
    }

    public LiveData<String> getPendingAttachmentName() {
        return pendingAttachmentName;
    }

    public LiveData<String> getPendingAttachmentPath() {
        return pendingAttachmentPath;
    }

    public LiveData<Long> getActiveConversationId() {
        return activeConversationId;
    }

    public void unloadLocalModel() {
        offlineGemmaEngine.unloadModel();
        modelBannerLiveData.setValue(null);
    }

    public boolean isLocalModelLoaded() {
        return offlineGemmaEngine.isModelLoaded();
    }

    public void setPendingAttachment(String name, String extractedContent) {
        setPendingAttachment(name, extractedContent, null);
    }

    public void setPendingAttachment(String name, String extractedContent, String imagePath) {
        pendingAttachmentName.setValue(name);
        pendingAttachmentContent.setValue(extractedContent);
        pendingAttachmentPath.setValue(imagePath);
    }

    public void clearPendingAttachment() {
        pendingAttachmentName.setValue(null);
        pendingAttachmentContent.setValue(null);
        pendingAttachmentPath.setValue(null);
    }

    public void loadConversation(long conversationId) {
        stopGeneration();
        chatRepository.loadConversation(conversationId, (loadedId, messages) -> {
            activeConversationId.setValue(loadedId);
            preferences.setLastConversationId(loadedId);
            messagesLiveData.setValue(messages);
        });
    }

    public void startNewChat() {
        stopGeneration();
        activeConversationId.setValue(-1L);
        preferences.setLastConversationId(-1L);
        messagesLiveData.setValue(new ArrayList<>());
        clearPendingAttachment();
        refreshHeaderStatus();
    }

    public void refreshHeaderStatus() {
        String mode = preferences.getRoutingMode();
        String model = PreferencesManager.MODE_OFFLINE.equals(mode)
                ? PreferencesManager.OFFLINE_MODEL_ID
                : preferences.getSelectedOnlineModel();
        statusSubtitleLiveData.setValue(mode + "|" + model);
    }

    public void sendUserMessage(@NonNull String rawPrompt) {
        String trimmed = rawPrompt.trim();
        if (trimmed.isEmpty() && pendingAttachmentName.getValue() == null) {
            return;
        }
        if (Boolean.TRUE.equals(isGeneratingLiveData.getValue())) {
            return;
        }

        // Interrupt any ongoing TTS speech when sending a new prompt
        voiceOutputManager.stopSpeaking();
        stopRequested = false;
        isGeneratingLiveData.setValue(true);

        long existingConvId = activeConversationId.getValue() == null ? -1L : activeConversationId.getValue();
        String attachName = pendingAttachmentName.getValue();
        String attachContent = pendingAttachmentContent.getValue();
        String attachPath = pendingAttachmentPath.getValue();
        clearPendingAttachment();

        String promptToSend = (trimmed.isEmpty() && attachPath != null)
                ? "Analyze this attached image."
                : trimmed;

        List<ChatMessage> historySnapshot = preferences.isMemoryContextEnabled()
                ? new ArrayList<>(getCurrentMessages())
                : new ArrayList<>();

        String activeMode = preferences.getRoutingMode();
        String targetModel = PreferencesManager.MODE_OFFLINE.equals(activeMode)
                ? PreferencesManager.OFFLINE_MODEL_ID
                : preferences.getSelectedOnlineModel();
        String modeLabel = formatModeLabel(activeMode);

        chatRepository.createTurn(
                existingConvId,
                promptToSend,
                attachName,
                attachContent,
                attachPath,
                targetModel,
                modeLabel,
                (convId, userMsgId, assistantMsgId) -> {
                    activeConversationId.setValue(convId);
                    preferences.setLastConversationId(convId);

                    long now = System.currentTimeMillis();
                    List<ChatMessage> current = new ArrayList<>(getCurrentMessages());
                    ChatMessage userMsg = new ChatMessage(
                            userMsgId, convId, ChatMessage.ROLE_USER,
                            promptToSend, "", "", attachName, attachContent, attachPath, now, false, false);
                    ChatMessage assistantMsg = new ChatMessage(
                            assistantMsgId, convId, ChatMessage.ROLE_ASSISTANT,
                            "", targetModel, modeLabel, null, null, null, now + 1, true, false);
                    current.add(userMsg);
                    current.add(assistantMsg);
                    messagesLiveData.setValue(current);

                    streamViaActiveEngine(historySnapshot, promptToSend, attachName, attachContent, attachPath, convId, assistantMsg);
                }
        );
    }

    private void streamViaActiveEngine(
            List<ChatMessage> historySnapshot,
            String prompt,
            String attachName,
            String attachContent,
            String attachPath,
            long convId,
            ChatMessage assistantMsg
    ) {
        StringBuilder streamBuffer = new StringBuilder();
        lastStreamRenderMs = 0L;

        hybridController.generate(
                historySnapshot,
                prompt,
                attachName,
                attachContent,
                attachPath,
                new AiEngine.GenerationCallback() {
                    @Override
                    public void onStatusChanged(String statusMessage) {
                        executors.mainThread().execute(() -> modelBannerLiveData.setValue(statusMessage));
                    }

                    @Override
                    public void onToken(String partialDelta) {
                        if (stopRequested) {
                            return;
                        }
                        streamBuffer.append(partialDelta);
                        long now = System.currentTimeMillis();
                        if (now - lastStreamRenderMs >= 65L) {
                            lastStreamRenderMs = now;
                            String snapshot = streamBuffer.toString();
                            executors.mainThread().execute(() -> updateStreamingMessage(assistantMsg, snapshot));
                        }
                    }

                    @Override
                    public void onCompleted(String fullResponse, String modelUsed, String sourceMode) {
                        executors.mainThread().execute(() -> {
                            modelBannerLiveData.setValue(null);
                            assistantMsg.setContent(fullResponse);
                            assistantMsg.setModelUsed(modelUsed);
                            assistantMsg.setSourceMode(sourceMode);
                            assistantMsg.setStreaming(false);
                            messagesLiveData.setValue(new ArrayList<>(getCurrentMessages()));
                            isGeneratingLiveData.setValue(false);
                            chatRepository.updateAssistantResponse(
                                    convId, assistantMsg.getId(), fullResponse, modelUsed, sourceMode);
                            if (preferences.isVoiceResponsesEnabled()) {
                                voiceOutputManager.speak(assistantMsg.getId(), fullResponse);
                            }
                        });
                    }

                    @Override
                    public void onError(int errorCode, String errorMessage) {
                        executors.mainThread().execute(() -> {
                            modelBannerLiveData.setValue(null);
                            String partial = streamBuffer.toString();
                            String finalText = partial.isEmpty()
                                    ? "**Connection Error (" + errorCode + ")**\n\n" + errorMessage
                                    : partial + "\n\n---\n_Interrupted: " + errorMessage + "_";
                            assistantMsg.setContent(finalText);
                            assistantMsg.setSourceMode("Error");
                            assistantMsg.setStreaming(false);
                            messagesLiveData.setValue(new ArrayList<>(getCurrentMessages()));
                            isGeneratingLiveData.setValue(false);
                            chatRepository.updateAssistantResponse(
                                    convId, assistantMsg.getId(), finalText, assistantMsg.getModelUsed(), "Error");
                        });
                    }
                }
        );
    }

    private void updateStreamingMessage(ChatMessage assistantMsg, String text) {
        if (stopRequested) {
            return;
        }
        assistantMsg.setContent(text);
        messagesLiveData.setValue(new ArrayList<>(getCurrentMessages()));
    }

    public void stopGeneration() {
        stopRequested = true;
        hybridController.stopGeneration();
        modelBannerLiveData.setValue(null);

        List<ChatMessage> current = new ArrayList<>(getCurrentMessages());
        boolean changed = false;
        for (ChatMessage msg : current) {
            if (msg.isStreaming()) {
                msg.setStreaming(false);
                if (msg.getContent() == null || msg.getContent().isEmpty()) {
                    msg.setContent("_Generation stopped._");
                }
                chatRepository.updateAssistantResponse(
                        msg.getConversationId(), msg.getId(), msg.getContent(), msg.getModelUsed(), msg.getSourceMode());
                changed = true;
            }
        }
        if (changed) {
            messagesLiveData.setValue(current);
        }
        isGeneratingLiveData.setValue(false);
    }

    public void regenerateFrom(@NonNull ChatMessage assistantMessage) {
        List<ChatMessage> current = new ArrayList<>(getCurrentMessages());
        int idx = -1;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).getId() == assistantMessage.getId()) {
                idx = i;
                break;
            }
        }
        if (idx <= 0) {
            return;
        }
        ChatMessage priorUser = null;
        for (int i = idx - 1; i >= 0; i--) {
            if (ChatMessage.ROLE_USER.equals(current.get(i).getRole())) {
                priorUser = current.get(i);
                break;
            }
        }
        if (priorUser == null) {
            return;
        }
        chatRepository.deleteMessage(assistantMessage.getId());
        current.remove(idx);
        messagesLiveData.setValue(current);
        if (priorUser.getAttachmentName() != null || priorUser.getAttachmentPath() != null) {
            setPendingAttachment(
                    priorUser.getAttachmentName(),
                    priorUser.getAttachmentContent(),
                    priorUser.getAttachmentPath()
            );
        }
        sendUserMessage(priorUser.getContent());
    }

    public void deleteMessage(@NonNull ChatMessage target) {
        List<ChatMessage> current = new ArrayList<>(getCurrentMessages());
        current.removeIf(item -> item.getId() == target.getId());
        messagesLiveData.setValue(current);
        chatRepository.deleteMessage(target.getId());
    }

    public void deleteConversation(long conversationId) {
        chatRepository.deleteConversation(conversationId);
        Long active = activeConversationId.getValue();
        if (active != null && active == conversationId) {
            startNewChat();
        }
    }

    public void saveCurrentConversationToLibrary() {
        Long active = activeConversationId.getValue();
        if (active != null && active > 0) {
            chatRepository.saveConversationToLibrary(active);
        }
    }

    public void clearAllHistory() {
        chatRepository.clearAllConversations();
        startNewChat();
    }

    public void toggleBookmark(@NonNull ChatMessage target) {
        List<ChatMessage> current = new ArrayList<>(getCurrentMessages());
        for (ChatMessage item : current) {
            if (item.getId() == target.getId()) {
                boolean next = !item.isBookmarked();
                item.setBookmarked(next);
                chatRepository.updateBookmark(item.getId(), next);
                break;
            }
        }
        messagesLiveData.setValue(current);
    }

    private List<ChatMessage> getCurrentMessages() {
        List<ChatMessage> list = messagesLiveData.getValue();
        return list == null ? new ArrayList<>() : list;
    }

    private String formatModeLabel(String mode) {
        if (PreferencesManager.MODE_OFFLINE.equals(mode)) {
            return "Offline";
        }
        if (PreferencesManager.MODE_ONLINE.equals(mode)) {
            return "Online";
        }
        return "Auto";
    }
}
