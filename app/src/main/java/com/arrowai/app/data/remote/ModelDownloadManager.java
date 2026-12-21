package com.arrowai.app.data.remote;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.annotation.NonNull;

import com.arrowai.app.data.local.PreferencesManager;
import com.arrowai.app.util.AppExecutors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Manages downloading, importing, inspecting, and deleting the official Gemma 4 E4B-it .litertlm artifact.
 */
public class ModelDownloadManager {

    public static final String GEMMA_4_E4B_URL =
            "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm";

    public interface DownloadCallback {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onCompleted(File modelFile);
        void onError(String message);
    }

    private final Context appContext;
    private final OkHttpClient client;
    private volatile Call activeDownloadCall;
    private volatile boolean cancelled = false;

    public ModelDownloadManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.client = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
    }

    public File getModelsDirectory() {
        File dir = new File(appContext.getFilesDir(), "models");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public File getModelFile() {
        return new File(getModelsDirectory(), PreferencesManager.OFFLINE_MODEL_FILENAME);
    }

    public boolean isModelDownloaded() {
        File f = getModelFile();
        return f.exists() && f.isFile() && f.length() > 1024L * 1024L;
    }

    public String getModelSizeSummary() {
        File f = getModelFile();
        if (!f.exists()) {
            return "Not downloaded";
        }
        double gb = f.length() / (1024.0 * 1024.0 * 1024.0);
        return String.format(Locale.US, "Ready on device (%.2f GB)", gb);
    }

    public boolean deleteModel() {
        cancelDownload();
        File part = new File(getModelsDirectory(), PreferencesManager.OFFLINE_MODEL_FILENAME + ".part");
        if (part.exists()) {
            part.delete();
        }
        File file = getModelFile();
        return !file.exists() || file.delete();
    }

    public void cancelDownload() {
        cancelled = true;
        Call call = activeDownloadCall;
        if (call != null && !call.isCanceled()) {
            call.cancel();
        }
    }

    public void downloadGemma4E4B(@NonNull DownloadCallback callback) {
        cancelled = false;
        AppExecutors.getInstance().networkIo().execute(() -> {
            File target = getModelFile();
            if (isModelDownloaded()) {
                AppExecutors.getInstance().mainThread().execute(() -> callback.onCompleted(target));
                return;
            }

            File partFile = new File(getModelsDirectory(), PreferencesManager.OFFLINE_MODEL_FILENAME + ".part");
            long existingBytes = partFile.exists() ? partFile.length() : 0L;

            Request.Builder reqBuilder = new Request.Builder().url(GEMMA_4_E4B_URL);
            if (existingBytes > 0) {
                reqBuilder.header("Range", "bytes=" + existingBytes + "-");
            }

            Call call = client.newCall(reqBuilder.build());
            activeDownloadCall = call;

            try (Response response = call.execute()) {
                if (!response.isSuccessful() && response.code() != 206) {
                    notifyError(callback, "Download failed (HTTP " + response.code() + ")");
                    return;
                }
                boolean append = response.code() == 206 && existingBytes > 0;
                if (!append && partFile.exists()) {
                    partFile.delete();
                    existingBytes = 0L;
                }

                ResponseBody body = response.body();
                if (body == null) {
                    notifyError(callback, "Empty download stream from Hugging Face.");
                    return;
                }

                long contentLength = body.contentLength();
                long totalBytes = contentLength > 0 ? existingBytes + contentLength : -1L;

                try (InputStream is = body.byteStream();
                     OutputStream os = new FileOutputStream(partFile, append)) {
                    byte[] buffer = new byte[64 * 1024];
                    long downloaded = existingBytes;
                    long lastUiPost = 0L;
                    int read;
                    while (!cancelled && (read = is.read(buffer)) != -1) {
                        os.write(buffer, 0, read);
                        downloaded += read;
                        long now = System.currentTimeMillis();
                        if (now - lastUiPost >= 250L) {
                            lastUiPost = now;
                            int pct = totalBytes > 0 ? (int) Math.min(100, (downloaded * 100L) / totalBytes) : 0;
                            long dlSnapshot = downloaded;
                            AppExecutors.getInstance().mainThread().execute(() ->
                                    callback.onProgress(pct, dlSnapshot, totalBytes));
                        }
                    }
                    os.flush();
                }

                if (cancelled) {
                    notifyError(callback, "Download paused/cancelled.");
                    return;
                }

                if (target.exists()) {
                    target.delete();
                }
                if (!partFile.renameTo(target)) {
                    notifyError(callback, "Failed to finalize downloaded model file.");
                    return;
                }

                AppExecutors.getInstance().mainThread().execute(() -> callback.onCompleted(target));
            } catch (Exception e) {
                if (!cancelled) {
                    notifyError(callback, e.getMessage() == null ? "Download failed" : e.getMessage());
                }
            } finally {
                activeDownloadCall = null;
            }
        });
    }

    public void importLocalModel(@NonNull Uri uri, @NonNull DownloadCallback callback) {
        cancelled = false;
        AppExecutors.getInstance().diskIo().execute(() -> {
            ContentResolver resolver = appContext.getContentResolver();
            String fileName = queryName(resolver, uri);
            if (fileName.toLowerCase(Locale.US).endsWith(".gguf")) {
                notifyError(callback, "GGUF files cannot be loaded by LiteRT-LM. Please select a .litertlm Gemma 4 E4B-it bundle.");
                return;
            }
            if (!fileName.toLowerCase(Locale.US).endsWith(".litertlm")) {
                notifyError(callback, "Invalid format (" + fileName + "). LiteRT-LM requires a .litertlm artifact.");
                return;
            }

            File target = getModelFile();
            File temp = new File(getModelsDirectory(), PreferencesManager.OFFLINE_MODEL_FILENAME + ".import");
            try (InputStream is = resolver.openInputStream(uri);
                 OutputStream os = new FileOutputStream(temp)) {
                if (is == null) {
                    notifyError(callback, "Unable to open selected .litertlm file.");
                    return;
                }
                byte[] buffer = new byte[64 * 1024];
                long copied = 0L;
                long lastUiPost = 0L;
                int read;
                while (!cancelled && (read = is.read(buffer)) != -1) {
                    os.write(buffer, 0, read);
                    copied += read;
                    long now = System.currentTimeMillis();
                    if (now - lastUiPost >= 250L) {
                        lastUiPost = now;
                        long snap = copied;
                        AppExecutors.getInstance().mainThread().execute(() -> callback.onProgress(50, snap, -1L));
                    }
                }
                os.flush();

                if (cancelled) {
                    temp.delete();
                    notifyError(callback, "Import cancelled.");
                    return;
                }
                if (target.exists()) {
                    target.delete();
                }
                if (!temp.renameTo(target)) {
                    notifyError(callback, "Failed to save imported .litertlm file.");
                    return;
                }
                AppExecutors.getInstance().mainThread().execute(() -> callback.onCompleted(target));
            } catch (Exception e) {
                if (temp.exists()) {
                    temp.delete();
                }
                notifyError(callback, "Import failed: " + e.getMessage());
            }
        });
    }

    private void notifyError(DownloadCallback callback, String msg) {
        AppExecutors.getInstance().mainThread().execute(() -> callback.onError(msg));
    }

    private String queryName(ContentResolver resolver, Uri uri) {
        String name = "";
        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    name = cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        }
        return name == null ? "" : name;
    }
}
