// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal OpenAI-compatible tool-calling agent loop. Runs network and tool calls
 * off the main thread and dispatches results back through a main-thread callback.
 */
public final class AiAgentClient {

    private static final int MAX_ROUNDS = 5;
    private static final int MAX_DESCRIPTION_LENGTH = 4000;
    private static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;

    public static final class Result {
        public final String message;
        public final int importedCount;
        public final int toolCalls;

        Result(String message, int importedCount, int toolCalls) {
            this.message = message;
            this.importedCount = importedCount;
            this.toolCalls = toolCalls;
        }
    }

    public interface Callback {
        void onSuccess(Result result);
        void onError(String message);
    }

    private AiAgentClient() {
    }

    public static void run(Context context, AiAgentConfig config, String description, Callback callback) {
        Context appContext = context.getApplicationContext();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        if (!config.isConfigured()) {
            mainHandler.post(() -> callback.onError(appContext.getString(R.string.ai_error_not_configured)));
            return;
        }
        if (description == null || description.trim().isEmpty()) {
            mainHandler.post(() -> callback.onError(appContext.getString(R.string.ai_error_empty_description)));
            return;
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            mainHandler.post(() -> callback.onError(appContext.getString(R.string.ai_error_description_too_long)));
            return;
        }

        ((AnnapurnaApp) appContext).getDiskIOExecutor().execute(() -> {
            try {
                Result result = runAgentLoop(appContext, config, description.trim(),
                        AiToolRegistry.forRecipeGeneration());
                mainHandler.post(() -> callback.onSuccess(result));
            } catch (Exception e) {
                String detail = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                mainHandler.post(() -> callback.onError(detail));
            }
        });
    }

    static Result runAgentLoop(Context context, AiAgentConfig config, String description,
                               AiToolRegistry registry) throws Exception {
        JSONArray tools = registry.getToolDefinitions();
        List<JSONObject> messages = new ArrayList<>();
        messages.add(new JSONObject()
                .put("role", "system")
                .put("content", systemPrompt(context)));
        messages.add(new JSONObject()
                .put("role", "user")
                .put("content", description));

        int toolCallCount = 0;
        int importedCount = 0;
        String finalText = "";

        for (int round = 0; round < MAX_ROUNDS; round++) {
            JSONObject response = postChatCompletions(config, buildRequestPayload(config, messages, tools));
            JSONArray choices = response.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new IOException("Empty chat completion response");
            }
            JSONObject message = choices.getJSONObject(0).optJSONObject("message");
            if (message == null) {
                throw new IOException("Missing message in chat completion response");
            }
            messages.add(message);

            JSONArray toolCalls = message.optJSONArray("tool_calls");
            if (toolCalls == null || toolCalls.length() == 0) {
                finalText = message.optString("content", "");
                break;
            }

            for (int i = 0; i < toolCalls.length(); i++) {
                JSONObject call = toolCalls.getJSONObject(i);
                JSONObject function = call.optJSONObject("function");
                if (function == null) continue;
                String name = function.optString("name", "");
                String argumentsJson = function.optString("arguments", "{}");
                JSONObject arguments = new JSONObject(argumentsJson);
                JSONObject toolResult = registry.dispatch(context, name, arguments);
                toolCallCount++;
                if (AiRecipeTools.TOOL_IMPORT_RECIPE.equals(name)
                        && "ok".equals(toolResult.optString("status"))) {
                    importedCount += toolResult.optInt("imported", 0);
                }
                messages.add(new JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", call.optString("id", ""))
                        .put("content", toolResult.toString()));
            }
        }

        if (finalText.isEmpty() && toolCallCount == 0) {
            throw new IOException("Agent did not return a response");
        }
        if (finalText.isEmpty()) {
            finalText = context.getString(R.string.ai_result_imported, importedCount);
        }
        return new Result(finalText, importedCount, toolCallCount);
    }

    /** Single-turn chat completion without tools, used for one-off translations. */
    static String chatText(AiAgentConfig config, String system, String user) throws Exception {
        List<JSONObject> messages = new ArrayList<>();
        messages.add(new JSONObject().put("role", "system").put("content", system));
        messages.add(new JSONObject().put("role", "user").put("content", user));
        JSONObject response = postChatCompletions(config,
                buildRequestPayload(config, messages, null));
        JSONArray choices = response.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IOException("Empty chat completion response");
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) {
            throw new IOException("Missing message in chat completion response");
        }
        return message.optString("content", "");
    }

    /** Builds an OpenAI-compatible /chat/completions request payload. */
    static JSONObject buildRequestPayload(AiAgentConfig config, List<JSONObject> messages,
                                          JSONArray tools) throws JSONException {
        JSONArray messageArray = new JSONArray();
        for (JSONObject message : messages) {
            messageArray.put(message);
        }
        JSONObject payload = new JSONObject()
                .put("model", config.getModel())
                .put("messages", messageArray)
                .put("temperature", 0.3);
        if (tools != null && tools.length() > 0) {
            payload.put("tools", tools).put("tool_choice", "auto");
        }
        return payload;
    }

    static JSONObject postChatCompletions(AiAgentConfig config, JSONObject payload) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(config.chatCompletionsUrl()).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Authorization", "Bearer " + config.getApiKey());
        try {
            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            connection.getOutputStream().write(body);
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String response = stream == null ? "" : readBounded(stream);
            if (status < 200 || status >= 300) {
                throw new IOException("AI API returned HTTP " + status + ": "
                        + response.substring(0, Math.min(response.length(), 300)));
            }
            return new JSONObject(response);
        } finally {
            connection.disconnect();
        }
    }

    private static String readBounded(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = stream.read(buffer)) != -1) {
            total += read;
            if (total > MAX_RESPONSE_BYTES) {
                throw new IOException("AI API response exceeded size limit");
            }
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String systemPrompt(Context context) {
        return "You are the recipe assistant for 饭总裁, an offline-first cookbook app. "
                + "Turn the user's recipe description into complete, culturally appropriate recipe data. "
                + "Use the available tools in order: call get_recipe_format first, then generate_recipe "
                + "with all required fields, then import_recipe with the generated recipes array. "
                + "Always choose a valid category and difficulty from get_recipe_format, write ingredients "
                + "as one quantity-per-line (e.g. '2 cups Rice'), instructions as one step per line, "
                + "and leave videoPath, thumbnailUrl and videoSource empty. "
                + "Never invent external URLs. Write names, tips and steps in the same language as the "
                + "user's description. Reply briefly with a confirmation after importing.";
    }
}
