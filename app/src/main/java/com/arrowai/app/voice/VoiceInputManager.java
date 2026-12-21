package com.arrowai.app.voice;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Wraps Android SpeechRecognizer with partial transcripts, language selection, and error mapping.
 */
public class VoiceInputManager {

    public interface Callback {
        void onListeningStarted();
        void onPartialTranscript(String partialText);
        void onFinalTranscript(String finalText);
        void onError(String message);
        void onListeningEnded();
    }

    private final Context appContext;
    private SpeechRecognizer speechRecognizer;
    private boolean listening = false;

    public VoiceInputManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    public boolean isRecognitionAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(appContext);
    }

    public boolean isListening() {
        return listening;
    }

    public void startListening(@NonNull String languageTag, @NonNull Callback callback) {
        if (!isRecognitionAvailable()) {
            callback.onError("Speech recognition service is not installed on this device.");
            return;
        }
        stopListening();

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                listening = true;
                callback.onListeningStarted();
            }

            @Override
            public void onBeginningOfSpeech() {
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
            }

            @Override
            public void onError(int error) {
                listening = false;
                callback.onError(mapError(error));
                callback.onListeningEnded();
            }

            @Override
            public void onResults(Bundle results) {
                listening = false;
                ArrayList<String> matches = results == null
                        ? null
                        : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                    callback.onFinalTranscript(matches.get(0).trim());
                } else {
                    callback.onError("No speech detected.");
                }
                callback.onListeningEnded();
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults == null
                        ? null
                        : partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                    callback.onPartialTranscript(matches.get(0));
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        });

        Locale locale = Locale.forLanguageTag(languageTag == null || languageTag.isEmpty() ? "en-US" : languageTag);
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag());
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        try {
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            callback.onError("Unable to start microphone input: " + e.getMessage());
            callback.onListeningEnded();
        }
    }

    public void stopListening() {
        listening = false;
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }

    private String mapError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Microphone audio capture error.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Microphone permission is required for voice input.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Network speech recognition unavailable offline.";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Could not recognize speech. Please try again.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Speech recognizer is busy.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "No speech input detected.";
            default:
                return "Speech recognition unavailable (code " + error + ").";
        }
    }
}
