// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * AI tools that produce recipes in the exact schema used by {@link BackupHelper}
 * and import them through the app's own deduplication and Room DAO.
 */
public final class AiRecipeTools {

    public static final String TOOL_GET_FORMAT = "get_recipe_format";
    public static final String TOOL_GENERATE_RECIPE = "generate_recipe";
    public static final String TOOL_IMPORT_RECIPE = "import_recipe";

    private static final int MAX_TEXT_LENGTH = 8000;
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_INGREDIENT_LINES = 80;
    private static final int MAX_INSTRUCTION_LINES = 80;

    private static final String[] CATEGORIES = {
            RecipeFilterHelper.CATEGORY_MAIN_COURSE,
            RecipeFilterHelper.CATEGORY_BREAKFAST,
            RecipeFilterHelper.CATEGORY_SNACKS,
            RecipeFilterHelper.CATEGORY_SWEETS,
            RecipeFilterHelper.CATEGORY_BEVERAGES,
            RecipeFilterHelper.CATEGORY_SIDE_DISH,
            "General"
    };
    private static final String[] DIFFICULTIES = {"Easy", "Medium", "Hard"};

    private AiRecipeTools() {
    }

    static String[] allowedCategories() {
        return CATEGORIES.clone();
    }

    static String[] allowedDifficulties() {
        return DIFFICULTIES.clone();
    }

    public static AiTool getRecipeFormatTool() {
        return new AiTool() {
            @Override
            public String getName() {
                return TOOL_GET_FORMAT;
            }

            @Override
            public String getDescription() {
                return "Returns the Annapurna recipe JSON schema, allowed categories, difficulty values, "
                        + "and ingredient/instruction formatting rules before generating a recipe.";
            }

            @Override
            public JSONObject getParametersSchema() throws JSONException {
                return new JSONObject().put("type", "object").put("properties", new JSONObject());
            }

            @Override
            public JSONObject execute(Context context, JSONObject args) throws JSONException {
                JSONObject result = new JSONObject();
                result.put("backupVersion", BackupHelper.BACKUP_VERSION);
                result.put("categories", new JSONArray(CATEGORIES));
                result.put("difficulties", new JSONArray(DIFFICULTIES));
                result.put("fields", new JSONArray(Arrays.asList(
                        "name", "chef", "category", "secretTip", "occasion", "cookingNotes",
                        "ingredients", "instructions", "calories", "protein", "carbs", "fats",
                        "prepTimeMinutes", "cookTimeMinutes", "difficulty", "servings", "labels"
                )));
                result.put("ingredientsFormat", "One ingredient per line, starting with a quantity and unit, e.g. '2 cups Rice'.");
                result.put("instructionsFormat", "One instruction step per line, in cooking order.");
                result.put("nutritionFormat", "Plain numbers for calories, protein, carbs, fats; times and servings are integers.");
                return result;
            }
        };
    }

    public static AiTool generateRecipeTool() {
        return new AiTool() {
            @Override
            public String getName() {
                return TOOL_GENERATE_RECIPE;
            }

            @Override
            public String getDescription() {
                return "Validates and normalizes a structured recipe into Annapurna's exact backup JSON "
                        + "format (a JSON object with a 'recipes' array). Does not write to the database.";
            }

            @Override
            public JSONObject getParametersSchema() throws JSONException {
                JSONObject properties = new JSONObject();
                properties.put("description", stringProp("The user's recipe description, for context."));
                properties.put("name", stringProp("Recipe title (required)."));
                properties.put("chef", stringProp("Chef or author name; defaults to AI Assistant."));
                properties.put("category", stringProp("One of: " + String.join(", ", CATEGORIES) + "."));
                properties.put("ingredients", stringProp("Ingredients, one per line (required)."));
                properties.put("instructions", stringProp("Step-by-step instructions, one per line (required)."));
                properties.put("secretTip", stringProp("Optional cooking tip."));
                properties.put("occasion", stringProp("Optional occasion."));
                properties.put("cookingNotes", stringProp("Optional notes."));
                properties.put("calories", stringProp("Optional numeric calories."));
                properties.put("protein", stringProp("Optional numeric grams of protein."));
                properties.put("carbs", stringProp("Optional numeric grams of carbs."));
                properties.put("fats", stringProp("Optional numeric grams of fats."));
                properties.put("prepTimeMinutes", intProp("Preparation time in minutes."));
                properties.put("cookTimeMinutes", intProp("Cooking time in minutes."));
                properties.put("difficulty", stringProp("One of: Easy, Medium, Hard."));
                properties.put("servings", intProp("Base number of servings (positive integer)."));
                properties.put("labels", new JSONObject().put("type", "array")
                        .put("items", stringProp("Label name."))
                        .put("description", "Optional recipe labels."));
                return new JSONObject().put("type", "object").put("properties", properties)
                        .put("required", new JSONArray(Arrays.asList("name", "ingredients", "instructions")));
            }

            @Override
            public JSONObject execute(Context context, JSONObject args) throws JSONException {
                JSONObject canonical = canonicalRecipeJson(context, args);
                return wrapInBackupJson(canonical);
            }
        };
    }

    public static AiTool importRecipeTool() {
        return new AiTool() {
            @Override
            public String getName() {
                return TOOL_IMPORT_RECIPE;
            }

            @Override
            public String getDescription() {
                return "Imports one or more Annapurna-format recipe JSON objects into the app's recipe "
                        + "database, deduplicating against existing recipes. Call after generate_recipe.";
            }

            @Override
            public JSONObject getParametersSchema() throws JSONException {
                JSONObject properties = new JSONObject();
                properties.put("recipes", new JSONObject().put("type", "array")
                        .put("items", new JSONObject().put("type", "object"))
                        .put("description", "Array of canonical recipe objects from generate_recipe."));
                return new JSONObject().put("type", "object").put("properties", properties)
                        .put("required", new JSONArray().put("recipes"));
            }

            @Override
            public JSONObject execute(Context context, JSONObject args) throws JSONException {
                JSONArray recipes = args.optJSONArray("recipes");
                if (recipes == null || recipes.length() == 0) {
                    throw new IllegalArgumentException("'recipes' must be a non-empty array");
                }
                JSONArray normalized = new JSONArray();
                for (int i = 0; i < recipes.length(); i++) {
                    JSONObject entry = recipes.getJSONObject(i);
                    normalized.put(canonicalRecipeJson(context, entry));
                }
                return importRecipes(context, wrapInBackupJsonArray(normalized).toString());
            }
        };
    }

    /** Coerces arbitrary tool arguments into the field set serialized by {@link BackupHelper}. */
    public static JSONObject canonicalRecipeJson(Context context, JSONObject args) throws JSONException {
        if (args == null) throw new IllegalArgumentException("Recipe data is required");
        JSONObject source = args.optJSONObject("recipe") != null ? args.getJSONObject("recipe") : args;

        String name = cleanText(source.optString("name", ""), MAX_NAME_LENGTH);
        if (name.isEmpty()) throw new IllegalArgumentException("Recipe name is required");

        String chef = cleanText(source.optString("chef", ""), MAX_NAME_LENGTH);
        if (chef.isEmpty()) chef = context.getString(R.string.ai_default_chef);

        String category = normalizeChoice(source.optString("category", ""), CATEGORIES,
                RecipeFilterHelper.CATEGORY_MAIN_COURSE);
        String difficulty = normalizeChoice(source.optString("difficulty", ""), DIFFICULTIES, "");

        String ingredients = normalizeLines(source.optString("ingredients", ""), MAX_INGREDIENT_LINES);
        if (ingredients.isEmpty()) throw new IllegalArgumentException("Ingredients are required");

        String instructions = normalizeLines(source.optString("instructions", ""), MAX_INSTRUCTION_LINES);
        if (instructions.isEmpty()) throw new IllegalArgumentException("Instructions are required");

        JSONObject recipe = new JSONObject();
        recipe.put("name", name);
        recipe.put("chef", chef);
        recipe.put("category", category);
        recipe.put("secretTip", cleanText(source.optString("secretTip", ""), MAX_TEXT_LENGTH));
        recipe.put("occasion", cleanText(source.optString("occasion", ""), MAX_NAME_LENGTH));
        recipe.put("cookingNotes", cleanText(source.optString("cookingNotes", ""), MAX_TEXT_LENGTH));
        recipe.put("ingredients", ingredients);
        recipe.put("instructions", instructions);
        recipe.put("calories", sanitizeNutrition(source.optString("calories", "")));
        recipe.put("protein", sanitizeNutrition(source.optString("protein", "")));
        recipe.put("carbs", sanitizeNutrition(source.optString("carbs", "")));
        recipe.put("fats", sanitizeNutrition(source.optString("fats", "")));
        recipe.put("prepTimeMinutes", clampInt(source.optInt("prepTimeMinutes", 0), 0, 1440));
        recipe.put("cookTimeMinutes", clampInt(source.optInt("cookTimeMinutes", 0), 0, 1440));
        recipe.put("difficulty", difficulty);
        recipe.put("servings", clampInt(source.optInt("servings", RecipeScalerUtil.DEFAULT_BASE_SERVINGS), 1, 50));
        recipe.put("isFavorite", false);
        recipe.put("videoPath", "");
        recipe.put("videoSource", LinkParserUtil.SOURCE_LOCAL);
        recipe.put("thumbnailUrl", "");
        recipe.put("videoPlaybackPosition", 0L);
        recipe.put("labels", new JSONArray(RecipeLabelUtil.normalizeNames(
                toStringList(source.optJSONArray("labels")))));
        return recipe;
    }

    /** Wraps a canonical recipe object in the app's backup JSON envelope. */
    public static JSONObject wrapInBackupJson(JSONObject recipe) throws JSONException {
        return wrapInBackupJsonArray(new JSONArray().put(recipe))
                .put("version", BackupHelper.BACKUP_VERSION);
    }

    private static JSONObject wrapInBackupJsonArray(JSONArray recipes) throws JSONException {
        return new JSONObject()
                .put("version", BackupHelper.BACKUP_VERSION)
                .put("recipes", recipes)
                .put("mealPlans", new JSONArray())
                .put("groceryItems", new JSONArray())
                .put("pantryItems", new JSONArray())
                .put("labels", new JSONArray());
    }

    /** Parses, deduplicates and inserts recipes using the app's existing backup/DAO logic. */
    public static JSONObject importRecipes(Context context, String backupJson) throws JSONException {
        BackupHelper.BackupBundle bundle = BackupHelper.parseBackupBundleFromJsonString(backupJson);
        if (bundle.recipes.isEmpty()) {
            throw new IllegalArgumentException("No valid recipes found in generated JSON");
        }
        AppDatabase db = AppDatabase.getInstance(context.getApplicationContext());
        List<RecipeEntity> existing = db.recipeDao().getAllRecipesList();
        List<RecipeEntity> unique = BackupHelper.deduplicateNewRecipes(existing, bundle.recipes);
        JSONArray names = new JSONArray();
        for (RecipeEntity recipe : unique) {
            db.recipeDao().insertRecipe(recipe);
            names.put(recipe.getName());
        }
        if (!unique.isEmpty()) {
            TodayMealWidgetProvider.sendRefreshBroadcast(context.getApplicationContext());
        }
        return new JSONObject()
                .put("status", "ok")
                .put("imported", unique.size())
                .put("skipped", bundle.recipes.size() - unique.size())
                .put("names", names);
    }

    static String normalizeChoice(String raw, String[] allowed, String fallback) {
        String trimmed = raw == null ? "" : raw.trim();
        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(trimmed)) return candidate;
        }
        return fallback;
    }

    static String normalizeLines(String raw, int maxLines) {
        if (raw == null) return "";
        List<String> lines = new ArrayList<>();
        for (String part : raw.split("\\r?\\n|;")) {
            String clean = part.trim().replaceFirst("^[•\\-*]+\\s*", "").trim();
            if (!clean.isEmpty()) {
                lines.add(cleanText(clean, 500));
                if (lines.size() >= maxLines) break;
            }
        }
        return String.join("\n", lines);
    }

    static String cleanText(String raw, int maxLength) {
        if (raw == null) return "";
        String trimmed = raw.replace('\r', ' ').replace('\n', ' ').trim();
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    static String sanitizeNutrition(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "^(\\d+(?:\\.\\d+)?)\\s*([a-zA-Z%]{0,4})$").matcher(trimmed);
        if (!m.matches()) return "";
        double value = Double.parseDouble(m.group(1));
        if (!Double.isFinite(value) || value > 100000) return "";
        String unit = m.group(2).toLowerCase(Locale.ROOT);
        return m.group(1) + (unit.isEmpty() ? "" : unit);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static List<String> toStringList(JSONArray array) {
        List<String> result = new ArrayList<>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                String value = array.optString(i, "");
                if (!value.isEmpty()) result.add(value);
            }
        }
        return result;
    }

    private static JSONObject stringProp(String description) throws JSONException {
        return new JSONObject().put("type", "string").put("description", description);
    }

    private static JSONObject intProp(String description) throws JSONException {
        return new JSONObject().put("type", "integer").put("description", description);
    }
}
