package com.arrowai.app.data.remote;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.arrowai.app.data.remote.dto.ChatCompletionRequest;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSource;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * OkHttp + Retrofit client communicating with the ARROW AI secure Groq proxy and parsing SSE streams.
 */
public class GroqStreamClient {

    public interface StreamListener {
        void onToken(String deltaText);
        void onComplete();
        void onError(int statusCode, String message);
    }

    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient okHttpClient;
    private final Gson gson = new Gson();
    private volatile Call activeCall;

    public GroqStreamClient() {
        this.okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    public ProxyApiService createProxyService(@NonNull String baseUrl) {
        return createProxyService(baseUrl, null);
    }

    public ProxyApiService createProxyService(@NonNull String baseUrl, @Nullable String authToken) {
        String normalized = normalizeBaseUrl(baseUrl);
        OkHttpClient client = clientWithAuth(authToken);
        return new Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(ProxyApiService.class);
    }

    public void streamCompletion(
            @NonNull String baseUrl,
            @NonNull ChatCompletionRequest requestPayload,
            @NonNull StreamListener listener
    ) {
        streamCompletion(baseUrl, null, requestPayload, listener);
    }

    public void streamCompletion(
            @NonNull String baseUrl,
            @Nullable String authToken,
            @NonNull ChatCompletionRequest requestPayload,
            @NonNull StreamListener listener
    ) {
        String url = normalizeBaseUrl(baseUrl) + "api/v1/chat/completions";
        String bodyJson = gson.toJson(requestPayload);

        Request.Builder requestBuilder = new Request.Builder()
                .url(url)
                .post(RequestBody.create(bodyJson, JSON_MEDIA))
                .header("Accept", "text/event-stream");
        String cleanToken = authToken == null ? "" : authToken.trim();
        if (!cleanToken.isEmpty()) {
            requestBuilder.header("Authorization", "Bearer " + cleanToken);
            requestBuilder.header("x-arrow-key", cleanToken);
        }

        Call call = okHttpClient.newCall(requestBuilder.build());
        this.activeCall = call;

        try (Response response = call.execute()) {
            if (!response.isSuccessful()) {
                String errorText = extractErrorMessage(response.body(), response.code());
                listener.onError(response.code(), errorText);
                return;
            }

            ResponseBody body = response.body();
            if (body == null) {
                listener.onError(502, "Empty response body from Groq proxy.");
                return;
            }

            BufferedSource source = body.source();
            while (!call.isCanceled() && !source.exhausted()) {
                String line = source.readUtf8Line();
                if (line == null) {
                    break;
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty() || !trimmed.startsWith("data:")) {
                    continue;
                }
                String data = trimmed.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                parseSseJsonChunk(data, listener);
            }

            if (!call.isCanceled()) {
                listener.onComplete();
            }
        } catch (IOException e) {
            if (!call.isCanceled()) {
                listener.onError(-1, e.getMessage() == null ? "Network failure reaching Groq proxy" : e.getMessage());
            }
        } finally {
            if (this.activeCall == call) {
                this.activeCall = null;
            }
        }
    }

    public void cancelActiveStream() {
        Call call = this.activeCall;
        if (call != null && !call.isCanceled()) {
            call.cancel();
        }
    }

    private void parseSseJsonChunk(String json, StreamListener listener) {
        try {
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has("error") && obj.get("error").isJsonObject()) {
                JsonObject err = obj.getAsJsonObject("error");
                String msg = err.has("message") ? err.get("message").getAsString() : "Stream error";
                listener.onError(502, msg);
                return;
            }
            if (!obj.has("choices") || !obj.get("choices").isJsonArray()) {
                return;
            }
            JsonArray choices = obj.getAsJsonArray("choices");
            if (choices.isEmpty()) {
                return;
            }
            JsonObject first = choices.get(0).getAsJsonObject();
            if (first.has("delta") && first.get("delta").isJsonObject()) {
                JsonObject delta = first.getAsJsonObject("delta");
                JsonElement contentEl = delta.get("content");
                if (contentEl != null && !contentEl.isJsonNull()) {
                    listener.onToken(contentEl.getAsString());
                }
            } else if (first.has("message") && first.get("message").isJsonObject()) {
                JsonObject msgObj = first.getAsJsonObject("message");
                JsonElement contentEl = msgObj.get("content");
                if (contentEl != null && !contentEl.isJsonNull()) {
                    listener.onToken(contentEl.getAsString());
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String extractErrorMessage(ResponseBody errorBody, int statusCode) {
        String fallback = "Proxy returned HTTP " + statusCode;
        if (errorBody == null) {
            return fallback;
        }
        try {
            String raw = errorBody.string();
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            if (root.has("error") && root.get("error").isJsonObject()) {
                JsonObject err = root.getAsJsonObject("error");
                if (err.has("message")) {
                    return err.get("message").getAsString();
                }
            }
            return raw.isEmpty() ? fallback : raw;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private OkHttpClient clientWithAuth(@Nullable String authToken) {
        String cleanToken = authToken == null ? "" : authToken.trim();
        if (cleanToken.isEmpty()) {
            return okHttpClient;
        }
        return okHttpClient.newBuilder()
                .addInterceptor(chain -> chain.proceed(
                        chain.request().newBuilder()
                                .header("Authorization", "Bearer " + cleanToken)
                                .header("x-arrow-key", cleanToken)
                                .build()))
                .build();
    }

    public static String normalizeBaseUrl(String baseUrl) {
        String clean = (baseUrl == null || baseUrl.trim().isEmpty())
                ? "http://10.0.2.2:3000/"
                : baseUrl.trim();
        return clean.endsWith("/") ? clean : clean + "/";
    }
}
