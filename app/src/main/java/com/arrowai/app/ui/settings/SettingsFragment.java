package com.arrowai.app.ui.settings;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.arrowai.app.ArrowApplication;
import com.arrowai.app.R;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.databinding.FragmentSettingsBinding;
import com.arrowai.app.ui.chat.ChatViewModel;
import com.arrowai.app.ui.library.LibraryViewModel;
import com.arrowai.app.voice.VoiceInputManager;
import com.arrowai.app.voice.VoiceOutputManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/**
 * Settings screen implementing all 7 sections: General, AI Models, AI Configuration, Voice, Appearance, Privacy, About.
 */
public class SettingsFragment extends Fragment {

    private static final String[] LANGUAGES = {"English", "Spanish", "French", "German", "Hindi", "Japanese"};
    private static final String[] VOICE_LOCALES = {"en-US", "en-GB", "en-IN", "es-ES", "fr-FR", "de-DE", "hi-IN", "ja-JP"};
    private static final String[] ONLINE_MODELS = {
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
            "qwen/qwen3.8-27b",
            "allam-2-7b"
    };
    private static final String[] ACCELERATORS = {"CPU", "GPU", "NPU"};

    private FragmentSettingsBinding binding;
    private SettingsViewModel settingsViewModel;
    private ChatViewModel chatViewModel;
    private LibraryViewModel libraryViewModel;

    private final ActivityResultLauncher<String[]> modelImportLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handleModelImport);

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        settingsViewModel = new ViewModelProvider(requireActivity()).get(SettingsViewModel.class);
        chatViewModel = new ViewModelProvider(requireActivity()).get(ChatViewModel.class);
        libraryViewModel = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        bindCurrentValues();
        setupActions();
        observeState();
    }

    private void bindCurrentValues() {
        PreferencesManager prefs = settingsViewModel.getPreferences();

        binding.tvAppDeviceInfo.setText(settingsViewModel.getDeviceHardwareSummary());
        binding.tvAppLanguageValue.setText(prefs.getAppLanguage());
        binding.switchNotifications.setChecked(prefs.isNotificationsEnabled());

        binding.tvOnlineModelValue.setText(prefs.getSelectedOnlineModel());
        binding.etBackendUrl.setText(prefs.getBackendUrl());
        binding.etProxyAuthToken.setText(prefs.getProxyAuthToken());
        binding.tvAcceleratorValue.setText(prefs.getOfflineAccelerator());

        binding.switchVoiceResponses.setChecked(prefs.isVoiceResponsesEnabled());
        float speed = Math.max(0.6f, Math.min(1.8f, prefs.getVoiceSpeed()));
        binding.sliderVoiceSpeed.setValue(speed);
        binding.tvVoiceSpeedLabel.setText(String.format(Locale.US, "Speech Speed: %.1fx", speed));
        binding.tvVoiceLanguageValue.setText(prefs.getVoiceLanguage());
        String voiceName = prefs.getVoiceName();
        binding.tvVoiceProfileValue.setText(voiceName.isEmpty() ? "System Default" : voiceName);
        updateVoiceOfflineSummary();

        binding.switchDarkTheme.setChecked(prefs.isDarkThemeEnabled());
        binding.tvAccentValue.setText(
                PreferencesManager.ACCENT_CYAN.equals(prefs.getAccentColor()) ? "Cyan (#00D9FF)" : "Purple (#8B35FF)");

        float fontScale = Math.max(0.85f, Math.min(1.25f, prefs.getFontScale()));
        binding.sliderFontScale.setValue(fontScale);
        binding.tvFontScaleLabel.setText(String.format(Locale.US, "Message Font Size: %d%%", Math.round(fontScale * 100)));

        binding.switchMemoryContext.setChecked(prefs.isMemoryContextEnabled());
    }

    private void setupActions() {
        PreferencesManager prefs = settingsViewModel.getPreferences();

        binding.rowAppLanguage.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("App Language")
                        .setItems(LANGUAGES, (dialog, which) -> {
                            prefs.setAppLanguage(LANGUAGES[which]);
                            binding.tvAppLanguageValue.setText(LANGUAGES[which]);
                        })
                        .show());

        binding.switchNotifications.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setNotificationsEnabled(isChecked));

        binding.rowOnlineModel.setOnClickListener(v -> {
            java.util.List<String> models = settingsViewModel.getAvailableOnlineModels().getValue();
            String[] choices = (models != null && !models.isEmpty())
                    ? models.toArray(new String[0])
                    : ONLINE_MODELS;
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Select Online Groq Model")
                    .setItems(choices, (dialog, which) -> {
                        prefs.setSelectedOnlineModel(choices[which]);
                        binding.tvOnlineModelValue.setText(choices[which]);
                        chatViewModel.refreshHeaderStatus();
                    })
                    .show();
        });

        binding.btnSaveBackend.setOnClickListener(v -> {
            String url = binding.etBackendUrl.getText() == null ? "" : binding.etBackendUrl.getText().toString().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(requireContext(), "Enter a valid http:// or https:// proxy URL", Toast.LENGTH_SHORT).show();
                return;
            }
            String token = binding.etProxyAuthToken.getText() == null
                    ? ""
                    : binding.etProxyAuthToken.getText().toString().trim();
            prefs.setBackendUrl(url);
            prefs.setProxyAuthToken(token);
            Toast.makeText(requireContext(), "Proxy configuration saved", Toast.LENGTH_SHORT).show();
        });

        binding.btnTestConnection.setOnClickListener(v -> settingsViewModel.testProxyConnection());

        binding.rowOfflineAccelerator.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("LiteRT-LM Hardware Backend")
                        .setItems(ACCELERATORS, (dialog, which) -> {
                            prefs.setOfflineAccelerator(ACCELERATORS[which]);
                            binding.tvAcceleratorValue.setText(ACCELERATORS[which]);
                        })
                        .show());

        binding.btnDownloadModel.setOnClickListener(v -> settingsViewModel.startModelDownloadOrCancel());
        binding.btnImportModel.setOnClickListener(v ->
                modelImportLauncher.launch(new String[]{"application/octet-stream", "*/*"}));
        binding.btnDeleteModel.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Delete Offline Model")
                        .setMessage("Remove gemma-4-E4B-it.litertlm from device storage?")
                        .setPositiveButton("Delete", (dialog, which) -> {
                            settingsViewModel.deleteOfflineModel();
                            Toast.makeText(requireContext(), "Offline model deleted.", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show());
        binding.btnUnloadModelSettings.setOnClickListener(v -> {
            settingsViewModel.unloadOfflineModel();
            Toast.makeText(requireContext(), "Gemma 4 E4B-it unloaded from RAM.", Toast.LENGTH_SHORT).show();
        });

        binding.switchVoiceResponses.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setVoiceResponsesEnabled(isChecked));

        binding.sliderVoiceSpeed.addOnChangeListener((slider, value, fromUser) -> {
            prefs.setVoiceSpeed(value);
            ((ArrowApplication) requireActivity().getApplication()).getVoiceOutputManager().applyPreferences();
            binding.tvVoiceSpeedLabel.setText(String.format(Locale.US, "Speech Speed: %.1fx", value));
        });

        binding.rowVoiceLanguage.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Voice Language")
                        .setItems(VOICE_LOCALES, (dialog, which) -> {
                            prefs.setVoiceLanguage(VOICE_LOCALES[which]);
                            ((ArrowApplication) requireActivity().getApplication()).getVoiceOutputManager().applyPreferences();
                            binding.tvVoiceLanguageValue.setText(VOICE_LOCALES[which]);
                            updateVoiceOfflineSummary();
                        })
                        .show());

        binding.rowVoiceSelection.setOnClickListener(v -> {
            VoiceOutputManager ttsMgr = ((ArrowApplication) requireActivity().getApplication()).getVoiceOutputManager();
            java.util.List<String> voices = ttsMgr.getAvailableVoiceNames();
            if (voices.isEmpty()) {
                Toast.makeText(requireContext(), "No additional system TTS voices found.", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] choices = voices.toArray(new String[0]);
            String[] labels = ttsMgr.getVoiceDisplayLabels(voices).toArray(new String[0]);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Select TTS Voice")
                    .setItems(labels, (dialog, which) -> {
                        prefs.setVoiceName(choices[which]);
                        ttsMgr.applyPreferences();
                        binding.tvVoiceProfileValue.setText(choices[which]);
                        updateVoiceOfflineSummary();
                    })
                    .show();
        });

        binding.switchDarkTheme.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isChecked) {
                binding.switchDarkTheme.setChecked(true);
                Toast.makeText(requireContext(), "ARROW AI is crafted exclusively for Obsidian Dark mode.", Toast.LENGTH_SHORT).show();
            }
            prefs.setDarkThemeEnabled(true);
        });

        binding.rowAccentColor.setOnClickListener(v -> {
            String[] accents = {"Purple (#8B35FF)", "Cyan (#00D9FF)"};
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Accent Colour")
                    .setItems(accents, (dialog, which) -> {
                        String next = which == 1 ? PreferencesManager.ACCENT_CYAN : PreferencesManager.ACCENT_PURPLE;
                        prefs.setAccentColor(next);
                        requireActivity().recreate();
                    })
                    .show();
        });

        binding.sliderFontScale.addOnChangeListener((slider, value, fromUser) -> {
            prefs.setFontScale(value);
            binding.tvFontScaleLabel.setText(String.format(Locale.US, "Message Font Size: %d%%", Math.round(value * 100)));
        });

        binding.switchMemoryContext.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.setMemoryContextEnabled(isChecked));

        binding.btnClearHistory.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Clear Conversation History")
                        .setMessage("Delete all chat sessions and message history?")
                .setPositiveButton("Clear", (dialog, which) -> {
                    chatViewModel.clearAllHistory();
                    Toast.makeText(requireContext(), "Conversation history cleared.", Toast.LENGTH_SHORT).show();
                })
                        .setNegativeButton("Cancel", null)
                        .show());

        binding.btnDeleteLocalData.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Delete All Local Data")
                        .setMessage("This removes all saved chats, library bookmarks, snippets, documents, and cached items.")
                        .setPositiveButton("Delete All", (dialog, which) -> {
                            chatViewModel.clearAllHistory();
                            libraryViewModel.clearAll();
                            Toast.makeText(requireContext(), "All local data deleted.", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show());

        binding.btnCreditsLicences.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Credits & Open-Source Licences")
                        .setMessage("ARROW AI v1.0.0 — Think Faster. Go Further.\n\n"
                                + "• Google LiteRT-LM & Gemma 4 E4B-it (Apache 2.0)\n"
                                + "• Groq Cloud API (via secure Node.js Express proxy)\n"
                                + "• AndroidX Room, Lifecycle, Material 3 (Apache 2.0)\n"
                                + "• Square Retrofit & OkHttp (Apache 2.0)\n"
                                + "• Markwon & Prism4j (Apache 2.0)")
                        .setPositiveButton("Close", null)
                        .show());
    }

    private void handleModelImport(@Nullable Uri uri) {
        if (uri != null) {
            settingsViewModel.importLocalModelFile(uri);
        }
    }

    private void observeState() {
        settingsViewModel.getGroqStatus().observe(getViewLifecycleOwner(),
                status -> binding.tvGroqApiStatus.setText("Groq Proxy Status: " + status));

        settingsViewModel.getOfflineCompatibility().observe(getViewLifecycleOwner(),
                compat -> binding.tvOfflineModelInfo.setText(compat));

        settingsViewModel.getOfflineStatus().observe(getViewLifecycleOwner(),
                status -> binding.tvOfflineModelStatus.setText("Status: " + status));

        settingsViewModel.isDownloading().observe(getViewLifecycleOwner(), downloading ->
                binding.btnDownloadModel.setText(Boolean.TRUE.equals(downloading) ? "Cancel" : "Download"));

        settingsViewModel.getDownloadProgress().observe(getViewLifecycleOwner(), progress -> {
            if (progress == null || progress < 0) {
                binding.progressModelDownload.setVisibility(View.GONE);
            } else {
                binding.progressModelDownload.setVisibility(View.VISIBLE);
                binding.progressModelDownload.setProgress(progress);
            }
        });

        settingsViewModel.refreshOfflineStatus();
    }

    private void updateVoiceOfflineSummary() {
        if (binding == null || getContext() == null) {
            return;
        }
        VoiceInputManager stt = new VoiceInputManager(requireContext());
        VoiceOutputManager tts = ((ArrowApplication) requireActivity().getApplication()).getVoiceOutputManager();
        binding.tvVoiceOfflineStatus.setText(stt.getOfflineCapabilitySummary() + "\n" + tts.getOfflineVoiceSummary());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
