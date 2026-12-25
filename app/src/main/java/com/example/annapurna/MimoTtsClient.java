// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Synthesizes speech through Xiaomi MiMo TTS (OpenAI-compatible chat completions
 * with an audio output object). Returns a playable WAV file in the app cache.
 */
public final class MimoTtsClient {

    public interface Callback {
        void onSuccess(File audioFile);
        void onError(String message);
    }

    private MimoTtsClient() {
    }

    public static boolean isAvailable(Context context) {
        return MimoTtsConfig.isEnabled(context) && MimoTtsConfig.isConfigured(context);
    }

    public static void synthesize(Context context, String text, Callback callback) {
        Context appContext = context.getApplicationContext();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        if (!MimoTtsConfig.isConfigured(appContext)) {
            mainHandler.post(() -> callback.onError(
                    appContext.getString(R.string.mimo_tts_error_not_configured)));
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            mainHandler.post(() -> callback.onError(
                    appContext.getString(R.string.toast_no_instructions_tts)));
            return;
        }
        ((AnnapurnaApp) appContext).getDiskIOExecutor().execute(() -> {
            try {
                File audio = requestSpeech(appContext, text.trim());
                mainHandler.post(() -> callback.onSuccess(audio));
            } catch (Exception e) {
                String message = e.getMessage() != null ? e.getMessage()
                        : e.getClass().getSimpleName();
                mainHandler.post(() -> callback.onError(message));
            }
        });
    }

    static JSONObject buildPayload(String voice, String text) throws Exception {
        return new JSONObject()
                .put("model", MimoTtsConfig.DEFAULT_MODEL)
                .put("messages", new JSONArray()
                        .put(new JSONObject().put("role", "user")
                                .put("content", "Read these cooking instructions clearly and naturally."))
                        .put(new JSONObject().put("role", "assistant").put("content", text)))
                .put("audio", new JSONObject()
                        .put("format", "wav")
                        .put("voice", voice));
    }

    private static File requestSpeech(Context context, String text) throws Exception {
        JSONObject payload = buildPayload(MimoTtsConfig.getVoice(context), text);
        JSONObject response = AiAgentClient.postChatCompletions(
                MimoTtsConfig.asAiConfig(context), payload);
        JSONArray choices = response.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IOException("Empty MiMo TTS response");
        }
        JSONObject audio = choices.getJSONObject(0).optJSONObject("message").optJSONObject("audio");
        String base64 = audio == null ? "" : audio.optString("data", "");
        if (base64.isEmpty()) {
            throw new IOException("MiMo TTS returned no audio data");
        }
        byte[] bytes;
        try {
            bytes = Base64.decode(base64, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid MiMo TTS audio data");
        }
        File dir = new File(context.getCacheDir(), "mimo_tts");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create audio cache directory");
        }
        File file = new File(dir, "step_" + System.currentTimeMillis() + ".wav");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
        File[] oldFiles = dir.listFiles();
        if (oldFiles != null) {
            for (File old : oldFiles) {
                if (!old.equals(file)) old.delete();
            }
        }
        return file;
    }
}
