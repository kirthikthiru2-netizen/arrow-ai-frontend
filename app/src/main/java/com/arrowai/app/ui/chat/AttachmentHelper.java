package com.arrowai.app.ui.chat;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.webkit.MimeTypeMap;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Extracts display names, text payloads, and normalized JPEG image attachments from SAF URIs.
 */
public final class AttachmentHelper {

    private static final int MAX_TEXT_CHARS = 32_000;
    private static final int MAX_IMAGE_DIMENSION = 1024;
    private static final int MIN_IMAGE_DIMENSION = 32;
    private static final int MAX_JPEG_BYTES = 750 * 1024;

    private AttachmentHelper() {
    }

    public static final class AttachmentData {
        public final String displayName;
        public final String extractedText;
        public final String mimeType;
        @Nullable
        public final String imagePath;
        public final boolean isImage;

        public AttachmentData(String displayName, String extractedText, String mimeType) {
            this(displayName, extractedText, mimeType, null, false);
        }

        public AttachmentData(
                String displayName,
                String extractedText,
                String mimeType,
                @Nullable String imagePath,
                boolean isImage
        ) {
            this.displayName = displayName;
            this.extractedText = extractedText;
            this.mimeType = mimeType;
            this.imagePath = imagePath;
            this.isImage = isImage;
        }
    }

    @Nullable
    public static AttachmentData readFromUri(@NonNull Context context, @NonNull Uri uri) {
        ContentResolver resolver = context.getContentResolver();
        String name = queryDisplayName(resolver, uri);
        String mime = resolver.getType(uri);
        String lowerName = name.toLowerCase();
        if (mime == null || "application/octet-stream".equals(mime)) {
            int dot = lowerName.lastIndexOf('.');
            if (dot >= 0 && dot < lowerName.length() - 1) {
                String ext = lowerName.substring(dot + 1);
                String guessed = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (guessed != null && !guessed.isEmpty()) {
                    mime = guessed;
                }
            }
        }
        if (mime == null) {
            mime = "application/octet-stream";
        }

        boolean imageAttachment = mime.startsWith("image/")
                || lowerName.endsWith(".jpg")
                || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png")
                || lowerName.endsWith(".webp")
                || lowerName.endsWith(".bmp");

        if (imageAttachment) {
            return processImageAttachment(context, resolver, uri, name, mime);
        }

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

    private static AttachmentData processImageAttachment(
            Context context,
            ContentResolver resolver,
            Uri uri,
            String name,
            String mime
    ) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) {
                    return new AttachmentData(name, "[Unable to open image]", mime);
                }
                BitmapFactory.decodeStream(is, null, bounds);
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return new AttachmentData(name, "[Unrecognized image format: " + name + "]", mime);
            }

            int sampleSize = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sampleSize > MAX_IMAGE_DIMENSION * 2) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            Bitmap decoded;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) {
                    return new AttachmentData(name, "[Unable to decode image]", mime);
                }
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
            }
            if (decoded == null) {
                return new AttachmentData(name, "[Unable to decode image: " + name + "]", mime);
            }

            Bitmap normalized = normalizeBitmapDimensions(decoded);
            if (normalized != decoded) {
                decoded.recycle();
            }

            int outWidth = normalized.getWidth();
            int outHeight = normalized.getHeight();
            byte[] jpegBytes;
            try {
                jpegBytes = compressJpegBounded(normalized);
            } finally {
                normalized.recycle();
            }

            File dir = new File(context.getFilesDir(), "attachments");
            if (!dir.exists() && !dir.mkdirs()) {
                return new AttachmentData(name, "[Unable to allocate attachment cache]", mime);
            }
            File outFile = new File(dir, "img_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6) + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(jpegBytes);
            }

            return new AttachmentData(
                    name,
                    "[Image: " + name + " (" + outWidth + "x" + outHeight + ")]",
                    "image/jpeg",
                    outFile.getAbsolutePath(),
                    true
            );
        } catch (Exception e) {
            return new AttachmentData(name, "[Unable to read image: " + e.getMessage() + "]", mime);
        }
    }

    private static Bitmap normalizeBitmapDimensions(Bitmap source) {
        int w = source.getWidth();
        int h = source.getHeight();
        float scale = 1.0f;
        int longest = Math.max(w, h);
        int shortest = Math.min(w, h);
        if (longest > MAX_IMAGE_DIMENSION) {
            scale = (float) MAX_IMAGE_DIMENSION / longest;
        } else if (shortest < MIN_IMAGE_DIMENSION && shortest > 0) {
            scale = (float) MIN_IMAGE_DIMENSION / shortest;
        }
        if (Math.abs(scale - 1.0f) < 0.01f) {
            return source;
        }
        int targetW = Math.max(MIN_IMAGE_DIMENSION, Math.round(w * scale));
        int targetH = Math.max(MIN_IMAGE_DIMENSION, Math.round(h * scale));
        return Bitmap.createScaledBitmap(source, targetW, targetH, true);
    }

    private static byte[] compressJpegBounded(Bitmap bitmap) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int quality = 85;
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        while (baos.size() > MAX_JPEG_BYTES && quality > 45) {
            baos.reset();
            quality -= 15;
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        }
        return baos.toByteArray();
    }

    @Nullable
    public static byte[] readImageBytes(@Nullable String imagePath) {
        if (!isImagePath(imagePath)) {
            return null;
        }
        File file = new File(imagePath);
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    public static String encodeImageAsDataUrl(@Nullable String imagePath) {
        byte[] bytes = readImageBytes(imagePath);
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    @Nullable
    public static Bitmap decodeThumbnail(@Nullable String imagePath, int maxDim) {
        if (!isImagePath(imagePath)) {
            return null;
        }
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(imagePath, opts);
            int sample = 1;
            int longest = Math.max(opts.outWidth, opts.outHeight);
            while (longest / sample > maxDim * 2) {
                sample *= 2;
            }
            BitmapFactory.Options realOpts = new BitmapFactory.Options();
            realOpts.inSampleSize = sample;
            return BitmapFactory.decodeFile(imagePath, realOpts);
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isImagePath(@Nullable String path) {
        return path != null && !path.trim().isEmpty() && new File(path).exists();
    }

    private static String queryDisplayName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String found = cursor.getString(idx);
                    if (found != null && !found.trim().isEmpty()) {
                        return found.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        String fallback = uri.getLastPathSegment();
        return (fallback != null && !fallback.trim().isEmpty()) ? fallback.trim() : "attachment";
    }
}
