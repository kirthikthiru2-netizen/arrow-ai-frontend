package com.arrowai.app.data.local;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persistent preferences store for ARROW AI configuration, AI routing mode, voice, and appearance.
 */
public class PreferencesManager {

    public static final String MODE_AUTO = "auto";
    public static final String MODE_ONLINE = "online";
    public static final String MODE_OFFLINE = "offline";

    public static final String ACCENT_PURPLE = "purple";
    public static final String ACCENT_CYAN = "cyan";

    public static final String DEFAULT_BACKEND_URL = "http://10.0.2.2:3000/";
    public static final String DEFAULT_ONLINE_MODEL = "openai/gpt-oss-20b";
    public static final String OFFLINE_MODEL_ID = "gemma-4-E4B-it";
    public static final String OFFLINE_MODEL_FILENAME = "gemma-4-E4B-it.litertlm";

    private static final String PREF_NAME = "arrow_ai_prefs";
    private static final String KEY_ROUTING_MODE = "routing_mode";
    private static final String KEY_ONLINE_MODEL = "online_model";
    private static final String KEY_BACKEND_URL = "backend_url";
    private static final String KEY_PROXY_AUTH_TOKEN = "proxy_auth_token";
    private static final String KEY_VOICE_ENABLED = "voice_responses_enabled";
    private static final String KEY_VOICE_SPEED = "voice_speed";
    private static final String KEY_VOICE_LANG = "voice_language";
    private static final String KEY_VOICE_NAME = "voice_name";
    private static final String KEY_ACCENT = "appearance_accent";
    private static final String KEY_FONT_SCALE = "appearance_font_scale";
    private static final String KEY_DARK_THEME = "appearance_dark_theme";
    private static final String KEY_NOTIFICATIONS = "general_notifications";
    private static final String KEY_APP_LANGUAGE = "general_language";
    private static final String KEY_MEMORY_CONTEXT_ENABLED = "privacy_memory_context";
    private static final String KEY_OFFLINE_BACKEND_ACCEL = "offline_backend_accel";
    private static final String KEY_LAST_CONVERSATION_ID = "last_conversation_id";

    private final SharedPreferences prefs;

    public PreferencesManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getRoutingMode() {
        return prefs.getString(KEY_ROUTING_MODE, MODE_AUTO);
    }

    public void setRoutingMode(String mode) {
        prefs.edit().putString(KEY_ROUTING_MODE, mode).apply();
    }

    public String getSelectedOnlineModel() {
        return prefs.getString(KEY_ONLINE_MODEL, DEFAULT_ONLINE_MODEL);
    }

    public void setSelectedOnlineModel(String modelId) {
        prefs.edit().putString(KEY_ONLINE_MODEL, modelId).apply();
    }

    public String getBackendUrl() {
        return prefs.getString(KEY_BACKEND_URL, DEFAULT_BACKEND_URL);
    }

    public void setBackendUrl(String url) {
        String normalized = url == null ? DEFAULT_BACKEND_URL : url.trim();
        if (!normalized.endsWith("/")) {
            normalized = normalized + "/";
        }
        prefs.edit().putString(KEY_BACKEND_URL, normalized).apply();
    }

    public String getProxyAuthToken() {
        String raw = prefs.getString(KEY_PROXY_AUTH_TOKEN, "");
        return raw == null ? "" : raw.trim();
    }

    public void setProxyAuthToken(String token) {
        String normalized = token == null ? "" : token.trim();
        prefs.edit().putString(KEY_PROXY_AUTH_TOKEN, normalized).apply();
    }

    public boolean isVoiceResponsesEnabled() {
        return prefs.getBoolean(KEY_VOICE_ENABLED, false);
    }

    public void setVoiceResponsesEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply();
    }

    public float getVoiceSpeed() {
        return prefs.getFloat(KEY_VOICE_SPEED, 1.0f);
    }

    public void setVoiceSpeed(float speed) {
        prefs.edit().putFloat(KEY_VOICE_SPEED, speed).apply();
    }

    public String getVoiceLanguage() {
        return prefs.getString(KEY_VOICE_LANG, "en-US");
    }

    public void setVoiceLanguage(String languageTag) {
        prefs.edit().putString(KEY_VOICE_LANG, languageTag).apply();
    }

    public String getVoiceName() {
        return prefs.getString(KEY_VOICE_NAME, "");
    }

    public void setVoiceName(String voiceName) {
        prefs.edit().putString(KEY_VOICE_NAME, voiceName).apply();
    }

    public String getAccentColor() {
        return prefs.getString(KEY_ACCENT, ACCENT_PURPLE);
    }

    public void setAccentColor(String accent) {
        prefs.edit().putString(KEY_ACCENT, accent).apply();
    }

    public float getFontScale() {
        return prefs.getFloat(KEY_FONT_SCALE, 1.0f);
    }

    public void setFontScale(float scale) {
        prefs.edit().putFloat(KEY_FONT_SCALE, scale).apply();
    }

    public boolean isDarkThemeEnabled() {
        return prefs.getBoolean(KEY_DARK_THEME, true);
    }

    public void setDarkThemeEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply();
    }

    public boolean isNotificationsEnabled() {
        return prefs.getBoolean(KEY_NOTIFICATIONS, true);
    }

    public void setNotificationsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply();
    }

    public String getAppLanguage() {
        return prefs.getString(KEY_APP_LANGUAGE, "English");
    }

    public void setAppLanguage(String language) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language).apply();
    }

    public boolean isMemoryContextEnabled() {
        return prefs.getBoolean(KEY_MEMORY_CONTEXT_ENABLED, true);
    }

    public void setMemoryContextEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_MEMORY_CONTEXT_ENABLED, enabled).apply();
    }

    public String getOfflineAccelerator() {
        return prefs.getString(KEY_OFFLINE_BACKEND_ACCEL, "CPU");
    }

    public void setOfflineAccelerator(String accelerator) {
        prefs.edit().putString(KEY_OFFLINE_BACKEND_ACCEL, accelerator).apply();
    }

    public long getLastConversationId() {
        return prefs.getLong(KEY_LAST_CONVERSATION_ID, -1L);
    }

    public void setLastConversationId(long conversationId) {
        prefs.edit().putLong(KEY_LAST_CONVERSATION_ID, conversationId).apply();
    }
}
