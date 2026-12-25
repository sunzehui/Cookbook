// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Configuration for the on-device AI agent's OpenAI-compatible chat completions backend.
 * The API key is kept in private app storage and never logged.
 */
public final class AiAgentConfig {

    private static final String PREFS_NAME = "ai_agent_config";
    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_MODEL = "model";

    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com/v1";
    public static final String DEFAULT_MODEL = "deepseek-chat";
    private static final int MAX_URL_LENGTH = 512;
    private static final int MAX_KEY_LENGTH = 512;
    private static final int MAX_MODEL_LENGTH = 128;

    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public AiAgentConfig(String baseUrl, String apiKey, String model) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public boolean isConfigured() {
        return isValidBaseUrl(baseUrl) && !apiKey.isEmpty() && !model.isEmpty();
    }

    public String chatCompletionsUrl() {
        String trimmed = baseUrl.replaceAll("/+$", "");
        return trimmed + "/chat/completions";
    }

    public static boolean isValidBaseUrl(String url) {
        if (url == null) return false;
        String trimmed = url.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_URL_LENGTH) return false;
        if (trimmed.matches(".*\\s.*")) return false;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    public static AiAgentConfig load(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return new AiAgentConfig(
                prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL),
                prefs.getString(KEY_API_KEY, ""),
                prefs.getString(KEY_MODEL, DEFAULT_MODEL)
        );
    }

    public static void save(Context context, String baseUrl, String apiKey, String model) {
        SharedPreferences.Editor editor = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
        editor.putString(KEY_BASE_URL, safeTrim(baseUrl, MAX_URL_LENGTH, DEFAULT_BASE_URL));
        editor.putString(KEY_API_KEY, safeTrim(apiKey, MAX_KEY_LENGTH, ""));
        editor.putString(KEY_MODEL, safeTrim(model, MAX_MODEL_LENGTH, DEFAULT_MODEL));
        editor.apply();
    }

    private static String safeTrim(String value, int maxLength, String fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return fallback;
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
