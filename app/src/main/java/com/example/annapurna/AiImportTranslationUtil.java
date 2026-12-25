// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Translates imported recipe metadata with the user's configured AI chat model
 * (OpenAI-compatible endpoint). Used as the primary translator on devices where
 * on-device ML Kit language packs cannot be downloaded (e.g. mainland China).
 */
public final class AiImportTranslationUtil {

    private AiImportTranslationUtil() {
    }

    /**
     * Translates name/ingredients/instructions/notes into {@code targetLanguage}
     * with a single chat completion. Best-effort: any failure returns false and
     * leaves the parsed recipe untouched.
     *
     * @return true when at least one field was actually translated.
     */
    public static boolean translateIfNeeded(AiAgentConfig config,
                                            WebRecipeParserUtil.ParsedWebRecipe parsed,
                                            String targetLanguage,
                                            String originalHeaderTemplate) {
        if (config == null || !config.isConfigured() || parsed == null) return false;
        String target = normalizeTarget(targetLanguage);
        if (target.isEmpty()) return false;

        String name = parsed.name == null ? "" : parsed.name;
        String ingredients = parsed.ingredients == null ? "" : parsed.ingredients;
        String instructions = parsed.instructions == null ? "" : parsed.instructions;
        String notes = parsed.notes == null ? "" : parsed.notes;
        if (name.trim().isEmpty() && ingredients.trim().isEmpty()
                && instructions.trim().isEmpty() && notes.trim().isEmpty()) {
            return false;
        }

        String guessed = guessLanguage(name + "\n" + ingredients + "\n" + instructions + "\n" + notes);
        if (guessed.equals(target)) return false; // already in the target language

        try {
            JSONObject payload = new JSONObject()
                    .put("name", name)
                    .put("ingredients", ingredients)
                    .put("instructions", instructions)
                    .put("notes", notes);
            String system = "You translate recipe text into " + languageDisplayName(target)
                    + ". Reply with ONLY a JSON object that has the same keys (name, ingredients, "
                    + "instructions, notes) and the translated values. Keep line breaks as \\n, keep "
                    + "numbers and quantities accurate, and do not add any explanation.";
            String response = AiAgentClient.chatText(config, system, payload.toString());
            String json = PantryImportParser.extractJson(response);
            if (json.isEmpty()) return false;
            JSONObject out = new JSONObject(json);

            String newName = out.optString("name", name).trim();
            String newIngredients = out.optString("ingredients", ingredients);
            String newInstructions = out.optString("instructions", instructions);
            String newNotes = out.optString("notes", notes);

            boolean nameChanged = !newName.isEmpty() && !newName.equals(name.trim());
            boolean ingredientsChanged = !newIngredients.trim().isEmpty()
                    && !newIngredients.trim().equals(ingredients.trim());
            boolean instructionsChanged = !newInstructions.trim().isEmpty()
                    && !newInstructions.trim().equals(instructions.trim());
            boolean notesChanged = !newNotes.trim().isEmpty()
                    && !newNotes.trim().equals(notes.trim());
            if (!nameChanged && !ingredientsChanged && !instructionsChanged && !notesChanged) {
                return false;
            }

            if (nameChanged) parsed.name = newName;
            if (ingredientsChanged) parsed.ingredients = newIngredients;
            if (instructionsChanged) parsed.instructions = newInstructions;
            if (notesChanged) parsed.notes = newNotes;
            parsed.sourceLanguage = guessed;
            parsed.translatedToLanguage = target;
            parsed.translatedToEnglish = "en".equals(target);
            if (nameChanged) parsed.originalName = name;
            if (ingredientsChanged) parsed.originalIngredients = ingredients;
            if (instructionsChanged) parsed.originalInstructions = instructions;
            if (notesChanged) parsed.originalNotes = notes;

            StringBuilder originalBlock = new StringBuilder(formatHeader(originalHeaderTemplate, guessed));
            appendOriginal(originalBlock, nameChanged ? name : "");
            appendOriginal(originalBlock, ingredientsChanged ? ingredients : "");
            appendOriginal(originalBlock, instructionsChanged ? instructions : "");
            appendOriginal(originalBlock, notesChanged ? notes : "");
            String translatedNotes = parsed.notes == null ? "" : parsed.notes;
            parsed.notes = translatedNotes.isEmpty() ? originalBlock.toString()
                    : translatedNotes + "\n\n" + originalBlock;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String normalizeTarget(String language) {
        if (language == null) return "";
        String lang = language.trim().toLowerCase(Locale.ROOT);
        if (lang.isEmpty() || "und".equals(lang)) return "";
        int dash = lang.indexOf('-');
        if (dash > 0) lang = lang.substring(0, dash);
        return lang;
    }

    static String languageDisplayName(String code) {
        switch (code) {
            case "zh":
                return "Simplified Chinese";
            case "hi":
                return "Hindi";
            case "mr":
                return "Marathi";
            case "gu":
                return "Gujarati";
            case "ta":
                return "Tamil";
            case "en":
                return "English";
            default:
                return code;
        }
    }

    /** Coarse script-based language guess: zh / ja / ko / hi / en / und. */
    static String guessLanguage(String sample) {
        if (sample == null) return "und";
        int cjk = 0, kana = 0, hangul = 0, devanagari = 0, latin = 0;
        for (int i = 0; i < sample.length(); i++) {
            char c = sample.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') cjk++;
            else if (c >= '\u3040' && c <= '\u30FF') kana++;
            else if (c >= '\uAC00' && c <= '\uD7AF') hangul++;
            else if (c >= '\u0900' && c <= '\u097F') devanagari++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) latin++;
        }
        if (kana > 0) return "ja";
        if (hangul > 0) return "ko";
        if (cjk > 0 && cjk >= latin / 4) return "zh";
        if (devanagari > 0) return "hi";
        if (latin > 0) return "en";
        return "und";
    }

    private static String formatHeader(String template, String language) {
        if (template == null || template.trim().isEmpty()) {
            return "Original text (" + language + "):";
        }
        try {
            return String.format(Locale.ROOT, template, language);
        } catch (Exception e) {
            return template;
        }
    }

    private static void appendOriginal(StringBuilder block, String original) {
        if (original == null || original.isEmpty()) return;
        block.append('\n').append(original);
    }
}