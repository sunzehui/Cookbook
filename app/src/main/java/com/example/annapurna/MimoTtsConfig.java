// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Configuration for Xiaomi MiMo TTS used as an optional read-aloud engine.
 * The API key stays in private app storage and is never logged.
 */
public final class MimoTtsConfig {

    private static final String PREFS_NAME = "mimo_tts_config";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_VOICE = "voice";

    public static final String BASE_URL = "https://api.xiaomimimo.com/v1";
    public static final String DEFAULT_MODEL = "mimo-v2.5-tts";
    public static final String DEFAULT_VOICE = "mimo_default";

    private MimoTtsConfig() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    public static String getApiKey(Context context) {
        String value = prefs(context).getString(KEY_API_KEY, "");
        return value == null ? "" : value.trim();
    }

    public static String getVoice(Context context) {
        String value = prefs(context).getString(KEY_VOICE, DEFAULT_VOICE);
        return value == null || value.trim().isEmpty() ? DEFAULT_VOICE : value.trim();
    }

    public static boolean isConfigured(Context context) {
        return !getApiKey(context).isEmpty();
    }

    public static AiAgentConfig asAiConfig(Context context) {
        return new AiAgentConfig(BASE_URL, getApiKey(context), DEFAULT_MODEL);
    }

    public static void save(Context context, boolean enabled, String apiKey, String voice) {
        prefs(context).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putString(KEY_API_KEY, apiKey == null ? "" : apiKey.trim())
                .putString(KEY_VOICE, voice == null || voice.trim().isEmpty()
                        ? DEFAULT_VOICE : voice.trim())
                .apply();
    }
}
