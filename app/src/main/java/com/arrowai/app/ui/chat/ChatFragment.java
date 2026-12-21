package com.arrowai.app.ui.chat;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.arrowai.app.ArrowApplication;
import com.arrowai.app.R;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.databinding.FragmentChatBinding;
import com.arrowai.app.ui.library.LibraryItem;
import com.arrowai.app.ui.library.LibraryViewModel;
import com.arrowai.app.util.AppExecutors;
import com.arrowai.app.util.MarkdownRenderer;
import com.arrowai.app.voice.VoiceInputManager;
import com.arrowai.app.voice.VoiceOutputManager;

import java.util.List;

/**
 * Primary ChatGPT-inspired Dashboard & Conversation Fragment.
 */
public class ChatFragment extends Fragment implements ChatMessageAdapter.MessageActionListener {

    private FragmentChatBinding binding;
    private ChatViewModel viewModel;
    private LibraryViewModel libraryViewModel;
    private ChatMessageAdapter adapter;
    private VoiceInputManager voiceInputManager;
    private VoiceOutputManager voiceOutputManager;
    private PreferencesManager preferences;

    private final ActivityResultLauncher<String[]> documentPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handlePickedDocument);

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    beginVoiceRecognition();
                } else {
                    Toast.makeText(requireContext(), "Microphone permission denied.", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentChatBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ArrowApplication app = (ArrowApplication) requireActivity().getApplication();
        preferences = app.getPreferencesManager();
        voiceOutputManager = app.getVoiceOutputManager();
        voiceInputManager = new VoiceInputManager(requireContext());

        viewModel = new ViewModelProvider(requireActivity()).get(ChatViewModel.class);
        libraryViewModel = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        setupRecyclerView();
        setupStarterCards();
        setupComposer();
        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            PreferencesManager prefs = ((ArrowApplication) requireActivity().getApplication()).getPreferencesManager();
            adapter.setFontScale(prefs.getFontScale());
        }
    }

    private void setupRecyclerView() {
        adapter = new ChatMessageAdapter(requireContext(), this);
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        layoutManager.setStackFromEnd(true);
        binding.rvMessages.setLayoutManager(layoutManager);
        binding.rvMessages.setAdapter(adapter);
    }

    private void setupStarterCards() {
        binding.cardStarter1.setOnClickListener(v -> sendStarter(getString(R.string.starter_1_prompt)));
        binding.cardStarter2.setOnClickListener(v -> sendStarter(getString(R.string.starter_2_prompt)));
        binding.cardStarter3.setOnClickListener(v -> sendStarter(getString(R.string.starter_3_prompt)));
        binding.cardStarter4.setOnClickListener(v -> sendStarter(getString(R.string.starter_4_prompt)));
    }

    private void sendStarter(String prompt) {
        binding.etMessageInput.setText(prompt);
        submitPrompt();
    }

    private void setupComposer() {
        binding.btnSendStop.setOnClickListener(v -> {
            if (Boolean.TRUE.equals(viewModel.isGenerating().getValue())) {
                viewModel.stopGeneration();
            } else {
                submitPrompt();
            }
        });

        binding.etMessageInput.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submitPrompt();
                return true;
            }
            return false;
        });

        binding.btnAttach.setOnClickListener(v ->
                documentPickerLauncher.launch(new String[]{"image/*", "text/*", "application/json", "*/*"}));

        binding.btnMic.setOnClickListener(v -> {
            // Interrupt ongoing TTS speech before listening
            voiceOutputManager.stopSpeaking();
            if (voiceInputManager.isListening()) {
                voiceInputManager.stopListening();
                binding.llVoiceListening.setVisibility(View.GONE);
                return;
            }
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                beginVoiceRecognition();
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        binding.btnStopListening.setOnClickListener(v -> {
            voiceInputManager.stopListening();
            binding.llVoiceListening.setVisibility(View.GONE);
        });

        binding.btnRemoveAttachment.setOnClickListener(v -> viewModel.clearPendingAttachment());
        binding.btnBannerAction.setOnClickListener(v -> {
            viewModel.unloadLocalModel();
            Toast.makeText(requireContext(), "Local Gemma 4 E4B-it unloaded to free RAM.", Toast.LENGTH_SHORT).show();
        });
    }

    private void handlePickedDocument(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        Context appContext = requireContext().getApplicationContext();
        AppExecutors.getInstance().diskIo().execute(() -> {
            AttachmentHelper.AttachmentData data = AttachmentHelper.readFromUri(appContext, uri);
            AppExecutors.getInstance().mainThread().execute(() -> {
                if (data != null && isAdded()) {
                    viewModel.setPendingAttachment(data.displayName, data.extractedText, data.imagePath);
                    Toast.makeText(requireContext(),
                            getString(R.string.attachment_added) + ": " + data.displayName,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void submitPrompt() {
        String text = binding.etMessageInput.getText() == null
                ? ""
                : binding.etMessageInput.getText().toString();
        if (text.trim().isEmpty() && viewModel.getPendingAttachmentName().getValue() == null) {
            return;
        }
        binding.etMessageInput.setText("");
        viewModel.sendUserMessage(text);
    }

    private void observeViewModel() {
        viewModel.getMessages().observe(getViewLifecycleOwner(), this::renderMessages);

        viewModel.isGenerating().observe(getViewLifecycleOwner(), generating -> {
            boolean active = Boolean.TRUE.equals(generating);
            binding.btnSendStop.setImageResource(active ? R.drawable.ic_stop : R.drawable.ic_send);
            binding.btnSendStop.setContentDescription(
                    getString(active ? R.string.action_stop : R.string.action_send));
        });

        viewModel.getPendingAttachmentName().observe(getViewLifecycleOwner(), name -> {
            if (name == null || name.isEmpty()) {
                binding.llAttachmentPreview.setVisibility(View.GONE);
            } else {
                binding.llAttachmentPreview.setVisibility(View.VISIBLE);
                binding.tvAttachmentName.setText(name);
            }
        });

        viewModel.getPendingAttachmentPath().observe(getViewLifecycleOwner(), imagePath -> {
            if (AttachmentHelper.isImagePath(imagePath)) {
                AppExecutors.getInstance().diskIo().execute(() -> {
                    Bitmap thumb = AttachmentHelper.decodeThumbnail(imagePath, 128);
                    AppExecutors.getInstance().mainThread().execute(() -> {
                        if (binding != null && thumb != null) {
                            binding.ivAttachmentThumb.setVisibility(View.VISIBLE);
                            binding.ivAttachmentThumb.setImageBitmap(thumb);
                            binding.ivAttachmentIcon.setVisibility(View.GONE);
                        }
                    });
                });
            } else {
                binding.ivAttachmentThumb.setVisibility(View.GONE);
                binding.ivAttachmentThumb.setImageDrawable(null);
                binding.ivAttachmentIcon.setVisibility(View.VISIBLE);
            }
        });

        viewModel.getModelBanner().observe(getViewLifecycleOwner(), bannerText -> {
            if (bannerText == null || bannerText.isEmpty()) {
                binding.llModelBanner.setVisibility(View.GONE);
            } else {
                binding.llModelBanner.setVisibility(View.VISIBLE);
                binding.tvModelBannerText.setText(bannerText);
                boolean showUnload = viewModel.isLocalModelLoaded() || bannerText.contains("Gemma");
                binding.btnBannerAction.setVisibility(showUnload ? View.VISIBLE : View.GONE);
            }
        });

        voiceOutputManager.observeSpeakingMessageId().observe(getViewLifecycleOwner(), speakingId -> {
            if (adapter != null) {
                adapter.setSpeakingMessageId(speakingId == null ? -1L : speakingId);
            }
        });
    }

    private void beginVoiceRecognition() {
        ArrowApplication app = (ArrowApplication) requireActivity().getApplication();
        boolean preferOffline = PreferencesManager.MODE_OFFLINE.equals(preferences.getRoutingMode())
                || !app.getNetworkMonitor().isInternetCurrentlyAvailable();
        voiceInputManager.startListening(preferences.getVoiceLanguage(), preferOffline, new VoiceInputManager.Callback() {
            @Override
            public void onListeningStarted() {
                if (binding != null) {
                    binding.llVoiceListening.setVisibility(View.VISIBLE);
                    binding.tvVoiceListeningStatus.setText(R.string.listening_hint);
                }
            }

            @Override
            public void onPartialTranscript(String partialText) {
                if (binding != null && partialText != null && !partialText.isEmpty()) {
                    binding.tvVoiceListeningStatus.setText(partialText);
                }
            }

            @Override
            public void onFinalTranscript(String finalText) {
                if (binding != null && finalText != null && !finalText.isEmpty()) {
                    binding.etMessageInput.setText(finalText);
                    submitPrompt();
                }
            }

            @Override
            public void onError(String message) {
                if (isAdded()) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onListeningEnded() {
                if (binding != null) {
                    binding.llVoiceListening.setVisibility(View.GONE);
                }
            }
        });
    }

    private void renderMessages(List<ChatMessage> messages) {
        boolean empty = messages == null || messages.isEmpty();
        binding.svDashboardEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvMessages.setVisibility(empty ? View.GONE : View.VISIBLE);
        adapter.submitMessages(messages);
        if (!empty) {
            binding.rvMessages.scrollToPosition(messages.size() - 1);
        }
    }

    @Override
    public void onCopyMessage(ChatMessage message) {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("ARROW AI", message.getContent()));
            Toast.makeText(requireContext(), R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRegenerateMessage(ChatMessage message) {
        viewModel.regenerateFrom(message);
    }

    @Override
    public void onSpeakToggle(ChatMessage message) {
        voiceOutputManager.toggleSpeak(message.getId(), message.getContent());
    }

    @Override
    public void onBookmarkMessage(ChatMessage message) {
        viewModel.toggleBookmark(message);
        if (!message.isBookmarked()) {
            String snippet = message.getContent();
            String title = snippet.length() > 42 ? snippet.substring(0, 42).replace('\n', ' ') + "…" : snippet;
            libraryViewModel.addItem(
                    LibraryItem.TYPE_BOOKMARK,
                    title,
                    snippet,
                    "",
                    "General",
                    message.getConversationId()
            );
            Toast.makeText(requireContext(), R.string.saved_bookmark, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onSaveCodeSnippet(ChatMessage message) {
        MarkdownRenderer.CodeSnippet snippet = MarkdownRenderer.extractFirstCodeBlock(message.getContent());
        if (snippet == null) {
            return;
        }
        String title = snippet.language.toUpperCase() + " Snippet";
        libraryViewModel.addItem(
                LibraryItem.TYPE_CODE,
                title,
                snippet.code,
                snippet.language,
                "Code",
                message.getConversationId()
        );
        Toast.makeText(requireContext(), getString(R.string.saved_snippet) + " (" + snippet.language + ")", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDeleteMessage(ChatMessage message) {
        viewModel.deleteMessage(message);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (voiceInputManager != null) {
            voiceInputManager.stopListening();
        }
        binding = null;
    }
}
