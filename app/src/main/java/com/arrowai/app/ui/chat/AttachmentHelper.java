package com.arrowai.app.ui.chat;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Extracts display names and safe text payloads from Storage Access Framework (SAF) document URIs.
 */
public final class AttachmentHelper {

    private static final int MAX_TEXT_CHARS = 32_000;

    private AttachmentHelper() {
    }

    public static final class AttachmentData {
        public final String displayName;
        public final String extractedText;
        public final String mimeType;

        public AttachmentData(String displayName, String extractedText, String mimeType) {
            this.displayName = displayName;
            this.extractedText = extractedText;
            this.mimeType = mimeType;
        }
    }

    @Nullable
    public static AttachmentData readFromUri(@NonNull Context context, @NonNull Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        String name = queryDisplayName(resolver, uri);
        String mime = resolver.getType(uri);
        if (mime == null) {
            mime = "application/octet-stream";
        }

        String lowerName = name.toLowerCase();
        boolean readableText = mime.startsWith("text/")
                || mime.contains("json")
                || mime.contains("xml")
                || mime.contains("javascript")
                || lowerName.endsWith(".txt")
                || lowerName.endsWith(".md")
                || lowerName.endsWith(".json")
                || lowerName.endsWith(".csv")
                || lowerName.endsWith(".java")
                || lowerName.endsWith(".py")
                || lowerName.endsWith(".js")
                || lowerName.endsWith(".ts")
                || lowerName.endsWith(".xml")
                || lowerName.endsWith(".html")
                || lowerName.endsWith(".log")
                || lowerName.endsWith(".gradle");

        if (!readableText) {
            return new AttachmentData(
                    name,
                    "[Attached file: " + name + " (" + mime + ")]",
                    mime
            );
        }

        StringBuilder sb = new StringBuilder();
        try (InputStream is = resolver.openInputStream(uri);
             BufferedReader reader = is == null ? null : new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            if (reader != null) {
                char[] buf = new char[2048];
                int read;
                while ((read = reader.read(buf)) != -1) {
                    int remaining = MAX_TEXT_CHARS - sb.length();
                    if (remaining <= 0) {
                        sb.append("\n... [truncated]");
                        break;
                    }
                    sb.append(buf, 0, Math.min(read, remaining));
                }
            }
        } catch (Exception e) {
            return new AttachmentData(name, "[Unable to read attachment: " + e.getMessage() + "]", mime);
        }

        return new AttachmentData(name, sb.toString(), mime);
    }

    private static String queryDisplayName(ContentResolver resolver, Uri uri) {
        String name = "attachment";
        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String found = cursor.getString(idx);
                    if (found != null && !found.trim().isEmpty()) {
                        name = found;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return name;
    }
}
