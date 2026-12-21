package com.arrowai.app.ui.main;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioButton;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.arrowai.app.ArrowApplication;
import com.arrowai.app.R;
import com.arrowai.app.ai.DeviceCompatibilityChecker;
import com.arrowai.app.ai.OfflineGemmaEngine;
import com.arrowai.app.data.local.ConversationEntity;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.ModelDownloadManager;
import com.arrowai.app.databinding.ActivityMainBinding;
import com.arrowai.app.databinding.BottomSheetModelSelectorBinding;
import com.arrowai.app.ui.chat.ChatFragment;
import com.arrowai.app.ui.chat.ChatViewModel;
import com.arrowai.app.ui.library.LibraryFragment;
import com.arrowai.app.ui.settings.SettingsFragment;
import com.arrowai.app.ui.settings.SettingsViewModel;
import com.arrowai.app.util.NetworkMonitor;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

/**
 * Primary host activity for ARROW AI.
 * Coordinates the Navigation Drawer, New Chat / Library / Settings navigation, recent threads, and top status bar.
 */
public class MainActivity extends AppCompatActivity
        implements RecentConversationsAdapter.Listener, LibraryFragment.OnOpenConversationRequested {

    private static final String TAG_CHAT = "screen_chat";
    private static final String TAG_LIBRARY = "screen_library";
    private static final String TAG_SETTINGS = "screen_settings";

    private static final String[] CURATED_GROQ_MODELS = {
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
            "qwen/qwen3.8-27b",
            "allam-2-7b"
    };

    private ActivityMainBinding binding;
    private ChatViewModel chatViewModel;
    private SettingsViewModel settingsViewModel;
    private PreferencesManager preferences;
    private RecentConversationsAdapter recentAdapter;
    private NetworkMonitor networkMonitor;
    private boolean isNetworkAvailable = false;
    private String currentScreenTag = TAG_CHAT;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        preferences = ((ArrowApplication) getApplication()).getPreferencesManager();
        if (PreferencesManager.ACCENT_CYAN.equals(preferences.getAccentColor())) {
            setTheme(R.style.Theme_ArrowAI_CyanAccent);
        } else {
            setTheme(R.style.Theme_ArrowAI);
        }

        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT)
        );
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applyWindowInsets();

        chatViewModel = new ViewModelProvider(this).get(ChatViewModel.class);
        settingsViewModel = new ViewModelProvider(this).get(SettingsViewModel.class);
        networkMonitor = new NetworkMonitor(this);

        setupDrawerNavigation();
        setupBackNavigation();
        observeTopBarStatus();
        settingsViewModel.refreshAvailableOnlineModels();

        if (savedInstanceState == null) {
            navigateTo(TAG_CHAT, new ChatFragment());
        } else {
            currentScreenTag = savedInstanceState.getString("currentScreenTag", TAG_CHAT);
            highlightDrawerSelection();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("currentScreenTag", currentScreenTag);
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainContentRoot, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        ViewCompat.setOnApplyWindowInsetsListener(binding.navDrawerContainer, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, 0, bars.bottom);
            return windowInsets;
        });
    }

    private void setupDrawerNavigation() {
        recentAdapter = new RecentConversationsAdapter(this);
        binding.rvRecentConversations.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRecentConversations.setAdapter(recentAdapter);

        binding.btnDrawerMenu.setOnClickListener(v ->
                binding.drawerLayout.openDrawer(GravityCompat.START));

        binding.btnQuickNewChat.setOnClickListener(v -> {
            chatViewModel.startNewChat();
            navigateTo(TAG_CHAT, new ChatFragment());
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });

        binding.btnSaveChat.setOnClickListener(v -> {
            chatViewModel.saveCurrentConversationToLibrary();
            Toast.makeText(this, "Conversation saved to Library.", Toast.LENGTH_SHORT).show();
        });

        binding.btnModelSelector.setOnClickListener(v -> showModelSelectorSheet());

        binding.navItemNewChat.setOnClickListener(v -> {
            chatViewModel.startNewChat();
            navigateTo(TAG_CHAT, new ChatFragment());
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });

        binding.navItemLibrary.setOnClickListener(v -> {
            navigateTo(TAG_LIBRARY, new LibraryFragment());
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });

        binding.navItemSettings.setOnClickListener(v -> {
            navigateTo(TAG_SETTINGS, new SettingsFragment());
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        });
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                    return;
                }
                if (!TAG_CHAT.equals(currentScreenTag)) {
                    navigateTo(TAG_CHAT, new ChatFragment());
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    private void navigateTo(String tag, Fragment fragment) {
        currentScreenTag = tag;
        Fragment existing = getSupportFragmentManager().findFragmentByTag(tag);
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, existing != null ? existing : fragment, tag)
                .commit();
        highlightDrawerSelection();
    }

    private void highlightDrawerSelection() {
        binding.navItemNewChat.setBackground(TAG_CHAT.equals(currentScreenTag)
                ? ContextCompat.getDrawable(this, R.drawable.bg_drawer_item_selected)
                : null);
        binding.navItemLibrary.setBackground(TAG_LIBRARY.equals(currentScreenTag)
                ? ContextCompat.getDrawable(this, R.drawable.bg_drawer_item_selected)
                : null);
        binding.navItemSettings.setBackground(TAG_SETTINGS.equals(currentScreenTag)
                ? ContextCompat.getDrawable(this, R.drawable.bg_drawer_item_selected)
                : null);
    }

    private void observeTopBarStatus() {
        chatViewModel.getStatusSubtitle().observe(this, status -> updateHeaderPills());
        networkMonitor.observeIsOnline().observe(this, online -> {
            isNetworkAvailable = Boolean.TRUE.equals(online);
            updateHeaderPills();
        });
        chatViewModel.getActiveConversationId().observe(this, id -> {
            if (recentAdapter != null && id != null) {
                recentAdapter.setSelectedConversationId(id);
            }
            binding.btnSaveChat.setVisibility(id != null && id > 0 ? View.VISIBLE : View.GONE);
        });
        chatViewModel.getRecentConversations().observe(this, entities -> {
            List<RecentConversationItem> mapped = new ArrayList<>();
            if (entities != null) {
                for (ConversationEntity e : entities) {
                    mapped.add(new RecentConversationItem(e.id, e.title, shortenModelName(e.modelUsed), e.updatedAt));
                }
            }
            updateRecentConversationsList(mapped);
        });
        updateHeaderPills();
    }

    public void updateRecentConversationsList(List<RecentConversationItem> items) {
        boolean empty = items == null || items.isEmpty();
        binding.tvNoRecent.setVisibility(empty ? View.VISIBLE : View.GONE);
        recentAdapter.submitList(items);
    }

    private void updateHeaderPills() {
        String mode = preferences.getRoutingMode();
        String onlineModel = preferences.getSelectedOnlineModel();

        if (PreferencesManager.MODE_OFFLINE.equals(mode)) {
            binding.tvActiveModelPill.setText("Offline · Gemma 4 E4B-it");
            binding.tvStatusText.setText(R.string.mode_offline);
            binding.viewStatusDot.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(this, R.color.arrow_cyan)));
        } else if (PreferencesManager.MODE_ONLINE.equals(mode)) {
            binding.tvActiveModelPill.setText("Online · " + shortenModelName(onlineModel));
            binding.tvStatusText.setText(isNetworkAvailable ? R.string.mode_online : R.string.mode_offline);
            binding.viewStatusDot.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(
                            this, isNetworkAvailable ? R.color.arrow_success : R.color.arrow_error)));
        } else {
            binding.tvActiveModelPill.setText(
                    (isNetworkAvailable ? "Auto · " : "Auto (Offline) · ") + shortenModelName(onlineModel));
            binding.tvStatusText.setText(isNetworkAvailable ? "Online" : "Offline");
            binding.viewStatusDot.setBackgroundTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(
                            this, isNetworkAvailable ? R.color.arrow_success : R.color.arrow_cyan)));
        }
    }

    private String shortenModelName(String modelId) {
        if (modelId == null) {
            return "Groq";
        }
        int slash = modelId.indexOf('/');
        return slash >= 0 && slash < modelId.length() - 1 ? modelId.substring(slash + 1) : modelId;
    }

    private void showModelSelectorSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        BottomSheetModelSelectorBinding sheet = BottomSheetModelSelectorBinding.inflate(getLayoutInflater());
        dialog.setContentView(sheet.getRoot());

        String currentMode = preferences.getRoutingMode();
        if (PreferencesManager.MODE_ONLINE.equals(currentMode)) {
            sheet.chipModeOnline.setChecked(true);
        } else if (PreferencesManager.MODE_OFFLINE.equals(currentMode)) {
            sheet.chipModeOffline.setChecked(true);
        } else {
            sheet.chipModeAuto.setChecked(true);
        }

        sheet.chipGroupMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipModeOnline)) {
                preferences.setRoutingMode(PreferencesManager.MODE_ONLINE);
            } else if (checkedIds.contains(R.id.chipModeOffline)) {
                preferences.setRoutingMode(PreferencesManager.MODE_OFFLINE);
            } else {
                preferences.setRoutingMode(PreferencesManager.MODE_AUTO);
            }
            chatViewModel.refreshHeaderStatus();
            updateHeaderPills();
        });

        String currentModel = preferences.getSelectedOnlineModel();
        List<String> modelOptions = settingsViewModel.getAvailableOnlineModels().getValue();
        String[] modelsToRender = (modelOptions != null && !modelOptions.isEmpty())
                ? modelOptions.toArray(new String[0])
                : CURATED_GROQ_MODELS;

        sheet.rgOnlineModels.removeAllViews();
        for (String modelId : modelsToRender) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(modelId);
            rb.setTextColor(ContextCompat.getColor(this, R.color.arrow_text_primary));
            rb.setButtonTintList(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.arrow_purple)));
            rb.setPadding(8, 14, 8, 14);
            rb.setChecked(modelId.equals(currentModel));
            rb.setOnClickListener(v -> {
                preferences.setSelectedOnlineModel(modelId);
                chatViewModel.refreshHeaderStatus();
                updateHeaderPills();
            });
            sheet.rgOnlineModels.addView(rb);
        }

        ArrowApplication app = (ArrowApplication) getApplication();
        OfflineGemmaEngine offlineEngine = app.getOfflineGemmaEngine();
        ModelDownloadManager downloadManager = app.getModelDownloadManager();
        DeviceCompatibilityChecker.Report compat = DeviceCompatibilityChecker.evaluate(this);

        if (!compat.compatible) {
            sheet.tvOfflineStatusSheet.setText(compat.message);
        } else if (!downloadManager.isModelDownloaded()) {
            sheet.tvOfflineStatusSheet.setText("Ready for download in Settings → AI Models (.litertlm)");
        } else if (offlineEngine.isModelLoaded()) {
            sheet.tvOfflineStatusSheet.setText("Loaded in RAM (" + preferences.getOfflineAccelerator() + ")");
            sheet.btnSheetUnloadOffline.setVisibility(View.VISIBLE);
            sheet.btnSheetUnloadOffline.setOnClickListener(v -> {
                offlineEngine.unloadModel();
                sheet.tvOfflineStatusSheet.setText("Model unloaded from RAM");
                sheet.btnSheetUnloadOffline.setVisibility(View.GONE);
            });
        } else {
            sheet.tvOfflineStatusSheet.setText(downloadManager.getModelSizeSummary());
        }
        dialog.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (networkMonitor != null) {
            networkMonitor.unregister();
        }
    }

    @Override
    public void onConversationSelected(RecentConversationItem item) {
        binding.drawerLayout.closeDrawer(GravityCompat.START);
        chatViewModel.loadConversation(item.getId());
        navigateTo(TAG_CHAT, new ChatFragment());
    }

    @Override
    public void onConversationDelete(RecentConversationItem item) {
        chatViewModel.deleteConversation(item.getId());
    }

    @Override
    public void openConversationFromLibrary(long conversationId) {
        chatViewModel.loadConversation(conversationId);
        navigateTo(TAG_CHAT, new ChatFragment());
    }
}
