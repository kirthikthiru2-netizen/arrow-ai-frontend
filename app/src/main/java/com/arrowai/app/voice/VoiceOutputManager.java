package com.arrowai.app.voice;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.arrowai.app.data.local.PreferencesManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Manages Android TextToSpeech playback, Markdown sanitization, offline-capable voice selection, and interruption.
 */
public class VoiceOutputManager implements TextToSpeech.OnInitListener {

    private final PreferencesManager preferences;
    private final MutableLiveData<Long> speakingMessageIdLiveData = new MutableLiveData<>(-1L);
    private TextToSpeech tts;
    private volatile boolean initialized = false;

    public VoiceOutputManager(@NonNull Context context, @NonNull PreferencesManager preferences) {
        this.preferences = preferences;
        this.tts = new TextToSpeech(context.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) {
            initialized = false;
            return;
        }
        initialized = true;
        applyPreferences();
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                try {
                    speakingMessageIdLiveData.postValue(Long.parseLong(utteranceId));
                } catch (NumberFormatException ignored) {
                }
            }

            @Override
            public void onDone(String utteranceId) {
                speakingMessageIdLiveData.postValue(-1L);
            }

            @Override
            public void onError(String utteranceId, int errorCode) {
                speakingMessageIdLiveData.postValue(-1L);
            }

            @SuppressWarnings("deprecation")
            @Override
            public void onError(String utteranceId) {
                speakingMessageIdLiveData.postValue(-1L);
            }
        });
    }

    public LiveData<Long> observeSpeakingMessageId() {
        return speakingMessageIdLiveData;
    }

    public boolean isSpeakingMessage(long messageId) {
        Long active = speakingMessageIdLiveData.getValue();
        return active != null && active == messageId;
    }

    public boolean isOfflineVoiceReady() {
        if (!initialized || tts == null) {
            return false;
        }
        Locale target = Locale.forLanguageTag(preferences.getVoiceLanguage());
        int availability = tts.isLanguageAvailable(target);
        if (availability < TextToSpeech.LANG_AVAILABLE) {
            return false;
        }
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                for (Voice voice : voices) {
                    if (voice.getLocale() != null
                            && voice.getLocale().getLanguage().equalsIgnoreCase(target.getLanguage())
                            && !voice.isNetworkConnectionRequired()) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public String getOfflineVoiceSummary() {
        if (!initialized || tts == null) {
            return "TTS: Initializing voice engine…";
        }
        if (isOfflineVoiceReady()) {
            return "TTS: Offline voice pack ready (" + preferences.getVoiceLanguage() + ")";
        }
        return "TTS: Offline voice missing for " + preferences.getVoiceLanguage() + " (install TTS data in Android Settings)";
    }

    public void toggleSpeak(long messageId, String rawMarkdown) {
        if (isSpeakingMessage(messageId)) {
            stopSpeaking();
            return;
        }
        speak(messageId, rawMarkdown);
    }

    public void speak(long messageId, String rawMarkdown) {
        if (!initialized || tts == null) {
            return;
        }
        applyPreferences();
        String spoken = sanitizeForSpeech(rawMarkdown);
        if (spoken.isEmpty()) {
            return;
        }
        Bundle params = new Bundle();
        speakingMessageIdLiveData.postValue(messageId);
        tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, String.valueOf(messageId));
    }

    public void stopSpeaking() {
        if (tts != null) {
            try {
                tts.stop();
            } catch (Exception ignored) {
            }
        }
        speakingMessageIdLiveData.postValue(-1L);
    }

    public List<String> getAvailableVoiceNames() {
        if (!initialized || tts == null) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                String langPrefix = Locale.forLanguageTag(preferences.getVoiceLanguage()).getLanguage();
                for (Voice voice : voices) {
                    if (voice.getLocale() != null && voice.getLocale().getLanguage().equalsIgnoreCase(langPrefix)) {
                        names.add(voice.getName());
                    }
                }
                if (names.isEmpty()) {
                    for (Voice voice : voices) {
                        names.add(voice.getName());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        Collections.sort(names);
        return names;
    }

    public List<String> getVoiceDisplayLabels(List<String> voiceNames) {
        if (!initialized || tts == null || voiceNames == null) {
            return Collections.emptyList();
        }
        List<String> labels = new ArrayList<>(voiceNames.size());
        try {
            Set<Voice> voices = tts.getVoices();
            for (String name : voiceNames) {
                String tag = "";
                if (voices != null) {
                    for (Voice v : voices) {
                        if (name.equals(v.getName())) {
                            tag = v.isNetworkConnectionRequired() ? " (Network)" : " (Offline)";
                            break;
                        }
                    }
                }
                labels.add(name + tag);
            }
        } catch (Exception e) {
            return voiceNames;
        }
        return labels;
    }

    public void applyPreferences() {
        if (!initialized || tts == null) {
            return;
        }
        Locale locale = Locale.forLanguageTag(preferences.getVoiceLanguage());
        tts.setLanguage(locale);
        tts.setSpeechRate(Math.max(0.6f, Math.min(1.8f, preferences.getVoiceSpeed())));

        String preferredVoice = preferences.getVoiceName();
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices != null) {
                if (preferredVoice != null && !preferredVoice.isEmpty()) {
                    for (Voice v : voices) {
                        if (preferredVoice.equals(v.getName())) {
                            tts.setVoice(v);
                            return;
                        }
                    }
                }
                // Default to an offline-capable voice matching the selected locale when available
                for (Voice v : voices) {
                    if (v.getLocale() != null
                            && v.getLocale().getLanguage().equalsIgnoreCase(locale.getLanguage())
                            && !v.isNetworkConnectionRequired()) {
                        tts.setVoice(v);
                        return;
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void shutdown() {
        stopSpeaking();
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
    }

    public static String sanitizeForSpeech(String markdown) {
        if (markdown == null) {
            return "";
        }
        String text = markdown
                .replaceAll("```[\\s\\S]*?```", " code snippet omitted. ")
                .replaceAll("`([^`]*)`", "$1")
                .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "")
                .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1")
                .replaceAll("(?m)^#{1,6}\\s*", "")
                .replaceAll("[*_~>]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return text;
    }
}
