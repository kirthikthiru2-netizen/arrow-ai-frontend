package com.arrowai.app;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

import com.arrowai.app.ai.HybridAiController;
import com.arrowai.app.ai.OfflineGemmaEngine;
import com.arrowai.app.ai.OnlineGroqEngine;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.ModelDownloadManager;
import com.arrowai.app.util.AppExecutors;
import com.arrowai.app.util.NetworkMonitor;
import com.arrowai.app.voice.VoiceOutputManager;

/**
 * Application entry point for ARROW AI.
 * Lazily initializes networking, AI engines, and TTS off the critical startup path to keep cold launches fast.
 */
public class ArrowApplication extends Application implements ComponentCallbacks2 {

    public interface MemoryTrimListener {
        void onLowMemorySignal(int level);
    }

    private volatile PreferencesManager preferencesManager;
    private volatile NetworkMonitor networkMonitor;
    private volatile GroqStreamClient groqStreamClient;
    private volatile OnlineGroqEngine onlineGroqEngine;
    private volatile ModelDownloadManager modelDownloadManager;
    private volatile OfflineGemmaEngine offlineGemmaEngine;
    private volatile HybridAiController hybridAiController;
    private volatile VoiceOutputManager voiceOutputManager;
    private MemoryTrimListener memoryTrimListener;

    @Override
    public void onCreate() {
        super.onCreate();
        preferencesManager = new PreferencesManager(this);
        // Warm lightweight background singletons off the main thread
        AppExecutors.getInstance().diskIo().execute(() -> {
            getNetworkMonitor();
            getModelDownloadManager();
        });
    }

    public synchronized PreferencesManager getPreferencesManager() {
        if (preferencesManager == null) {
            preferencesManager = new PreferencesManager(this);
        }
        return preferencesManager;
    }

    public synchronized NetworkMonitor getNetworkMonitor() {
        if (networkMonitor == null) {
            networkMonitor = new NetworkMonitor(this);
        }
        return networkMonitor;
    }

    public synchronized GroqStreamClient getGroqStreamClient() {
        if (groqStreamClient == null) {
            groqStreamClient = new GroqStreamClient();
        }
        return groqStreamClient;
    }

    public synchronized OnlineGroqEngine getOnlineGroqEngine() {
        if (onlineGroqEngine == null) {
            onlineGroqEngine = new OnlineGroqEngine(getPreferencesManager(), getGroqStreamClient());
        }
        return onlineGroqEngine;
    }

    public synchronized ModelDownloadManager getModelDownloadManager() {
        if (modelDownloadManager == null) {
            modelDownloadManager = new ModelDownloadManager(this);
        }
        return modelDownloadManager;
    }

    public synchronized OfflineGemmaEngine getOfflineGemmaEngine() {
        if (offlineGemmaEngine == null) {
            offlineGemmaEngine = new OfflineGemmaEngine(
                    this, getPreferencesManager(), getModelDownloadManager());
        }
        return offlineGemmaEngine;
    }

    public synchronized HybridAiController getHybridAiController() {
        if (hybridAiController == null) {
            hybridAiController = new HybridAiController(
                    getPreferencesManager(),
                    getNetworkMonitor(),
                    getOnlineGroqEngine(),
                    getOfflineGemmaEngine()
            );
        }
        return hybridAiController;
    }

    public synchronized VoiceOutputManager getVoiceOutputManager() {
        if (voiceOutputManager == null) {
            voiceOutputManager = new VoiceOutputManager(this, getPreferencesManager());
        }
        return voiceOutputManager;
    }

    public void setMemoryTrimListener(MemoryTrimListener listener) {
        this.memoryTrimListener = listener;
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_BACKGROUND) {
            if (offlineGemmaEngine != null) {
                offlineGemmaEngine.onLowMemoryTrim();
            }
            if (memoryTrimListener != null) {
                memoryTrimListener.onLowMemorySignal(level);
            }
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (offlineGemmaEngine != null) {
            offlineGemmaEngine.onLowMemoryTrim();
        }
        if (memoryTrimListener != null) {
            memoryTrimListener.onLowMemorySignal(TRIM_MEMORY_BACKGROUND);
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
    }
}
