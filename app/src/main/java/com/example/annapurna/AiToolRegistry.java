// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Registry of tools advertised to the agent and dispatched on tool_call responses. */
public class AiToolRegistry {

    private final Map<String, AiTool> tools = new LinkedHashMap<>();

    public AiToolRegistry register(AiTool tool) {
        tools.put(tool.getName(), tool);
        return this;
    }

    public AiTool get(String name) {
        return tools.get(name);
    }

    public JSONArray getToolDefinitions() throws JSONException {
        JSONArray definitions = new JSONArray();
        for (AiTool tool : tools.values()) {
            JSONObject definition = new JSONObject();
            definition.put("type", "function");
            JSONObject function = new JSONObject();
            function.put("name", tool.getName());
            function.put("description", tool.getDescription());
            function.put("parameters", tool.getParametersSchema());
            definition.put("function", function);
            definitions.put(definition);
        }
        return definitions;
    }

    public JSONObject dispatch(Context context, String name, JSONObject args) throws Exception {
        AiTool tool = tools.get(name);
        if (tool == null) {
            return new JSONObject().put("status", "error")
                    .put("error", "Unknown tool: " + name);
        }
        try {
            return tool.execute(context, args != null ? args : new JSONObject());
        } catch (Exception e) {
            return new JSONObject().put("status", "error")
                    .put("error", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    /** Default toolset for turning a user's description into an imported app recipe. */
    public static AiToolRegistry forRecipeGeneration() {
        return new AiToolRegistry()
                .register(AiRecipeTools.getRecipeFormatTool())
                .register(AiRecipeTools.generateRecipeTool())
                .register(AiRecipeTools.importRecipeTool());
    }
}
