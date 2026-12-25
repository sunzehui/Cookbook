// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.IdlingRegistry;
import androidx.test.espresso.IdlingResource;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertTrue;

/**
 * Instrumented tests for the core user flows: launching the app, searching,
 * and navigating from the home screen to the add-recipe, grocery list,
 * meal planner, and settings screens, plus entering cooking mode for a
 * seeded recipe.
 *
 * <p>Room-backed screens load asynchronously, so the two tests that depend
 * on database content wait on a condition-based {@link IdlingResource}
 * instead of sleeping.
 */
@RunWith(AndroidJUnit4.class)
public class CoreFlowsUiTest {

    @Before
    public void setUp() {
        // Grant before launching any activity so the POST_NOTIFICATIONS
        // system dialog can never steal window focus from Espresso.
        UiTestSetup.grantNotificationPermission();
    }

    @Test
    public void mainActivity_searchAcceptsTextAndClearButtonClearsIt() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.etSearch)).check(matches(isDisplayed()));
            onView(withId(R.id.btnClearSearch)).check(matches(not(isDisplayed())));

            onView(withId(R.id.etSearch)).perform(replaceText("Dal"), closeSoftKeyboard());
            onView(withId(R.id.etSearch)).check(matches(withText("Dal")));
            onView(withId(R.id.btnClearSearch)).check(matches(isDisplayed()));

            onView(withId(R.id.btnClearSearch)).perform(click());
            onView(withId(R.id.etSearch)).check(matches(withText("")));
            onView(withId(R.id.btnClearSearch)).check(matches(not(isDisplayed())));
        }
    }

    @Test
    public void mainActivity_categoryChipCanBeSelected() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.chipAll)).check(matches(isChecked()));
            onView(withId(R.id.chipFavorites)).perform(click());
            onView(withId(R.id.chipFavorites)).check(matches(isChecked()));
            onView(withId(R.id.chipAll)).perform(click());
            onView(withId(R.id.chipAll)).check(matches(isChecked()));
        }
    }

    @Test
    public void mainActivity_addRecipeFabOpensAddRecipeScreen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.fabAddRecipe)).perform(click());
            onView(withId(R.id.txtAddRecipeTitle)).check(matches(isDisplayed()));
            onView(withId(R.id.editRecipeName)).check(matches(isDisplayed()));

            onView(withId(R.id.editRecipeName))
                    .perform(replaceText("Test Dal"), closeSoftKeyboard());
            onView(withId(R.id.editRecipeName)).check(matches(withText("Test Dal")));
        }
    }

    @Test
    public void mainActivity_groceryButtonOpensGroceryListScreen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnGrocery)).perform(click());
            onView(withId(R.id.etAddGroceryItem)).check(matches(isDisplayed()));
            onView(withId(R.id.btnAddGroceryItem)).check(matches(isDisplayed()));
            onView(withId(R.id.tvProgressCount)).check(matches(isDisplayed()));

            // On API 26 the input is auto-focused with the IME open, so a
            // bare pressBack() would only dismiss the keyboard and stay on
            // this screen. Close it first so back navigates home.
            onView(withId(R.id.etAddGroceryItem)).perform(closeSoftKeyboard());
            pressBack();
            onView(withId(R.id.etSearch)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void mainActivity_mealPlannerButtonOpensMealPlannerScreen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnMealPlanner)).perform(click());
            onView(withId(R.id.cgDaysOfWeek)).check(matches(isDisplayed()));
            onView(withId(R.id.tvSelectedDayHeader)).check(matches(isDisplayed()));

            pressBack();
            onView(withId(R.id.etSearch)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void mainActivity_settingsButtonOpensSettingsScreen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnOpenSettings)).perform(click());
            onView(withId(R.id.rgAppearance)).check(matches(isDisplayed()));

            pressBack();
            onView(withId(R.id.etSearch)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void mainActivity_pantryButtonOpensPantryScreen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnPantry)).perform(click());
            onView(withId(R.id.tvPantryTitle)).check(matches(isDisplayed()));
            onView(withId(R.id.btnPantryAdd)).check(matches(isDisplayed()));

            pressBack();
            onView(withId(R.id.etSearch)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void groceryList_addingItemShowsItInList() throws Exception {
        String itemName = "Ui Test Milk " + System.currentTimeMillis();
        try (ActivityScenario<GroceryListActivity> scenario =
                     ActivityScenario.launch(GroceryListActivity.class)) {
            onView(withId(R.id.etAddGroceryItem))
                    .perform(replaceText(itemName), closeSoftKeyboard());
            onView(withId(R.id.btnAddGroceryItem)).perform(click());

            // The insert runs on a background executor and the list is
            // refreshed from Room, so wait until the row is actually shown.
            waitForViewText(scenario, itemName);
            onView(withText(itemName)).check(matches(isDisplayed()));
            onView(withId(R.id.etAddGroceryItem)).check(matches(withText("")));
        } finally {
            deleteGroceryItemsNamed(itemName);
        }
    }

    @Test
    public void recipeDetail_cookingModeOpensStepsAndExits() throws Exception {
        String recipeName = "Ui Test Recipe " + System.currentTimeMillis();
        long recipeId = seedRecipe(recipeName);
        assertTrue("seeded recipe should have an id", recipeId > 0);
        try {
            Context context = ApplicationProvider.getApplicationContext();
            Intent intent = new Intent(context, RecipeDetailActivity.class);
            intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, (int) recipeId);
            try (ActivityScenario<RecipeDetailActivity> scenario = ActivityScenario.launch(intent)) {
                // The recipe is loaded from Room via LiveData.
                waitForViewText(scenario, recipeName);
                onView(withId(R.id.txtDetailTitle)).check(matches(withText(recipeName)));

                onView(withId(R.id.btnCookingMode)).perform(scrollTo(), click());
                onView(withId(R.id.cookingMode)).check(matches(isDisplayed()));
                onView(withId(R.id.txtCookingStepBody))
                        .check(matches(withText(containsString("Heat the pan"))));

                onView(withId(R.id.btnCookingNext)).perform(click());
                onView(withId(R.id.txtCookingStepBody))
                        .check(matches(withText(containsString("Serve hot"))));

                onView(withId(R.id.btnCookingPrev)).perform(click());
                onView(withId(R.id.txtCookingStepBody))
                        .check(matches(withText(containsString("Heat the pan"))));

                onView(withId(R.id.btnExitCookingMode)).perform(click());
                onView(withId(R.id.cookingMode)).check(matches(not(isDisplayed())));
            }
        } finally {
            deleteRecipe((int) recipeId);
        }
    }

    // --- Seeding / cleanup helpers -------------------------------------------

    private long seedRecipe(String name) throws InterruptedException {
        RecipeEntity recipe = new RecipeEntity(name, "Ui Test Chef", "Main Course", "");
        recipe.setIngredients("1 cup Water\nSalt to taste");
        recipe.setInstructions("Heat the pan over medium flame.\nServe hot.");
        recipe.setServings(2);
        AtomicLong insertedId = new AtomicLong(-1);
        runOnBackgroundThread(() -> insertedId.set(
                database().recipeDao().insertRecipe(recipe)));
        return insertedId.get();
    }

    private void deleteRecipe(int recipeId) throws InterruptedException {
        runOnBackgroundThread(() ->
                database().recipeDao().deleteRecipesByIds(Collections.singletonList(recipeId)));
    }

    private void deleteGroceryItemsNamed(String itemName) throws InterruptedException {
        runOnBackgroundThread(() -> {
            for (GroceryItemEntity item : database().groceryDao().getAllGroceryItemsList()) {
                if (itemName.equals(item.getName())) {
                    database().groceryDao().deleteGroceryItem(item);
                }
            }
        });
    }

    private AppDatabase database() {
        return AppDatabase.getInstance(ApplicationProvider.getApplicationContext());
    }

    /** Room forbids main-thread queries; run the work and wait for it to finish. */
    private void runOnBackgroundThread(Runnable work) throws InterruptedException {
        Thread thread = new Thread(work);
        thread.start();
        thread.join();
    }

    // --- Waiting for asynchronous (Room/LiveData) UI updates ------------------

    /**
     * Blocks Espresso until a {@link TextView} showing {@code text} exists in
     * the launched activity's hierarchy.
     */
    private <A extends Activity> void waitForViewText(
            ActivityScenario<A> scenario, String text) {
        AtomicReference<Activity> activityRef = new AtomicReference<>();
        scenario.onActivity(activityRef::set);
        IdlingResource resource = new ConditionIdlingResource(
                "view text: " + text,
                () -> {
                    Activity activity = activityRef.get();
                    return activity != null
                            && activity.getWindow() != null
                            && hierarchyContainsText(
                                    activity.getWindow().getDecorView(), text);
                });
        IdlingRegistry.getInstance().register(resource);
        try {
            // Any Espresso interaction waits for registered idling resources.
            onView(withId(android.R.id.content)).check(matches(isDisplayed()));
        } finally {
            IdlingRegistry.getInstance().unregister(resource);
        }
    }

    private boolean hierarchyContainsText(View view, String text) {
        try {
            // EditText is excluded so a not-yet-cleared input field cannot
            // satisfy the wait before the saved row is actually shown.
            if (view instanceof TextView && !(view instanceof EditText)
                    && text.equals(String.valueOf(((TextView) view).getText()))) {
                return true;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (hierarchyContainsText(group.getChildAt(i), text)) {
                        return true;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // The hierarchy is being rebuilt on the UI thread; retry on the
            // next idle check.
            return false;
        }
        return false;
    }

    /** Idling resource that is idle once an arbitrary condition holds. */
    private static final class ConditionIdlingResource implements IdlingResource {

        interface Condition {
            boolean isMet();
        }

        private final String name;
        private final Condition condition;
        private ResourceCallback callback;

        ConditionIdlingResource(String name, Condition condition) {
            this.name = name;
            this.condition = condition;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public boolean isIdleNow() {
            boolean idle = condition.isMet();
            if (idle && callback != null) {
                callback.onTransitionToIdle();
            }
            return idle;
        }

        @Override
        public void registerIdleTransitionCallback(ResourceCallback callback) {
            this.callback = callback;
        }
    }
}
