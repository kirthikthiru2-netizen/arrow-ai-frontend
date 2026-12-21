package com.arrowai.app.ui.settings;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.arrowai.app.ArrowApplication;
import com.arrowai.app.ai.DeviceCompatibilityChecker;
import com.arrowai.app.ai.OfflineGemmaEngine;
import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.data.remote.GroqStreamClient;
import com.arrowai.app.data.remote.ModelDownloadManager;
import com.arrowai.app.data.remote.ProxyApiService;
import com.arrowai.app.data.remote.dto.GroqModelsResponse;
import com.arrowai.app.data.remote.dto.HealthResponse;
import com.arrowai.app.util.AppExecutors;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import retrofit2.Response;

/**
 * MVVM ViewModel managing Settings state, device specs, Groq proxy health, and offline Gemma 4 lifecycle.
 */
public class SettingsViewModel extends AndroidViewModel {

    private static final List<String> DEFAULT_MODELS = Arrays.asList(
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
            "qwen/qwen3.8-27b",
            "allam-2-7b"
    );

    private final PreferencesManager preferences;
    private final GroqStreamClient streamClient;
    private final ModelDownloadManager modelDownloadManager;
    private final OfflineGemmaEngine offlineGemmaEngine;

    private final MutableLiveData<String> groqStatusLiveData = new MutableLiveData<>("Not tested yet");
    private final MutableLiveData<String> offlineStatusLiveData = new MutableLiveData<>();
    private final MutableLiveData<String> offlineCompatibilityLiveData = new MutableLiveData<>();
    private final MutableLiveData<Integer> downloadProgressLiveData = new MutableLiveData<>(-1);
    private final MutableLiveData<Boolean> isDownloadingLiveData = new MutableLiveData<>(false);
    private final MutableLiveData<List<String>> availableOnlineModelsLiveData = new MutableLiveData<>(new ArrayList<>(DEFAULT_MODELS));

    public SettingsViewModel(@NonNull Application application) {
        super(application);
        ArrowApplication app = (ArrowApplication) application;
        this.preferences = app.getPreferencesManager();
        this.streamClient = app.getGroqStreamClient();
        this.modelDownloadManager = app.getModelDownloadManager();
        this.offlineGemmaEngine = app.getOfflineGemmaEngine();

        this.offlineGemmaEngine.setModelStateListener((loaded, desc) -> refreshOfflineStatus());
        refreshOfflineStatus();
    }

    public PreferencesManager getPreferences() {
        return preferences;
    }

    public LiveData<String> getGroqStatus() {
        return groqStatusLiveData;
    }

    public LiveData<String> getOfflineStatus() {
        return offlineStatusLiveData;
    }

    public LiveData<String> getOfflineCompatibility() {
        return offlineCompatibilityLiveData;
    }

    public LiveData<Integer> getDownloadProgress() {
        return downloadProgressLiveData;
    }

    public LiveData<Boolean> isDownloading() {
        return isDownloadingLiveData;
    }

    public LiveData<List<String>> getAvailableOnlineModels() {
        return availableOnlineModelsLiveData;
    }

    public void refreshOfflineStatus() {
        DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(getApplication());
        offlineCompatibilityLiveData.postValue(report.message);

        if (Boolean.TRUE.equals(isDownloadingLiveData.getValue())) {
            return;
        }
        String fileState = modelDownloadManager.getModelSizeSummary();
        if (offlineGemmaEngine.isModelLoaded()) {
            offlineStatusLiveData.postValue(fileState + " · Loaded in RAM");
        } else {
            offlineStatusLiveData.postValue(fileState);
        }
    }

    public void startModelDownloadOrCancel() {
        if (Boolean.TRUE.equals(isDownloadingLiveData.getValue())) {
            modelDownloadManager.cancelDownload();
            isDownloadingLiveData.setValue(false);
            downloadProgressLiveData.setValue(-1);
            refreshOfflineStatus();
            return;
        }

        DeviceCompatibilityChecker.Report report = DeviceCompatibilityChecker.evaluate(getApplication());
        if (!report.hasEnoughStorageForDownload && !modelDownloadManager.isModelDownloaded()) {
            offlineStatusLiveData.setValue("Not enough storage: 4.0 GB free needed (currently "
                    + String.format(Locale.US, "%.1f GB", report.freeStorageGb) + ").");
            return;
        }

        isDownloadingLiveData.setValue(true);
        downloadProgressLiveData.setValue(0);
        offlineStatusLiveData.setValue("Starting Gemma 4 E4B-it download (~3.66 GB)…");

        modelDownloadManager.downloadGemma4E4B(new ModelDownloadManager.DownloadCallback() {
            @Override
            public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                downloadProgressLiveData.setValue(percent);
                double mb = downloadedBytes / (1024.0 * 1024.0);
                if (totalBytes > 0) {
                    double totalMb = totalBytes / (1024.0 * 1024.0);
                    offlineStatusLiveData.setValue(String.format(Locale.US,
                            "Downloading: %d%% (%.0f / %.0f MB)", percent, mb, totalMb));
                } else {
                    offlineStatusLiveData.setValue(String.format(Locale.US, "Downloading: %.0f MB", mb));
                }
            }

            @Override
            public void onCompleted(File modelFile) {
                isDownloadingLiveData.setValue(false);
                downloadProgressLiveData.setValue(-1);
                refreshOfflineStatus();
            }

            @Override
            public void onError(String message) {
                isDownloadingLiveData.setValue(false);
                downloadProgressLiveData.setValue(-1);
                offlineStatusLiveData.setValue(message);
            }
        });
    }

    public void importLocalModelFile(@NonNull Uri uri) {
        isDownloadingLiveData.setValue(true);
        downloadProgressLiveData.setValue(25);
        offlineStatusLiveData.setValue("Importing local .litertlm file…");

        modelDownloadManager.importLocalModel(uri, new ModelDownloadManager.DownloadCallback() {
            @Override
            public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                double mb = downloadedBytes / (1024.0 * 1024.0);
                offlineStatusLiveData.setValue(String.format(Locale.US, "Importing: %.0f MB copied", mb));
            }

            @Override
            public void onCompleted(File modelFile) {
                isDownloadingLiveData.setValue(false);
                downloadProgressLiveData.setValue(-1);
                refreshOfflineStatus();
            }

            @Override
            public void onError(String message) {
                isDownloadingLiveData.setValue(false);
                downloadProgressLiveData.setValue(-1);
                offlineStatusLiveData.setValue(message);
            }
        });
    }

    public void deleteOfflineModel() {
        offlineGemmaEngine.unloadModel();
        modelDownloadManager.deleteModel();
        isDownloadingLiveData.setValue(false);
        downloadProgressLiveData.setValue(-1);
        refreshOfflineStatus();
    }

    public void unloadOfflineModel() {
        offlineGemmaEngine.unloadModel();
        refreshOfflineStatus();
    }

    public void testProxyConnection() {
        groqStatusLiveData.setValue("Checking proxy connection…");
        String baseUrl = preferences.getBackendUrl();
        String authToken = preferences.getProxyAuthToken();
        AppExecutors.getInstance().networkIo().execute(() -> {
            try {
                ProxyApiService api = streamClient.createProxyService(baseUrl, authToken);
                Response<HealthResponse> resp = api.checkHealth().execute();
                if (!resp.isSuccessful() || resp.body() == null) {
                    groqStatusLiveData.postValue("Proxy HTTP " + resp.code());
                    return;
                }
                HealthResponse health = resp.body();
                if (!health.groqConfigured) {
                    groqStatusLiveData.postValue("Proxy reachable · Configure GROQ_API_KEY/GROQ_API_KEYS on backend");
                    return;
                }
                if (health.authRequired) {
                    Response<GroqModelsResponse> modelsResp = api.listModels().execute();
                    if (modelsResp.code() == 401) {
                        groqStatusLiveData.postValue("Auth required (HTTP 401) · Enter matching Proxy Auth Token");
                        return;
                    }
                    if (!modelsResp.isSuccessful()) {
                        groqStatusLiveData.postValue("Proxy reachable, but model probe returned HTTP " + modelsResp.code());
                        return;
                    }
                }
                groqStatusLiveData.postValue("Connected · Groq API active ("
                        + (health.authRequired ? "authenticated" : "dev open mode") + ")");
                refreshAvailableOnlineModels();
            } catch (Exception e) {
                groqStatusLiveData.postValue("Unreachable (" + (e.getMessage() == null ? "timeout" : e.getMessage()) + ")");
            }
        });
    }

    public void refreshAvailableOnlineModels() {
        String baseUrl = preferences.getBackendUrl();
        String authToken = preferences.getProxyAuthToken();
        AppExecutors.getInstance().networkIo().execute(() -> {
            try {
                ProxyApiService api = streamClient.createProxyService(baseUrl, authToken);
                Response<GroqModelsResponse> resp = api.listModels().execute();
                if (resp.isSuccessful() && resp.body() != null && resp.body().data != null) {
                    List<String> ids = new ArrayList<>();
                    for (GroqModelsResponse.GroqModelDto dto : resp.body().data) {
                        if (dto != null && dto.id != null && !dto.id.trim().isEmpty()) {
                            ids.add(dto.id.trim());
                        }
                    }
                    if (!ids.isEmpty()) {
                        availableOnlineModelsLiveData.postValue(ids);
                    }
                }
            } catch (Exception ignored) {
            }
        });
    }

    public String getDeviceHardwareSummary() {
        ActivityManager am = (ActivityManager) getApplication().getSystemService(Context.ACTIVITY_SERVICE);
        double totalRamGb = 0;
        if (am != null) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            totalRamGb = info.totalMem / (1024.0 * 1024.0 * 1024.0);
        }
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "unknown";
        return String.format(Locale.US,
                "ARROW AI v1.0.0 · Android %s (API %d) · %s · %.1f GB RAM",
                Build.VERSION.RELEASE, Build.VERSION.SDK_INT, abi, totalRamGb);
    }
}
