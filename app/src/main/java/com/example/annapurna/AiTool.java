// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * A single callable capability exposed to the AI agent via OpenAI-style function calling.
 */
public interface AiTool {

    String getName();

    String getDescription();

    /** JSON Schema object describing the tool's {@code parameters}. */
    JSONObject getParametersSchema() throws JSONException;

    /** Executes the tool on a background thread and returns a JSON object result. */
    JSONObject execute(Context context, JSONObject args) throws Exception;
}
