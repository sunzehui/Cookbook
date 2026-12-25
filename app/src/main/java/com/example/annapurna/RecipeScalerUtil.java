// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure utility for scaling recipe ingredient quantities and nutrition values,
 * converting common kitchen units to metric, matching pantry items, and
 * exporting recipes as Markdown or printable HTML.
 */
public class RecipeScalerUtil {

    public static final int DEFAULT_BASE_SERVINGS = 2;

    // Unicode vulgar fractions and their ASCII equivalents, index-aligned.
    private static final String VULGAR_FRACTION_CHARS =
            "¼½¾⅐⅑⅒⅓⅔⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞";
    private static final String[] VULGAR_FRACTION_ASCII = {
            "1/4", "1/2", "3/4", "1/7", "1/9", "1/10", "1/3", "2/3", "1/5", "2/5",
            "3/5", "4/5", "1/6", "5/6", "1/8", "3/8", "5/8", "7/8"
    };

    // Matches leading mixed fraction ("1 1/2", "1 ½"), simple fraction ("1/2", "½"), or decimal/integer ("2", "1.5")
    private static final Pattern LEADING_QUANTITY_PATTERN = Pattern.compile(
            "^\\s*(\\d+\\s*[" + VULGAR_FRACTION_CHARS + "]|\\d+\\s+\\d+/\\d+|\\d+/\\d+"
                    + "|[" + VULGAR_FRACTION_CHARS + "]|\\d+(?:\\.\\d+)?)(.*)$");

    // Matches a leading signed/unsigned integer or decimal number and optional trailing unit suffix
    private static final Pattern NUTRITION_VALUE_PATTERN =
            Pattern.compile("^([+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))(\\s*.*)$");

    private static final class MetricRule {
        final double factor;
        final String targetUnit;

        MetricRule(double factor, String targetUnit) {
            this.factor = factor;
            this.targetUnit = targetUnit;
        }
    }

    private static final Map<String, MetricRule> METRIC_RULES;
    static {
        Map<String, MetricRule> rules = new LinkedHashMap<>();
        rules.put("fl oz", new MetricRule(30.0, "ml"));
        rules.put("fl. oz", new MetricRule(30.0, "ml"));
        rules.put("fluid ounce", new MetricRule(30.0, "ml"));
        rules.put("fluid ounces", new MetricRule(30.0, "ml"));
        rules.put("cup", new MetricRule(240.0, "ml"));
        rules.put("cups", new MetricRule(240.0, "ml"));
        rules.put("tbsp", new MetricRule(15.0, "ml"));
        rules.put("tbsps", new MetricRule(15.0, "ml"));
        rules.put("tablespoon", new MetricRule(15.0, "ml"));
        rules.put("tablespoons", new MetricRule(15.0, "ml"));
        rules.put("tsp", new MetricRule(5.0, "ml"));
        rules.put("tsps", new MetricRule(5.0, "ml"));
        rules.put("teaspoon", new MetricRule(5.0, "ml"));
        rules.put("teaspoons", new MetricRule(5.0, "ml"));
        rules.put("oz", new MetricRule(28.0, "g"));
        rules.put("ounce", new MetricRule(28.0, "g"));
        rules.put("ounces", new MetricRule(28.0, "g"));
        rules.put("lb", new MetricRule(454.0, "g"));
        rules.put("lbs", new MetricRule(454.0, "g"));
        rules.put("pound", new MetricRule(454.0, "g"));
        rules.put("pounds", new MetricRule(454.0, "g"));
        rules.put("pt", new MetricRule(473.0, "ml"));
        rules.put("pint", new MetricRule(473.0, "ml"));
        rules.put("pints", new MetricRule(473.0, "ml"));
        rules.put("qt", new MetricRule(946.0, "ml"));
        rules.put("quart", new MetricRule(946.0, "ml"));
        rules.put("quarts", new MetricRule(946.0, "ml"));
        rules.put("斤", new MetricRule(500.0, "g"));
        rules.put("两", new MetricRule(50.0, "g"));
        METRIC_RULES = Collections.unmodifiableMap(rules);
    }

    private static final Pattern RANGE_SEPARATOR =
            Pattern.compile("\\s*(?:[-–]|to)\\s*", Pattern.CASE_INSENSITIVE);

    public static String scaleIngredientLine(String line, int baseServings, int targetServings) {
        if (line == null) return "";
        String trimmed = line.trim();
        if (trimmed.isEmpty() || baseServings <= 0 || targetServings <= 0 || baseServings == targetServings) {
            return trimmed;
        }

        Matcher matcher = LEADING_QUANTITY_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return trimmed;
        }

        String quantityToken = matcher.group(1);
        String remainder = matcher.group(2) != null ? matcher.group(2) : "";
        Double parsed = parseQuantity(quantityToken);
        if (parsed == null) {
            return trimmed;
        }

        double factor = (double) targetServings / baseServings;
        Matcher separator = RANGE_SEPARATOR.matcher(remainder);
        if (separator.lookingAt()) {
            Matcher end = LEADING_QUANTITY_PATTERN.matcher(remainder.substring(separator.end()));
            if (end.matches()) {
                Double upper = parseQuantity(end.group(1));
                if (upper == null) return trimmed;
                return formatQuantity(parsed * factor) + separator.group()
                        + formatQuantity(upper * factor) + end.group(2);
            }
        }
        return formatQuantity(parsed * factor) + remainder;
    }

    /**
     * Converts common US/kitchen units (cups, tbsp, tsp, fl oz, oz, lb, pint, quart)
     * in a single ingredient line to metric equivalents (ml or g) using linear scanning.
     */
    public static String convertIngredientLineToMetric(String line) {
        if (line == null) return "";
        String trimmed = line.trim();
        if (trimmed.isEmpty()) return "";

        Matcher matcher = LEADING_QUANTITY_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return trimmed;
        }

        String quantityToken = matcher.group(1);
        String rawRemainder = matcher.group(2);
        Double quantity = parseQuantity(quantityToken);
        if (quantity == null) {
            return trimmed;
        }

        String remainderTrimmed = rawRemainder != null ? rawRemainder.trim() : "";
        if (remainderTrimmed.isEmpty()) {
            return trimmed;
        }

        String lowerRemainder = remainderTrimmed.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, MetricRule> entry : METRIC_RULES.entrySet()) {
            String unitKey = entry.getKey();
            if (lowerRemainder.startsWith(unitKey)) {
                int afterIdx = unitKey.length();
                if (afterIdx == remainderTrimmed.length() || isUnitBoundary(remainderTrimmed.charAt(afterIdx))) {
                    MetricRule rule = entry.getValue();
                    double converted = quantity * rule.factor;
                    String rest = remainderTrimmed.substring(afterIdx);
                    return formatQuantity(converted) + " " + rule.targetUnit + rest;
                }
            }
        }
        return trimmed;
    }

    private static boolean isUnitBoundary(char c) {
        return Character.isWhitespace(c) || c == ',' || c == ';' || c == ')' || c == '-';
    }

    public static String scaleAndConvertIngredientLine(String line, int baseServings, int targetServings, boolean convertToMetric) {
        String scaled = scaleIngredientLine(line, baseServings, targetServings);
        return convertToMetric ? convertIngredientLineToMetric(scaled) : scaled;
    }

    public static String scaleNutritionValue(String rawValue, int baseServings, int targetServings) {
        if (rawValue == null) return "";
        String trimmed = rawValue.trim();
        if (trimmed.isEmpty() || baseServings <= 0 || targetServings <= 0 || baseServings == targetServings) {
            return trimmed;
        }
        Matcher matcher = NUTRITION_VALUE_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return trimmed;
        }
        String numericPrefix = matcher.group(1);
        String suffix = matcher.group(2) != null ? matcher.group(2) : "";
        try {
            double val = Double.parseDouble(numericPrefix);
            double scaled = val * ((double) targetServings / baseServings);
            if (!Double.isFinite(scaled)) {
                return trimmed;
            }
            return formatQuantity(scaled) + suffix;
        } catch (NumberFormatException e) {
            return trimmed;
        }
    }

    static Double parseQuantity(String token) {
        if (token == null) return null;
        String clean = expandVulgarFractions(token).trim().replaceAll("\\s+", " ");
        try {
            if (clean.contains(" ") && clean.contains("/")) {
                String[] parts = clean.split(" ");
                double whole = Double.parseDouble(parts[0]);
                String[] frac = parts[1].split("/");
                double denom = Double.parseDouble(frac[1]);
                if (denom == 0) return null;
                return whole + (Double.parseDouble(frac[0]) / denom);
            } else if (clean.contains("/")) {
                String[] frac = clean.split("/");
                double denom = Double.parseDouble(frac[1]);
                if (denom == 0) return null;
                return Double.parseDouble(frac[0]) / denom;
            } else {
                return Double.parseDouble(clean);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** Replaces Unicode vulgar fractions with spaced ASCII fractions, e.g. "1½" becomes "1 1/2". */
    static String expandVulgarFractions(String token) {
        String out = token;
        for (int i = 0; i < VULGAR_FRACTION_CHARS.length(); i++) {
            String ch = String.valueOf(VULGAR_FRACTION_CHARS.charAt(i));
            out = out.replace(ch, " " + VULGAR_FRACTION_ASCII[i] + " ");
        }
        return out;
    }

    static String formatQuantity(double value) {
        long roundedInt = Math.round(value);
        if (Math.abs(value - roundedInt) < 0.01) {
            return String.valueOf(roundedInt);
        }
        double roundedTenths = Math.round(value * 100.0) / 100.0;
        String formatted = String.format(Locale.US, "%.2f", roundedTenths);
        if (formatted.endsWith("0")) {
            formatted = formatted.substring(0, formatted.length() - 1);
        }
        if (formatted.endsWith(".0")) {
            formatted = formatted.substring(0, formatted.length() - 2);
        }
        return formatted;
    }

    /**
     * Whole-word case-insensitive pantry matching (prevents e.g. "oil" matching "boiled eggs").
     */
    public static boolean matchesPantryItem(String groceryItemName, String pantryItemName) {
        if (groceryItemName == null || pantryItemName == null) return false;
        String g = groceryItemName.trim().toLowerCase(Locale.ROOT);
        String p = pantryItemName.trim().toLowerCase(Locale.ROOT);
        if (g.isEmpty() || p.isEmpty()) return false;
        Pattern wordPattern = Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(p) + "(?![\\p{L}\\p{N}])");
        return wordPattern.matcher(g).find();
    }

    /**
     * Formats unpurchased grocery item names into a clean shareable checklist.
     */
    public static String formatGroceryShareBody(List<String> unpurchasedNames, String header, String footer) {
        if (unpurchasedNames == null || unpurchasedNames.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (header != null && !header.trim().isEmpty()) {
            sb.append("*").append(header.trim()).append("*\n\n");
        }
        int added = 0;
        for (String name : unpurchasedNames) {
            if (name != null && !name.trim().isEmpty()) {
                sb.append("[ ] ").append(name.trim()).append("\n");
                added++;
            }
        }
        if (added == 0) {
            return "";
        }
        if (footer != null && !footer.trim().isEmpty()) {
            sb.append("\n").append(footer.trim());
        }
        return sb.toString().trim();
    }

    /**
     * Splits recipe instructions (or fallback notes) into non-empty trim-cleaned lines for step-by-step TTS.
     */
    public static List<String> parseInstructionSteps(String instructions, String fallbackNotes) {
        List<String> steps = new ArrayList<>();
        String raw = (instructions != null && !instructions.trim().isEmpty()) ? instructions : fallbackNotes;
        if (raw == null || raw.trim().isEmpty()) {
            return steps;
        }
        for (String line : raw.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                steps.add(trimmed);
            }
        }
        return steps;
    }

    /**
     * Parses raw ingredients string into clean trimmed lines without leading bullets.
     */
    public static List<String> parseIngredientLines(String rawIngredients) {
        List<String> result = new ArrayList<>();
        if (rawIngredients == null || rawIngredients.trim().isEmpty()) {
            return result;
        }
        for (String part : rawIngredients.split("\\r?\\n|,")) {
            String clean = stripLeadingBullet(part);
            if (!clean.isEmpty()) {
                result.add(clean);
            }
        }
        return result;
    }

    /**
     * Formats the scaled (and optionally metric-converted) ingredient lines as
     * plain text, one ingredient per line, for copying to the clipboard.
     * Returns an empty string when there are no ingredients to copy.
     */
    public static String formatIngredientsForClipboard(String rawIngredients, int baseServings,
                                                       int targetServings, boolean convertToMetric) {
        List<String> lines = parseIngredientLines(rawIngredients);
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(scaleAndConvertIngredientLine(line, baseServings, targetServings, convertToMetric));
        }
        return sb.toString().trim();
    }

    private static String stripLeadingBullet(String input) {
        if (input == null) return "";
        String s = input.trim();
        while (!s.isEmpty() && (s.charAt(0) == '•' || s.charAt(0) == '-' || s.charAt(0) == '*')) {
            s = s.substring(1).trim();
        }
        return s;
    }

    /**
     * Formats a RecipeEntity as clean, portable Markdown scaled to targetServings.
     */
    public static String formatRecipeMarkdown(RecipeEntity recipe, int targetServings, boolean convertToMetric) {
        if (recipe == null) return "";
        int baseServings = recipe.getServings();
        int servings = targetServings > 0 ? targetServings : baseServings;

        StringBuilder md = new StringBuilder();
        String title = safeText(recipe.getName());
        md.append("# ").append(title.isEmpty() ? "Recipe" : title).append("\n\n");

        List<String> meta = new ArrayList<>();
        if (!safeText(recipe.getChef()).isEmpty()) {
            meta.add("Chef: " + safeText(recipe.getChef()));
        }
        if (!safeText(recipe.getCategory()).isEmpty()) {
            meta.add("Category: " + safeText(recipe.getCategory()));
        }
        if (!safeText(recipe.getDifficulty()).isEmpty()) {
            meta.add("Difficulty: " + safeText(recipe.getDifficulty()));
        }
        if (recipe.getPrepTimeMinutes() > 0) {
            meta.add("Prep: " + recipe.getPrepTimeMinutes() + " min");
        }
        if (recipe.getCookTimeMinutes() > 0) {
            meta.add("Cook: " + recipe.getCookTimeMinutes() + " min");
        }
        meta.add("Servings: " + servings);
        if (!safeText(recipe.getOccasion()).isEmpty()) {
            meta.add("Occasion: " + safeText(recipe.getOccasion()));
        }
        md.append(String.join(" | ", meta)).append("\n\n");

        if (!safeText(recipe.getVideoPath()).isEmpty()) {
            md.append("**Source Link:** ").append(safeText(recipe.getVideoPath())).append("\n\n");
        }

        List<String> nutritionParts = buildNutritionParts(recipe, baseServings, servings);
        if (!nutritionParts.isEmpty()) {
            md.append("**Nutrition (for ").append(servings).append(" servings):** ")
                    .append(String.join(" | ", nutritionParts)).append("\n\n");
        }

        List<String> ingredients = parseIngredientLines(recipe.getIngredients());
        if (!ingredients.isEmpty()) {
            md.append("## Ingredients\n");
            for (String item : ingredients) {
                md.append("- ").append(scaleAndConvertIngredientLine(item, baseServings, servings, convertToMetric)).append("\n");
            }
            md.append("\n");
        }

        List<String> steps = parseInstructionSteps(recipe.getInstructions(), null);
        if (!steps.isEmpty()) {
            md.append("## Instructions\n");
            for (String step : steps) {
                md.append(step).append("\n");
            }
            md.append("\n");
        }

        if (!safeText(recipe.getSecretTip()).isEmpty()) {
            md.append("## Mom's Secret Tip\n> ").append(safeText(recipe.getSecretTip())).append("\n\n");
        }

        if (!safeText(recipe.getCookingNotes()).isEmpty()) {
            md.append("## Additional Notes\n").append(safeText(recipe.getCookingNotes())).append("\n\n");
        }

        md.append("---\n*Exported from 饭总裁*");
        return md.toString().trim();
    }

    /**
     * Formats a RecipeEntity as a standalone, printable HTML5 document scaled to targetServings.
     */
    public static String formatRecipeHtml(RecipeEntity recipe, int targetServings, boolean convertToMetric) {
        if (recipe == null) return "";
        int baseServings = recipe.getServings();
        int servings = targetServings > 0 ? targetServings : baseServings;
        String title = safeText(recipe.getName());
        String displayTitle = title.isEmpty() ? "Recipe" : title;

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n")
                .append("<meta charset=\"UTF-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n")
                .append("<title>").append(escapeHtml(displayTitle)).append("</title>\n")
                .append("<style>\n")
                .append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;max-width:760px;margin:24px auto;padding:0 16px;color:#222;line-height:1.6;}\n")
                .append("h1{color:#E65100;margin-bottom:4px;border-bottom:2px solid #FFE0B2;padding-bottom:8px;}\n")
                .append(".meta{color:#555;font-size:14px;margin-bottom:16px;}\n")
                .append("h2{color:#BF360C;font-size:18px;margin-top:24px;margin-bottom:8px;}\n")
                .append("ul{padding-left:20px;}\n")
                .append("li{margin-bottom:6px;}\n")
                .append(".tip{background:#FFF8E1;border-left:4px solid #E65100;padding:12px 16px;border-radius:6px;margin-top:16px;}\n")
                .append(".nutrition{background:#F5F5F5;padding:10px 14px;border-radius:6px;font-size:14px;margin-bottom:16px;}\n")
                .append("footer{margin-top:32px;padding-top:12px;border-top:1px solid #DDD;color:#777;font-size:12px;}\n")
                .append("</style>\n</head>\n<body>\n");

        html.append("<h1>").append(escapeHtml(displayTitle)).append("</h1>\n");

        List<String> meta = new ArrayList<>();
        if (!safeText(recipe.getChef()).isEmpty()) meta.add("Chef: " + safeText(recipe.getChef()));
        if (!safeText(recipe.getCategory()).isEmpty()) meta.add(safeText(recipe.getCategory()));
        if (!safeText(recipe.getDifficulty()).isEmpty()) meta.add(safeText(recipe.getDifficulty()));
        if (recipe.getPrepTimeMinutes() > 0) meta.add("Prep: " + recipe.getPrepTimeMinutes() + " min");
        if (recipe.getCookTimeMinutes() > 0) meta.add("Cook: " + recipe.getCookTimeMinutes() + " min");
        meta.add("Servings: " + servings);
        if (!safeText(recipe.getOccasion()).isEmpty()) meta.add("Occasion: " + safeText(recipe.getOccasion()));
        html.append("<p class=\"meta\">").append(escapeHtml(String.join(" | ", meta))).append("</p>\n");

        if (!safeText(recipe.getVideoPath()).isEmpty()) {
            String vp = safeText(recipe.getVideoPath());
            html.append("<p class=\"meta\"><strong>Source:</strong> ")
                    .append(escapeHtml(vp)).append("</p>\n");
        }

        List<String> nutritionParts = buildNutritionParts(recipe, baseServings, servings);
        if (!nutritionParts.isEmpty()) {
            html.append("<div class=\"nutrition\"><strong>Nutrition:</strong> ")
                    .append(escapeHtml(String.join(" | ", nutritionParts))).append("</div>\n");
        }

        List<String> ingredients = parseIngredientLines(recipe.getIngredients());
        if (!ingredients.isEmpty()) {
            html.append("<h2>Ingredients</h2>\n<ul>\n");
            for (String item : ingredients) {
                html.append("  <li>")
                        .append(escapeHtml(scaleAndConvertIngredientLine(item, baseServings, servings, convertToMetric)))
                        .append("</li>\n");
            }
            html.append("</ul>\n");
        }

        List<String> steps = parseInstructionSteps(recipe.getInstructions(), null);
        if (!steps.isEmpty()) {
            html.append("<h2>Instructions</h2>\n");
            for (String step : steps) {
                html.append("<p>").append(escapeHtml(step)).append("</p>\n");
            }
        }

        if (!safeText(recipe.getSecretTip()).isEmpty()) {
            html.append("<div class=\"tip\"><strong>Mom's Secret Tip:</strong> ")
                    .append(escapeHtml(safeText(recipe.getSecretTip()))).append("</div>\n");
        }

        if (!safeText(recipe.getCookingNotes()).isEmpty()) {
            html.append("<h2>Additional Notes</h2>\n<p>")
                    .append(escapeHtml(safeText(recipe.getCookingNotes()))).append("</p>\n");
        }

        html.append("<footer>Exported from 饭总裁</footer>\n</body>\n</html>");
        return html.toString();
    }

    public static String suggestSafeExportFilename(String recipeName, String extension) {
        String cleanExt = safeText(extension).replace(".", "");
        if (cleanExt.isEmpty()) cleanExt = "md";
        String raw = safeText(recipeName);
        if (raw.isEmpty()) return "饭总裁_Recipe." + cleanExt;

        StringBuilder sb = new StringBuilder();
        boolean lastWasUnderscore = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
                lastWasUnderscore = false;
            } else if ((Character.isWhitespace(c) || c == '-' || c == '_') && !lastWasUnderscore && sb.length() > 0) {
                sb.append('_');
                lastWasUnderscore = true;
            }
        }
        String base = sb.toString();
        while (base.endsWith("_")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.isEmpty()) base = "饭总裁_Recipe";
        return base + "." + cleanExt;
    }

    private static List<String> buildNutritionParts(RecipeEntity recipe, int baseServings, int targetServings) {
        List<String> parts = new ArrayList<>();
        if (!safeText(recipe.getCalories()).isEmpty()) {
            parts.add("Calories: " + scaleNutritionValue(recipe.getCalories(), baseServings, targetServings) + " kcal");
        }
        if (!safeText(recipe.getProtein()).isEmpty()) {
            parts.add("Protein: " + scaleNutritionValue(recipe.getProtein(), baseServings, targetServings) + "g");
        }
        if (!safeText(recipe.getCarbs()).isEmpty()) {
            parts.add("Carbs: " + scaleNutritionValue(recipe.getCarbs(), baseServings, targetServings) + "g");
        }
        if (!safeText(recipe.getFats()).isEmpty()) {
            parts.add("Fats: " + scaleNutritionValue(recipe.getFats(), baseServings, targetServings) + "g");
        }
        return parts;
    }

    static String escapeHtml(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&':
                    out.append("&amp;");
                    break;
                case '<':
                    out.append("&lt;");
                    break;
                case '>':
                    out.append("&gt;");
                    break;
                case '"':
                    out.append("&quot;");
                    break;
                case '\'':
                    out.append("&#39;");
                    break;
                default:
                    out.append(c);
            }
        }
        return out.toString();
    }

    private static String safeText(String value) {
        return value != null ? value.trim() : "";
    }
}
