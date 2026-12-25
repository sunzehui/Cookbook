// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class AccessibilityCoreFlowsTest {

    private Context largeTextContext() {
        Application app = RuntimeEnvironment.getApplication();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.fontScale = 2.0f;
        config.screenWidthDp = 360;
        config.screenHeightDp = 640;
        config.densityDpi = 160;
        Context context = app.createConfigurationContext(config);
        return new ContextThemeWrapper(context, R.style.Theme_Annapurna);
    }

    private View inflateAndMeasure(Context context, int layoutRes, int heightSpec) {
        View view = LayoutInflater.from(context).inflate(layoutRes, null, false);
        if (view.getId() == R.id.layoutCookingOverlay) {
            view.setVisibility(View.VISIBLE);
        }
        // Width is exactly 360dp in pixels. Height is left unconstrained:
        // at 200% font scale these layouts are taller than a 640dp screen
        // and scroll, so an exact height spec squeezes children below
        // their declared touch targets instead of measuring them.
        float density = context.getResources().getDisplayMetrics().density;
        int widthPx = Math.round(360 * density);
        view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        assertTrue("layout wider than 360dp screen", view.getMeasuredWidth() <= widthPx);
        return view;
    }

    private void assertTouchTarget(View root, int id) {
        View view = root.findViewById(id);
        assertNotNull(view);
        // Some targets start GONE and are only shown when relevant (for
        // example btnMediaPlayToggle inside the hidden media bar card).
        // A GONE view and its GONE ancestors are skipped during measure,
        // so measured height is 0 no matter what minHeight declares.
        // Reveal the chain and remeasure so the assertion checks the
        // size the target actually gets when it is shown.
        boolean revealed = false;
        for (View current = view; current != null;
                current = current.getParent() instanceof View
                        ? (View) current.getParent() : null) {
            if (current.getVisibility() == View.GONE) {
                current.setVisibility(View.VISIBLE);
                revealed = true;
            }
            if (current == root) {
                break;
            }
        }
        if (revealed) {
            float density = root.getResources().getDisplayMetrics().density;
            root.measure(
                    View.MeasureSpec.makeMeasureSpec(
                            Math.round(360 * density), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        }
        // Measured height is in pixels; 34dp converts through the display
        // density (Robolectric may not use mdpi), so compare in dp terms.
        float density = view.getResources().getDisplayMetrics().density;
        assertTrue("touch target below 34dp for "
                        + view.getResources().getResourceEntryName(id)
                        + " measuredPx=" + view.getMeasuredHeight()
                        + " density=" + density,
                view.getMeasuredHeight() >= Math.round(34 * density));
    }

    private void assertTextWraps(View root, int id) {
        TextView view = root.findViewById(id);
        assertNotNull(view);
        // No android:maxLines in the layout means unlimited lines, which
        // TextView reports as Integer.MAX_VALUE (not -1).
        assertTrue("text should wrap without a line limit for id " + id,
                view.getMaxLines() == Integer.MAX_VALUE || view.getMaxLines() == -1);
        assertNull(view.getEllipsize());
    }

    @Test
    public void coreLayoutsMeasureAt200PercentFontScale() {
        Context context = largeTextContext();

        View main = inflateAndMeasure(context, R.layout.activity_main,
                View.MeasureSpec.EXACTLY);
        // Greeting header is single line with ellipsis by design in the
        // restored v2.8.0 look, so it is exempt from the wrap check.
        assertTouchTarget(main, R.id.btnThemeToggle);
        assertTouchTarget(main, R.id.btnMealPlanner);
        assertTouchTarget(main, R.id.btnGrocery);
        assertTouchTarget(main, R.id.btnPantry);
        assertTouchTarget(main, R.id.btnOpenSettings);
        assertTouchTarget(main, R.id.etSearch);

        View detail = inflateAndMeasure(context, R.layout.activity_recipe_detail,
                View.MeasureSpec.EXACTLY);
        assertTextWraps(detail, R.id.txtMediaSourceLabel);
        assertTextWraps(detail, R.id.txtTtsActiveStep);
        assertTouchTarget(detail, R.id.btnBack);
        assertTouchTarget(detail, R.id.btnDetailFavorite);
        assertTouchTarget(detail, R.id.btnMediaPlayToggle);
        assertTouchTarget(detail, R.id.btnTimer5m);
        assertTouchTarget(detail, R.id.btnDecreaseServings);
        assertTouchTarget(detail, R.id.btnCopyIngredients);
        assertTouchTarget(detail, R.id.btnCookingMode);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,
                detail.findViewById(R.id.txtServingCount).getAccessibilityLiveRegion());
        assertEquals(context.getString(R.string.desc_decrease_servings),
                detail.findViewById(R.id.btnDecreaseServings).getContentDescription());

        View cooking = inflateAndMeasure(context, R.layout.layout_cooking_mode,
                View.MeasureSpec.EXACTLY);
        assertTextWraps(cooking, R.id.txtCookingModeTitle);
        assertTouchTarget(cooking, R.id.btnCookingIngredients);
        assertTouchTarget(cooking, R.id.btnExitCookingMode);
        assertTouchTarget(cooking, R.id.btnCookingPrev);
        assertTouchTarget(cooking, R.id.btnCookingNext);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,
                cooking.findViewById(R.id.txtCookingStepBody).getAccessibilityLiveRegion());

        View planner = inflateAndMeasure(context, R.layout.activity_meal_planner,
                View.MeasureSpec.EXACTLY);
        assertTouchTarget(planner, R.id.btnMealPlannerBack);
        assertTouchTarget(planner, R.id.btnGenerateGroceryList);
        assertTouchTarget(planner, R.id.btnShareMealPlan);
        assertTouchTarget(planner, R.id.btnPlanBreakfast);
        assertEquals(context.getString(R.string.day_monday),
                planner.findViewById(R.id.chipMonday).getContentDescription());
        assertTrue(planner.findViewById(R.id.cardBreakfast).isFocusable());

        View grocery = inflateAndMeasure(context, R.layout.activity_grocery_list,
                View.MeasureSpec.EXACTLY);
        assertTouchTarget(grocery, R.id.btnGroceryBack);
        assertTouchTarget(grocery, R.id.btnSortGrocery);
        assertTouchTarget(grocery, R.id.etAddGroceryItem);
        assertTouchTarget(grocery, R.id.btnAddGroceryItem);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE,
                grocery.findViewById(R.id.tvProgressCount).getAccessibilityLiveRegion());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                grocery.findViewById(R.id.pbGroceryProgress).getImportantForAccessibility());

        View recipeItem = inflateAndMeasure(context, R.layout.item_recipe,
                View.MeasureSpec.AT_MOST);
        assertTextWraps(recipeItem, R.id.txtItemName);
        assertTouchTarget(recipeItem, R.id.btnItemFavorite);

        View groceryItem = inflateAndMeasure(context, R.layout.item_grocery,
                View.MeasureSpec.AT_MOST);
        assertTouchTarget(groceryItem, R.id.cbGroceryItem);
        assertTouchTarget(groceryItem, R.id.btnDeleteGrocery);

        View settings = inflateAndMeasure(context, R.layout.activity_settings,
                View.MeasureSpec.EXACTLY);
        assertTouchTarget(settings, R.id.btnBack);

        View addRecipe = inflateAndMeasure(context, R.layout.activity_add_recipe,
                View.MeasureSpec.EXACTLY);
        assertTouchTarget(addRecipe, R.id.btnBack);
    }

    @Test
    public void recipeCardExposesGroupedLabelAndFavoriteState() {
        Context context = largeTextContext();
        View item = LayoutInflater.from(context).inflate(R.layout.item_recipe, null, false);
        RecipeEntity recipe = new RecipeEntity(
                "Shahi Paneer", "Mom", "Main Course", "https://youtu.be/example");
        recipe.setFavorite(true);
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(25);
        recipe.setDifficulty("Medium");

        new RecipeAdapter.RecipeViewHolder(item).bind(recipe, null);

        CharSequence cardLabel = item.getContentDescription();
        assertNotNull(cardLabel);
        assertTrue(cardLabel.toString().contains("Shahi Paneer"));
        assertTrue(cardLabel.toString().contains(
                context.getString(R.string.a11y_favorite)));
        assertTrue(cardLabel.toString().contains(
                context.getString(R.string.a11y_recipe_video)));
        View favorite = item.findViewById(R.id.btnItemFavorite);
        assertEquals(context.getString(
                        R.string.desc_remove_from_favorites, "Shahi Paneer"),
                favorite.getContentDescription());
        assertEquals(context.getString(R.string.a11y_favorite),
                ViewCompat.getStateDescription(favorite));
    }

    @Test
    public void accessibilityHelpersSetHeadingPaneAndState() {
        Context context = largeTextContext();
        TextView view = new TextView(context);
        AccessibilityUtils.setHeading(view);
        AccessibilityUtils.setPaneTitle(view, "Cooking");
        AccessibilityUtils.setStateDescription(view, "Favorite");
        assertTrue(ViewCompat.isAccessibilityHeading(view));
        assertEquals("Cooking", ViewCompat.getAccessibilityPaneTitle(view));
        assertEquals("Favorite", ViewCompat.getStateDescription(view));
    }

    @Test
    public void newAccessibilityStringsExistInHindiAndMarathi() {
        Application app = RuntimeEnvironment.getApplication();
        for (String language : new String[]{"hi", "mr"}) {
            Locale locale = new Locale(language);
            Configuration config = new Configuration(app.getResources().getConfiguration());
            config.setLocale(locale);
            Context localized = app.createConfigurationContext(config);
            String label = localized.getString(
                    R.string.desc_add_to_favorites, "Shahi Paneer");
            assertTrue(label.contains("Shahi Paneer"));
            assertTrue(label.length() > "Shahi Paneer".length());
            // The count is interpolated with locale digits (e.g. Devanagari
            // "२" for Hindi/Marathi), so accept the localized form of 2.
            String results = localized.getResources().getQuantityString(
                    R.plurals.announce_recipe_results_plurals, 2, 2);
            assertTrue(results.contains("2")
                    || results.contains(String.format(locale, "%d", 2)));
        }
    }
}
