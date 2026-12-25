// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Identifies pantry staples from a photo using the configured OpenAI-compatible
 * vision chat completions endpoint. No image is sent unless the user takes a
 * photo and the AI backend has been configured.
 */
public final class AiVisionClient {

    private static final int MAX_IMAGE_DIMENSION = 1024;
    private static final int JPEG_QUALITY = 75;

    public static final class RecognizedItem {
        public final String name;
        public final String quantity;

        public RecognizedItem(String name, String quantity) {
            this.name = name;
            this.quantity = quantity == null ? "" : quantity.trim();
        }
    }

    private AiVisionClient() {
    }

    /** Downscales the photo, base64-encodes it, and asks the LLM for pantry items. */
    public static List<RecognizedItem> recognizePhoto(AiAgentConfig config, File photo)
            throws Exception {
        String base64 = encodeJpegBase64(photo);
        JSONObject imagePart = new JSONObject()
                .put("type", "image_url")
                .put("image_url", new JSONObject()
                        .put("url", "data:image/jpeg;base64," + base64));
        JSONObject userMessage = new JSONObject()
                .put("role", "user")
                .put("content", new JSONArray()
                        .put(new JSONObject().put("type", "text")
                                .put("text", "List the food and pantry items visible in this photo."))
                        .put(imagePart));
        JSONObject systemMessage = new JSONObject()
                .put("role", "system")
                .put("content", "You identify food ingredients in photos for a pantry app. "
                        + "Reply ONLY with a JSON array of objects with keys \"name\" and optional "
                        + "\"quantity\" (e.g. [{\"name\":\"Milk\",\"quantity\":\"1 L\"}]). "
                        + "Use common short ingredient names, no explanations, no markdown.");
        JSONObject payload = new JSONObject()
                .put("model", config.getModel())
                .put("messages", new JSONArray().put(systemMessage).put(userMessage))
                .put("temperature", 0.1);
        JSONObject response = AiAgentClient.postChatCompletions(config, payload);
        JSONArray choices = response.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IOException("Empty vision response");
        }
        String content = choices.getJSONObject(0).optJSONObject("message").optString("content", "");
        return parseRecognition(content);
    }

    /** Parses a JSON array of items, falling back to bullet/newline-separated names. */
    public static List<RecognizedItem> parseRecognition(String content) {
        List<RecognizedItem> result = new ArrayList<>();
        if (content == null) return result;
        String text = content.trim()
                .replaceAll("^```(?:json)?\\s*", "")
                .replaceAll("\\s*```$", "")
                .trim();
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start >= 0 && end > start) {
            try {
                JSONArray array = new JSONArray(text.substring(start, end + 1));
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    String name = obj != null ? obj.optString("name", "") : array.optString(i, "");
                    String quantity = obj != null ? obj.optString("quantity", "") : "";
                    addItem(result, name, quantity);
                }
                if (!result.isEmpty()) return result;
            } catch (JSONException ignored) {
                // Fall through to line parsing.
            }
        }
        for (String line : text.split("\n")) {
            String clean = line.trim().replaceFirst("^(?:[•\\-\\*]\\s*|\\d+[.)]\\s*)", "").trim();
            int dash = clean.indexOf(" - ");
            if (dash > 0) {
                addItem(result, clean.substring(0, dash), clean.substring(dash + 3));
            } else {
                addItem(result, clean, "");
            }
        }
        return result;
    }

    private static void addItem(List<RecognizedItem> result, String name, String quantity) {
        if (name == null) return;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return;
        for (RecognizedItem existing : result) {
            if (existing.name.equalsIgnoreCase(trimmed)) return;
        }
        result.add(new RecognizedItem(trimmed, quantity));
    }

    /** Scales down a camera photo and returns its JPEG bytes as base64. */
    public static String encodeJpegBase64(File photo) throws IOException {
        if (photo == null || !photo.isFile()) {
            throw new IOException("Photo file not found");
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(photo.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Could not read photo dimensions");
        }
        int sampleSize = 1;
        while (bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION
                || bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        Bitmap bitmap = BitmapFactory.decodeFile(photo.getAbsolutePath(), options);
        if (bitmap == null) {
            throw new IOException("Could not decode photo");
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                throw new IOException("Could not encode photo");
            }
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } finally {
            bitmap.recycle();
        }
    }
}
