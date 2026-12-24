// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class AiAgentTest {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("ai_agent_config", Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void configValidatesAndPersists() {
        AiAgentConfig defaults = AiAgentConfig.load(context);
        assertEquals(AiAgentConfig.DEFAULT_BASE_URL, defaults.getBaseUrl());
        assertEquals(AiAgentConfig.DEFAULT_MODEL, defaults.getModel());
        assertFalse(defaults.isConfigured());

        assertFalse(AiAgentConfig.isValidBaseUrl("ftp://example.com"));
        assertFalse(AiAgentConfig.isValidBaseUrl("https://api.example.com/v1 With Space"));
        assertTrue(AiAgentConfig.isValidBaseUrl("https://api.example.com/v1"));

        AiAgentConfig.save(context, "https://api.example.com/v1/", "sk-test", "gpt-4o-mini");
        AiAgentConfig loaded = AiAgentConfig.load(context);
        assertTrue(loaded.isConfigured());
        assertEquals("https://api.example.com/v1/chat/completions", loaded.chatCompletionsUrl());
        assertEquals("sk-test", loaded.getApiKey());
    }

    @Test
    public void registryExposesThreeToolsAndDispatchesFormat() throws Exception {
        AiToolRegistry registry = AiToolRegistry.forRecipeGeneration();
        JSONArray definitions = registry.getToolDefinitions();
        assertEquals(3, definitions.length());
        assertEquals(AiRecipeTools.TOOL_GET_FORMAT,
                definitions.getJSONObject(0).getJSONObject("function").getString("name"));

        JSONObject result = registry.dispatch(context, AiRecipeTools.TOOL_GET_FORMAT, new JSONObject());
        assertEquals(BackupHelper.BACKUP_VERSION, result.getInt("backupVersion"));
        assertTrue(result.getJSONArray("categories").length() >= 7);
        assertTrue(result.getJSONArray("fields").toString().contains("ingredients"));

        JSONObject unknown = registry.dispatch(context, "nonexistent_tool", new JSONObject());
        assertEquals("error", unknown.getString("status"));
    }

    @Test
    public void generateToolProducesAppBackupFormat() throws Exception {
        JSONObject args = new JSONObject()
                .put("name", "Masala Dal")
                .put("description", "Comforting lentil curry")
                .put("category", "main course")
                .put("difficulty", "easy")
                .put("ingredients", "1 cup Red Lentils\n- 2 tbsp Ghee\n3 cups Water")
                .put("instructions", "Rinse lentils.\nSimmer with ghee and water.")
                .put("calories", "320 kcal")
                .put("protein", "18g")
                .put("servings", 4)
                .put("labels", new JSONArray(Arrays.asList("Weeknight", "weeknight", "Comfort")));

        JSONObject response = AiToolRegistry.forRecipeGeneration()
                .dispatch(context, AiRecipeTools.TOOL_GENERATE_RECIPE, args);
        assertEquals(BackupHelper.BACKUP_VERSION, response.getInt("version"));
        JSONObject recipe = response.getJSONArray("recipes").getJSONObject(0);

        assertEquals("Masala Dal", recipe.getString("name"));
        assertEquals(RecipeFilterHelper.CATEGORY_MAIN_COURSE, recipe.getString("category"));
        assertEquals("Easy", recipe.getString("difficulty"));
        assertEquals("1 cup Red Lentils\n2 tbsp Ghee\n3 cups Water", recipe.getString("ingredients"));
        assertEquals("Rinse lentils.\nSimmer with ghee and water.", recipe.getString("instructions"));
        assertEquals("320kcal", recipe.getString("calories"));
        assertEquals("18g", recipe.getString("protein"));
        assertEquals(4, recipe.getInt("servings"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL, recipe.getString("videoSource"));
        assertEquals("", recipe.getString("videoPath"));
        assertEquals(2, recipe.getJSONArray("labels").length());

        // The generated envelope must round-trip through the app's own backup parser.
        BackupHelper.BackupBundle bundle =
                BackupHelper.parseBackupBundleFromJsonString(response.toString());
        assertEquals(1, bundle.recipes.size());
        assertEquals("Masala Dal", bundle.recipes.get(0).getName());
        assertEquals("1 cup Red Lentils\n2 tbsp Ghee\n3 cups Water",
                bundle.recipes.get(0).getIngredients());
        assertEquals(RecipeFilterHelper.CATEGORY_MAIN_COURSE, bundle.recipes.get(0).getCategory());
    }

    @Test
    public void generateToolRejectsIncompleteRecipe() throws Exception {
        JSONObject args = new JSONObject().put("name", "No Ingredients");
        JSONObject response = AiToolRegistry.forRecipeGeneration()
                .dispatch(context, AiRecipeTools.TOOL_GENERATE_RECIPE, args);
        assertEquals("error", response.getString("status"));
        assertTrue(response.getString("error").contains("Ingredients"));
    }

    @Test
    public void requestPayloadIncludesToolsAndModel() throws Exception {
        AiAgentConfig config = new AiAgentConfig("https://api.example.com/v1", "sk-test", "test-model");
        AiToolRegistry registry = AiToolRegistry.forRecipeGeneration();
        JSONObject payload = AiAgentClient.buildRequestPayload(config,
                Collections.singletonList(new JSONObject().put("role", "user").put("content", "Paneer")),
                registry.getToolDefinitions());
        assertEquals("test-model", payload.getString("model"));
        assertEquals(1, payload.getJSONArray("messages").length());
        assertEquals("auto", payload.getString("tool_choice"));
        assertEquals(3, payload.getJSONArray("tools").length());
    }

    @Test
    public void normalizationHelpersCoerceValues() {
        assertEquals("Main Course", AiRecipeTools.normalizeChoice("main course",
                AiRecipeTools.allowedCategories(), "Breakfast"));
        assertEquals("Breakfast", AiRecipeTools.normalizeChoice("unknown",
                AiRecipeTools.allowedCategories(), "Breakfast"));
        assertEquals("2 cups Rice\n1 tsp Salt", AiRecipeTools.normalizeLines("• 2 cups Rice; * 1 tsp Salt", 10));
        assertEquals("450kcal", AiRecipeTools.sanitizeNutrition("450 kcal"));
        assertEquals("", AiRecipeTools.sanitizeNutrition("about 450"));
    }
}
