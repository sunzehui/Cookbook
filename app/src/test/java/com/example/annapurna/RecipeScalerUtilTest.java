// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RecipeScalerUtilTest {

    @Test
    public void testScaleIngredientRangesPreservesSeparatorAndSpacing() {
        assertEquals("4-6 cloves garlic", RecipeScalerUtil.scaleIngredientLine("2-3 cloves garlic", 2, 4));
        assertEquals("1 to 2 cup milk", RecipeScalerUtil.scaleIngredientLine("1/2 to 1 cup milk", 2, 4));
        assertEquals("3 –  4.5 cups flour",
                RecipeScalerUtil.scaleIngredientLine("1 1/2 –  2 1/4 cups flour", 2, 4));
        assertEquals("0.75-1.25kg rice", RecipeScalerUtil.scaleIngredientLine("1.5-2.5kg rice", 4, 2));
    }

    @Test
    public void testScaleOnlyTheLeadingQuantityOrRange() {
        assertEquals("4 sun-dried tomatoes", RecipeScalerUtil.scaleIngredientLine("2 sun-dried tomatoes", 2, 4));
        assertEquals("4-inch ginger", RecipeScalerUtil.scaleIngredientLine("2-inch ginger", 2, 4));
        assertEquals("4 tomatoes, cut into 2-3 pieces",
                RecipeScalerUtil.scaleIngredientLine("2 tomatoes, cut into 2-3 pieces", 2, 4));
        assertEquals("1-1/0 cups milk", RecipeScalerUtil.scaleIngredientLine("1-1/0 cups milk", 2, 4));
    }

    @Test
    public void testScaleIntegerAndDecimalIngredients() {
        assertEquals("4 cups Rice", RecipeScalerUtil.scaleIngredientLine("2 cups Rice", 2, 4));
        assertEquals("1 cup Rice", RecipeScalerUtil.scaleIngredientLine("2 cups Rice".replace("cups", "cup"), 2, 1));
        assertEquals("3 tbsp Ghee", RecipeScalerUtil.scaleIngredientLine("1.5 tbsp Ghee", 2, 4));
        assertEquals("100g Paneer", RecipeScalerUtil.scaleIngredientLine("200g Paneer", 2, 1));
    }

    @Test
    public void testScaleFractionsAndMixedFractions() {
        assertEquals("1 tsp Salt", RecipeScalerUtil.scaleIngredientLine("1/2 tsp Salt", 2, 4));
        assertEquals("3 cups Water", RecipeScalerUtil.scaleIngredientLine("1 1/2 cups Water", 2, 4));
        assertEquals("0.25 tsp Turmeric", RecipeScalerUtil.scaleIngredientLine("1/2 tsp Turmeric", 2, 1));
    }

    @Test
    public void testScaleUnicodeVulgarFractions() {
        assertEquals("1 cup sugar", RecipeScalerUtil.scaleIngredientLine("½ cup sugar", 2, 4));
        assertEquals("1 tsp Salt", RecipeScalerUtil.scaleIngredientLine("½ tsp Salt", 2, 4));
        assertEquals("3 cups Water", RecipeScalerUtil.scaleIngredientLine("1 ½ cups Water", 2, 4));
        assertEquals("3 cups Water", RecipeScalerUtil.scaleIngredientLine("1½ cups Water", 2, 4));
    }

    @Test
    public void testConvertUnicodeVulgarFractionsToMetric() {
        assertEquals("120 ml Milk", RecipeScalerUtil.convertIngredientLineToMetric("½ cup Milk"));
        assertEquals("360 ml Broth", RecipeScalerUtil.convertIngredientLineToMetric("1½ cups Broth"));
        assertEquals("180 ml Cream", RecipeScalerUtil.convertIngredientLineToMetric("¾ cup Cream"));
    }

    @Test
    public void testNonNumericIngredientRemainsUnchanged() {
        assertEquals("Salt to taste", RecipeScalerUtil.scaleIngredientLine("Salt to taste", 2, 6));
        assertEquals("", RecipeScalerUtil.scaleIngredientLine("   ", 2, 6));
    }

    @Test
    public void testConvertIngredientLineToMetric() {
        assertEquals("240 ml Water", RecipeScalerUtil.convertIngredientLineToMetric("1 cup Water"));
        assertEquals("120 ml Milk", RecipeScalerUtil.convertIngredientLineToMetric("1/2 cup Milk"));
        assertEquals("360 ml Broth", RecipeScalerUtil.convertIngredientLineToMetric("1 1/2 cups Broth"));
        assertEquals("30 ml Ghee", RecipeScalerUtil.convertIngredientLineToMetric("2 tbsp Ghee"));
        assertEquals("2.5 ml Turmeric", RecipeScalerUtil.convertIngredientLineToMetric("1/2 tsp Turmeric"));
        assertEquals("60 ml Vanilla", RecipeScalerUtil.convertIngredientLineToMetric("2 fl oz Vanilla"));
        assertEquals("112 g Butter", RecipeScalerUtil.convertIngredientLineToMetric("4 oz Butter"));
        assertEquals("454 g Flour", RecipeScalerUtil.convertIngredientLineToMetric("1 lb Flour"));
        assertEquals("200g Paneer", RecipeScalerUtil.convertIngredientLineToMetric("200g Paneer"));
        assertEquals("Salt to taste", RecipeScalerUtil.convertIngredientLineToMetric("Salt to taste"));
    }

    @Test
    public void testScaleAndConvertIngredientLine() {
        assertEquals("480 ml Rice",
                RecipeScalerUtil.scaleAndConvertIngredientLine("1 cup Rice", 2, 4, true));
        assertEquals("2 cup Rice",
                RecipeScalerUtil.scaleAndConvertIngredientLine("1 cup Rice", 2, 4, false));
    }

    @Test
    public void testScaleNutritionValues() {
        assertEquals("500", RecipeScalerUtil.scaleNutritionValue("250", 2, 4));
        assertEquals("125", RecipeScalerUtil.scaleNutritionValue("250", 2, 1));
        assertEquals("12.5", RecipeScalerUtil.scaleNutritionValue("25", 2, 1));
        assertEquals("24g", RecipeScalerUtil.scaleNutritionValue("12g", 2, 4));
        assertEquals("120 kcal", RecipeScalerUtil.scaleNutritionValue("240 kcal", 2, 1));
        assertEquals("17 g", RecipeScalerUtil.scaleNutritionValue("8.5 g", 2, 4));
        assertEquals("17g", RecipeScalerUtil.scaleNutritionValue("8.5g", 2, 4));
        assertEquals("17 g", RecipeScalerUtil.scaleNutritionValue("  8.5 g  ", 2, 4));
        assertEquals("Approx 200", RecipeScalerUtil.scaleNutritionValue("Approx 200", 2, 4));
        assertEquals("", RecipeScalerUtil.scaleNutritionValue("", 2, 4));
        assertEquals("", RecipeScalerUtil.scaleNutritionValue(null, 2, 4));
        assertEquals("N/A", RecipeScalerUtil.scaleNutritionValue("N/A", 2, 4));
    }

    @Test
    public void testMatchesPantryItemUsesWordBoundaries() {
        assertTrue(RecipeScalerUtil.matchesPantryItem("1 tbsp Olive Oil", "oil"));
        assertTrue(RecipeScalerUtil.matchesPantryItem("1/2 tsp Sea Salt", "Salt"));
        assertFalse(RecipeScalerUtil.matchesPantryItem("2 Boiled Eggs", "oil"));
        assertFalse(RecipeScalerUtil.matchesPantryItem("1 cup Basmati Rice", "ic"));
        assertFalse(RecipeScalerUtil.matchesPantryItem(null, "salt"));
        assertFalse(RecipeScalerUtil.matchesPantryItem("Salt", " "));
    }

    @Test
    public void testFormatGroceryShareBody() {
        assertEquals("", RecipeScalerUtil.formatGroceryShareBody(null, "List", "Footer"));
        assertEquals("", RecipeScalerUtil.formatGroceryShareBody(Collections.emptyList(), "List", "Footer"));
        assertEquals("", RecipeScalerUtil.formatGroceryShareBody(Collections.singletonList("   "), "List", "Footer"));

        String body = RecipeScalerUtil.formatGroceryShareBody(
                Arrays.asList("2 cups Rice", "  Paneer 200g  ", ""),
                "Grocery Shopping List",
                "Shared via Annapurna"
        );
        assertEquals("*Grocery Shopping List*\n\n[ ] 2 cups Rice\n[ ] Paneer 200g\n\nShared via Annapurna", body);
    }

    @Test
    public void testFormatIngredientsForClipboard() {
        assertEquals("", RecipeScalerUtil.formatIngredientsForClipboard(null, 2, 4, false));
        assertEquals("", RecipeScalerUtil.formatIngredientsForClipboard("   ", 2, 4, false));
        assertEquals("2 cup Rice\n2 tbsp Ghee",
                RecipeScalerUtil.formatIngredientsForClipboard("1 cup Rice\n1 tbsp Ghee", 2, 4, false));
        assertEquals("480 ml Rice\n30 ml Ghee",
                RecipeScalerUtil.formatIngredientsForClipboard("1 cup Rice\n1 tbsp Ghee", 2, 4, true));
        assertEquals("Salt to taste",
                RecipeScalerUtil.formatIngredientsForClipboard("Salt to taste", 2, 4, false));
        assertEquals("1 cup Rice",
                RecipeScalerUtil.formatIngredientsForClipboard("- 1 cup Rice", 2, 2, false));
    }

    @Test
    public void testParseInstructionSteps() {
        List<String> steps = RecipeScalerUtil.parseInstructionSteps("  Step 1: Boil water \n\n Step 2: Add dal\r\n", "Fallback");
        assertEquals(Arrays.asList("Step 1: Boil water", "Step 2: Add dal"), steps);

        List<String> fallback = RecipeScalerUtil.parseInstructionSteps("   ", "Simmer for 10 mins\nServe hot");
        assertEquals(Arrays.asList("Simmer for 10 mins", "Serve hot"), fallback);

        assertTrue(RecipeScalerUtil.parseInstructionSteps(null, null).isEmpty());
    }

    @Test
    public void testFormatRecipeMarkdownAndHtml() {
        RecipeEntity recipe = new RecipeEntity("Dal <Tadka>", "Dadi & Mom", "Main Course", "https://example.com/dal");
        recipe.setDifficulty("Easy");
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(20);
        recipe.setServings(2);
        recipe.setOccasion("Dinner");
        recipe.setCalories("200");
        recipe.setProtein("10");
        recipe.setIngredients("1 cup Toor Dal\n1 tbsp Ghee");
        recipe.setInstructions("1. Boil dal.\n2. Temper with ghee.");
        recipe.setSecretTip("Use hing <fresh>.");

        String md = RecipeScalerUtil.formatRecipeMarkdown(recipe, 4, true);
        assertTrue(md.contains("# Dal <Tadka>"));
        assertTrue(md.contains("Servings: 4"));
        assertTrue(md.contains("Calories: 400 kcal"));
        assertTrue(md.contains("- 480 ml Toor Dal"));
        assertTrue(md.contains("- 30 ml Ghee"));
        assertTrue(md.contains("## Mom's Secret Tip"));
        assertTrue(md.contains("*Exported from 饭总裁*"));

        String html = RecipeScalerUtil.formatRecipeHtml(recipe, 4, false);
        assertTrue(html.contains("<!DOCTYPE html>"));
        assertTrue(html.contains("Dal &lt;Tadka&gt;"));
        assertTrue(html.contains("Dadi &amp; Mom"));
        assertTrue(html.contains("<li>2 cup Toor Dal</li>"));
        assertTrue(html.contains("Use hing &lt;fresh&gt;."));
        assertTrue(html.contains("Exported from 饭总裁"));
    }

    @Test
    public void testSuggestSafeExportFilename() {
        assertEquals("Grandmas_Dal_Tadka.md",
                RecipeScalerUtil.suggestSafeExportFilename("Grandma's Dal Tadka", "md"));
        assertEquals("Masala_Chai.html",
                RecipeScalerUtil.suggestSafeExportFilename("Masala - Chai!!", ".html"));
        assertEquals("饭总裁_Recipe.md",
                RecipeScalerUtil.suggestSafeExportFilename("   ", "md"));
    }

    @Test
    public void testSampleRecipeSeederProducesCompleteUniqueRecipes() {
        List<RecipeEntity> starters = SampleRecipeSeeder.createStarterRecipes();
        assertEquals(4, starters.size());
        for (RecipeEntity recipe : starters) {
            assertFalse(recipe.getName().trim().isEmpty());
            assertFalse(recipe.getChef().trim().isEmpty());
            assertFalse(recipe.getIngredients().trim().isEmpty());
            assertFalse(recipe.getInstructions().trim().isEmpty());
            assertTrue(recipe.getServings() >= 1);
        }
    }
}
