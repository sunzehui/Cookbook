// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.annapurna.databinding.ActivityMainBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends BaseActivity {

    // Sort modes and category keys live in RecipeFilterHelper.
    private static final int SORT_NEWEST = RecipeFilterHelper.SORT_NEWEST;
    private static final int SORT_AZ = RecipeFilterHelper.SORT_AZ;
    private static final int SORT_QUICKEST = RecipeFilterHelper.SORT_QUICKEST;
    private static final int SORT_FAVORITES = RecipeFilterHelper.SORT_FAVORITES;
    // Shortcut ids declared in AnnapurnaApp; reportShortcutUsed needs the same values.
    private static final String SHORTCUT_ADD_RECIPE = "add_recipe";
    private static final String SHORTCUT_GROCERY_LIST = "grocery_list";

    private ActivityMainBinding binding;
    private RecipeViewModel recipeViewModel;
    private RecipeAdapter recipeAdapter;
    private List<RecipeEntity> fullRecipeList = new ArrayList<>();
    private final List<RecipeEntity> filteredRecipeList = new ArrayList<>();
    private final Random randomPicker = new Random();
    private static final String STATE_SELECTED_CATEGORY = "selected_category";
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_SELECTED_RECIPE_ID = "selected_recipe_id";
    private static final String STATE_ACTIVE_TAB = "active_tab";

    public static final int TAB_RECIPES = 0;
    public static final int TAB_PLANNER = 1;
    public static final int TAB_GROCERY = 2;
    public static final int TAB_PANTRY = 3;
    private static final String TAG_PLANNER = "tab_planner";
    private static final String TAG_GROCERY = "tab_grocery";
    private static final String TAG_PANTRY = "tab_pantry";

    private String selectedCategory = RecipeFilterHelper.CATEGORY_ALL;
    private int selectedLabelId = 0;
    private List<RecipeLabelEntity> allLabels = new ArrayList<>();
    private List<RecipeLabelCrossRef> labelCrossRefs = new ArrayList<>();
    private int currentSortMode = SORT_NEWEST;
    private int selectedRecipeId = -1;
    private int activeTab = TAB_RECIPES;
    private OnBackPressedCallback backToRecipesCallback;
    private boolean twoPane;
    private boolean suppressCategoryAnnouncement;

    private final ActivityResultLauncher<Intent> recipeDetailLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RecipeDetailActivity.RESULT_RECIPE_DELETED && result.getData() != null) {
                    int deletedId = result.getData().getIntExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, -1);
                    handleRecipeDeletedWithUndo(deletedId);
                }
            });

    @Override
    protected void onBeforeCreate() {
        SplashScreen.installSplashScreen(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (savedInstanceState == null) {
            checkBackupReminderOnLaunch();
        }

        currentSortMode = ThemeHelper.getSavedSortMode(this);

        // Restore browsing state across a fold/unfold or rotation resize.
        // Search text is restored before its TextWatcher is registered below,
        // and the category chip before its checked-state listener.
        if (savedInstanceState != null) {
            String savedCategory = savedInstanceState.getString(STATE_SELECTED_CATEGORY);
            if (savedCategory != null) {
                selectedCategory = savedCategory;
            }
            selectedRecipeId = savedInstanceState.getInt(STATE_SELECTED_RECIPE_ID, -1);
            String savedQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
            if (savedQuery != null) {
                binding.etSearch.setText(savedQuery);
                binding.etSearch.setSelection(savedQuery.length());
            }
        }
        selectCategoryChip(selectedCategory);

        int windowWidthDp = getResources().getConfiguration().screenWidthDp;
        twoPane = AdaptiveLayout.isTwoPane(windowWidthDp);
        binding.layoutRecipeDetailPane.setVisibility(twoPane ? View.VISIBLE : View.GONE);
        binding.btnOpenFullRecipe.setOnClickListener(v -> {
            if (selectedRecipeId > 0) {
                launchRecipeDetail(selectedRecipeId);
            }
        });

        binding.rvRecipes.setLayoutManager(
                new GridLayoutManager(this, AdaptiveLayout.recipeGridColumns(windowWidthDp)));
        recipeAdapter = new RecipeAdapter(new RecipeAdapter.OnRecipeClickListener() {
            @Override
            public void onRecipeClick(RecipeEntity recipe) {
                openRecipe(recipe);
            }

            @Override
            public void onFavoriteToggle(RecipeEntity recipe) {
                if (recipeViewModel != null) {
                    recipeViewModel.toggleFavorite(recipe.getId(), recipe.isFavorite());
                    AccessibilityUtils.announce(binding.getRoot(), getString(
                            recipe.isFavorite()
                                    ? R.string.announce_favorite_removed
                                    : R.string.announce_favorite_added,
                            recipe.getName()));
                }
            }
        });
        binding.rvRecipes.setAdapter(recipeAdapter);
        AccessibilityUtils.setHeading(binding.txtGreetingHeader);
        AccessibilityUtils.setHeading(binding.txtEmptyTitle);
        updateThemeToggleDescription();
        updateSortDescription();

        binding.rvRecipes.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 8 && binding.fabAddRecipe.isExtended()) {
                    binding.fabAddRecipe.shrink();
                } else if (dy < -8 && !binding.fabAddRecipe.isExtended()) {
                    binding.fabAddRecipe.extend();
                }
            }
        });

        // Observe LiveData from Room via ViewModel
        recipeViewModel = new ViewModelProvider(this).get(RecipeViewModel.class);
        recipeViewModel.getAllRecipes().observe(this, recipes -> {
            fullRecipeList = recipes != null ? recipes : new ArrayList<>();
            updateCategoryChipCounts();
            rebuildLabelChips();
            filterRecipes(binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
            refreshDetailPane();
        });

        binding.btnClearFilters.setOnClickListener(v -> {
            binding.etSearch.setText("");
            selectedCategory = RecipeFilterHelper.CATEGORY_ALL;
            selectedLabelId = 0;
            suppressCategoryAnnouncement = true;
            binding.chipGroupCategories.check(R.id.chipAll);
            suppressCategoryAnnouncement = false;
            rebuildLabelChips();
            filterRecipes("");
            AccessibilityUtils.announce(
                    binding.getRoot(), getString(R.string.announce_filters_cleared));
            AccessibilityUtils.requestAccessibilityFocus(binding.etSearch);
        });
        binding.btnManageLabels.setOnClickListener(v -> showManageLabelsDialog());
        recipeViewModel.getAllLabels().observe(this, labels -> {
            allLabels = labels != null ? labels : new ArrayList<>();
            if (selectedLabelId > 0 && allLabels.stream().noneMatch(l -> l.getId() == selectedLabelId)) {
                selectedLabelId = 0;
            }
            rebuildLabelChips();
            filterRecipes(currentSearchQuery());
        });
        recipeViewModel.getAllLabelCrossRefs().observe(this, refs -> {
            labelCrossRefs = refs != null ? refs : new ArrayList<>();
            rebuildLabelChips();
            filterRecipes(currentSearchQuery());
        });

        binding.btnClearSearch.setOnClickListener(v -> binding.etSearch.setText(""));
        binding.btnSurpriseMe.setOnClickListener(v -> openRandomRecipe());
        binding.btnSortRecipes.setOnClickListener(this::showSortMenu);

        binding.btnEmptyAddRecipe.setOnClickListener(v -> {
            ShortcutManagerCompat.reportShortcutUsed(this, SHORTCUT_ADD_RECIPE);
            startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
        });
        binding.navRecipes.setOnClickListener(v -> {
            if (activeTab == TAB_RECIPES) {
                binding.rvRecipes.smoothScrollToPosition(0);
            } else {
                selectTab(TAB_RECIPES);
            }
        });
        binding.btnMealPlanner.setOnClickListener(v -> selectTab(TAB_PLANNER));
        binding.btnGrocery.setOnClickListener(v -> {
            ShortcutManagerCompat.reportShortcutUsed(this, SHORTCUT_GROCERY_LIST);
            selectTab(TAB_GROCERY);
        });
        binding.btnPantry.setOnClickListener(v -> selectTab(TAB_PANTRY));
        binding.btnOpenSettings.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));

        backToRecipesCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                selectTab(TAB_RECIPES);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backToRecipesCallback);
        if (savedInstanceState != null) {
            activeTab = savedInstanceState.getInt(STATE_ACTIVE_TAB, TAB_RECIPES);
        }
        selectTab(activeTab);
        handleShortcutIntent(getIntent());

        binding.btnAiRecipe.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, AiRecipeActivity.class)));
        binding.btnThemeToggle.setOnClickListener(v -> {
            int currentMode = ThemeHelper.getSavedAppearance(this);
            int nextMode;
            int modeLabelRes;
            if (currentMode == ThemeHelper.APPEARANCE_LIGHT) {
                nextMode = ThemeHelper.APPEARANCE_DARK;
                modeLabelRes = R.string.theme_mode_dark;
            } else if (currentMode == ThemeHelper.APPEARANCE_DARK) {
                nextMode = ThemeHelper.APPEARANCE_SYSTEM;
                modeLabelRes = R.string.theme_mode_system;
            } else {
                nextMode = ThemeHelper.APPEARANCE_LIGHT;
                modeLabelRes = R.string.theme_mode_light;
            }
            ThemeHelper.saveAppearance(this, nextMode);
            Toast.makeText(this, getString(R.string.toast_switched_theme, getString(modeLabelRes)), Toast.LENGTH_SHORT)
                    .show();
            recreate();
        });

        binding.chipGroupCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            if (checkedId == R.id.chipFavorites) {
                selectedCategory = RecipeFilterHelper.CATEGORY_FAVORITES;
            } else if (checkedId == R.id.chipQuick) {
                selectedCategory = RecipeFilterHelper.CATEGORY_QUICK;
            } else if (checkedId == R.id.chipBreakfast) {
                selectedCategory = RecipeFilterHelper.CATEGORY_BREAKFAST;
            } else if (checkedId == R.id.chipMainCourse) {
                selectedCategory = RecipeFilterHelper.CATEGORY_MAIN_COURSE;
            } else if (checkedId == R.id.chipSweets) {
                selectedCategory = RecipeFilterHelper.CATEGORY_SWEETS;
            } else if (checkedId == R.id.chipSnacks) {
                selectedCategory = RecipeFilterHelper.CATEGORY_SNACKS;
            } else if (checkedId == R.id.chipBeverages) {
                selectedCategory = RecipeFilterHelper.CATEGORY_BEVERAGES;
            } else if (checkedId == R.id.chipSideDish) {
                selectedCategory = RecipeFilterHelper.CATEGORY_SIDE_DISH;
            } else {
                selectedCategory = RecipeFilterHelper.CATEGORY_ALL;
            }
            filterRecipes(
                    binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "",
                    !suppressCategoryAnnouncement);
        });

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.btnClearSearch.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                filterRecipes(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                InputMethodManager imm = getSystemService(InputMethodManager.class);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                }
                v.clearFocus();
                return true;
            }
            return false;
        });
    }

    @Override
    protected void applyWindowInsetsToRoot() {
        if (binding == null) {
            super.applyWindowInsetsToRoot();
            return;
        }
        final int navInitialBottomPadding = binding.bottomNavContainer.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            binding.bottomNavContainer.setPadding(
                    binding.bottomNavContainer.getPaddingLeft(),
                    binding.bottomNavContainer.getPaddingTop(),
                    binding.bottomNavContainer.getPaddingRight(),
                    navInitialBottomPadding + bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Switches the bottom tab in place, keeping each tab's fragment state alive. */
    public void selectTab(int tab) {
        if (tab < TAB_RECIPES || tab > TAB_PANTRY) return;
        boolean changed = activeTab != tab;
        activeTab = tab;
        binding.tabContentContainer.setVisibility(tab == TAB_RECIPES ? View.GONE : View.VISIBLE);

        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        if (tab != TAB_RECIPES) {
            getOrCreateTabFragment(tx, tab);
            for (int i = TAB_PLANNER; i <= TAB_PANTRY; i++) {
                Fragment f = getTabFragment(i);
                if (f == null) continue;
                if (i == tab) tx.show(f);
                else tx.hide(f);
            }
        }
        tx.commitNow();

        updateBottomNavSelection();
        updatePrimaryFab(tab);
        if (backToRecipesCallback != null) {
            backToRecipesCallback.setEnabled(tab != TAB_RECIPES);
        }
        if (changed) {
            AccessibilityUtils.announce(binding.getRoot(), getString(tabLabelRes(tab)));
        }
    }

    /** The FAB belongs to the active tab instead of always offering New Recipe. */
    private void updatePrimaryFab(int tab) {
        if (tab == TAB_PLANNER) {
            binding.fabAddRecipe.setVisibility(View.GONE);
            return;
        }
        binding.fabAddRecipe.setVisibility(View.VISIBLE);
        binding.fabAddRecipe.extend();
        int textRes;
        int descRes;
        int iconRes;
        if (tab == TAB_GROCERY) {
            textRes = R.string.action_new_grocery_item;
            descRes = R.string.desc_new_grocery_item;
            iconRes = R.drawable.ic_grocery_list;
        } else if (tab == TAB_PANTRY) {
            textRes = R.string.action_new_pantry_item;
            descRes = R.string.desc_add_pantry_item;
            iconRes = R.drawable.ic_pantry;
        } else {
            textRes = R.string.action_new_recipe;
            descRes = R.string.desc_new_recipe;
            iconRes = R.drawable.ic_add;
        }
        binding.fabAddRecipe.setText(textRes);
        binding.fabAddRecipe.setContentDescription(getString(descRes));
        binding.fabAddRecipe.setIconResource(iconRes);
        binding.fabAddRecipe.setOnClickListener(v -> {
            if (tab == TAB_GROCERY) {
                Fragment fragment = getTabFragment(TAB_GROCERY);
                if (fragment instanceof GroceryListFragment) {
                    ((GroceryListFragment) fragment).showCreateDialog();
                }
            } else if (tab == TAB_PANTRY) {
                Fragment fragment = getTabFragment(TAB_PANTRY);
                if (fragment instanceof PantryFragment) {
                    ((PantryFragment) fragment).showCreateDialog();
                }
            } else {
                ShortcutManagerCompat.reportShortcutUsed(this, SHORTCUT_ADD_RECIPE);
                startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
            }
        });
    }

    private String tabTag(int tab) {
        if (tab == TAB_PLANNER) return TAG_PLANNER;
        if (tab == TAB_GROCERY) return TAG_GROCERY;
        return TAG_PANTRY;
    }

    private Fragment getTabFragment(int tab) {
        return getSupportFragmentManager().findFragmentByTag(tabTag(tab));
    }

    private void getOrCreateTabFragment(FragmentTransaction tx, int tab) {
        if (getTabFragment(tab) != null) return;
        Fragment fragment;
        if (tab == TAB_PLANNER) fragment = MealPlannerFragment.newInstance(true);
        else if (tab == TAB_GROCERY) fragment = GroceryListFragment.newInstance(true);
        else fragment = PantryFragment.newInstance(true);
        tx.add(R.id.tabContentContainer, fragment, tabTag(tab));
    }

    private int tabLabelRes(int tab) {
        if (tab == TAB_PLANNER) return R.string.nav_planner;
        if (tab == TAB_GROCERY) return R.string.action_grocery;
        if (tab == TAB_PANTRY) return R.string.nav_pantry;
        return R.string.nav_recipes;
    }

    private void updateBottomNavSelection() {
        int activeColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenOnPrimaryContainer);
        int activePill = ThemeHelper.resolveColorAttr(this, R.attr.kitchenPrimaryContainer);
        int inactiveColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextSecondary);
        int[][] tabs = {
                {R.id.navRecipes, R.id.navIconRecipes, R.id.navLabelRecipes},
                {R.id.btnMealPlanner, R.id.navIconPlanner, R.id.navLabelPlanner},
                {R.id.btnGrocery, R.id.navIconGrocery, R.id.navLabelGrocery},
                {R.id.btnPantry, R.id.navIconPantry, R.id.navLabelPantry}
        };
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = i == activeTab;
            View root = binding.getRoot().findViewById(tabs[i][0]);
            View iconPill = binding.getRoot().findViewById(tabs[i][1]);
            TextView label = binding.getRoot().findViewById(tabs[i][2]);
            ImageView icon = (ImageView) ((ViewGroup) iconPill).getChildAt(0);
            root.setSelected(selected);
            iconPill.setBackground(selected ? ContextCompat.getDrawable(this, R.drawable.bg_pill) : null);
            if (selected) {
                iconPill.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activePill));
            }
            icon.setColorFilter(selected ? activeColor : inactiveColor);
            label.setTextColor(selected ? activeColor : inactiveColor);
            label.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private void handleRecipeDeletedWithUndo(int deletedId) {
        if (deletedId <= 0 || recipeViewModel == null)
            return;
        RecipeEntity recipe = RecipeFilterHelper.findRecipeById(fullRecipeList, deletedId);
        if (recipe == null)
            return;
        recipeViewModel.deleteRecipeWithMealPlanSnapshot(recipe, affectedMealPlans -> {
            if (isFinishing() || isDestroyed()) {
                recipeViewModel.cleanupOrphanedMedia();
                return;
            }
            Snackbar.make(
                    binding.getRoot(),
                    getString(R.string.toast_recipe_deleted_undo, recipe.getName()),
                    Snackbar.LENGTH_LONG)
                    .setAnchorView(binding.fabAddRecipe)
                    .setAction(R.string.action_undo,
                            v -> recipeViewModel.restoreRecipeWithMealPlans(recipe, affectedMealPlans))
                    .addCallback(new Snackbar.Callback() {
                        @Override
                        public void onDismissed(Snackbar transientBottomBar, int event) {
                            if (event != DISMISS_EVENT_ACTION && recipeViewModel != null) {
                                recipeViewModel.cleanupOrphanedMedia();
                            }
                        }
                    })
                    .show();
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED_CATEGORY, selectedCategory);
        outState.putInt(STATE_SELECTED_RECIPE_ID, selectedRecipeId);
        outState.putString(STATE_SEARCH_QUERY,
                binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
        outState.putInt(STATE_ACTIVE_TAB, activeTab);
    }

    private void selectCategoryChip(String category) {
        int chipId;
        if (RecipeFilterHelper.CATEGORY_FAVORITES.equals(category)) {
            chipId = R.id.chipFavorites;
        } else if (RecipeFilterHelper.CATEGORY_QUICK.equals(category)) {
            chipId = R.id.chipQuick;
        } else if (RecipeFilterHelper.CATEGORY_BREAKFAST.equals(category)) {
            chipId = R.id.chipBreakfast;
        } else if (RecipeFilterHelper.CATEGORY_MAIN_COURSE.equals(category)) {
            chipId = R.id.chipMainCourse;
        } else if (RecipeFilterHelper.CATEGORY_SWEETS.equals(category)) {
            chipId = R.id.chipSweets;
        } else if (RecipeFilterHelper.CATEGORY_SNACKS.equals(category)) {
            chipId = R.id.chipSnacks;
        } else if (RecipeFilterHelper.CATEGORY_BEVERAGES.equals(category)) {
            chipId = R.id.chipBeverages;
        } else if (RecipeFilterHelper.CATEGORY_SIDE_DISH.equals(category)) {
            chipId = R.id.chipSideDish;
        } else {
            chipId = R.id.chipAll;
        }
        binding.chipGroupCategories.check(chipId);
    }

    /** Expanded windows show the recipe beside the list; compact ones open it. */
    private void openRecipe(RecipeEntity recipe) {
        selectedRecipeId = recipe.getId();
        if (twoPane) {
            showDetailPane(recipe);
        } else {
            launchRecipeDetail(recipe.getId());
        }
    }

    private void launchRecipeDetail(int recipeId) {
        Intent intent = new Intent(MainActivity.this, RecipeDetailActivity.class);
        intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
        recipeDetailLauncher.launch(intent);
    }

    /** Rebinds the detail pane after a resize or a recipe list update. */
    private void refreshDetailPane() {
        if (!twoPane) {
            return;
        }
        RecipeEntity recipe = RecipeFilterHelper.findRecipeById(fullRecipeList, selectedRecipeId);
        if (recipe != null) {
            showDetailPane(recipe);
            return;
        }
        selectedRecipeId = -1;
        binding.cardDetailPaneThumb.setVisibility(View.GONE);
        Glide.with(this).clear(binding.imgDetailPaneThumb);
        binding.txtDetailPaneCategory.setVisibility(View.GONE);
        binding.txtDetailPaneName.setText(R.string.detail_pane_placeholder);
        binding.txtDetailPaneMeta.setText("");
        binding.tvDetailPaneIngredientsLabel.setVisibility(View.GONE);
        binding.txtDetailPaneIngredients.setText("");
        binding.btnOpenFullRecipe.setVisibility(View.GONE);
    }

    private void showDetailPane(RecipeEntity recipe) {
        String thumbUrl = recipe.getThumbnailUrl();
        String videoPath = recipe.getVideoPath();
        boolean isLocalVideo = videoPath != null && !videoPath.trim().isEmpty()
                && LinkParserUtil.SOURCE_LOCAL.equalsIgnoreCase(recipe.getVideoSource())
                && !videoPath.startsWith("http");
        if (thumbUrl != null && !thumbUrl.trim().isEmpty()) {
            binding.cardDetailPaneThumb.setVisibility(View.VISIBLE);
            Glide.with(this).load(thumbUrl.trim()).into(binding.imgDetailPaneThumb);
        } else if (isLocalVideo) {
            binding.cardDetailPaneThumb.setVisibility(View.VISIBLE);
            Glide.with(this).load(android.net.Uri.parse(videoPath)).into(binding.imgDetailPaneThumb);
        } else {
            binding.cardDetailPaneThumb.setVisibility(View.GONE);
            Glide.with(this).clear(binding.imgDetailPaneThumb);
        }

        String category = recipe.getCategory() != null
                ? RecipeAdapter.localizeCategory(this, recipe.getCategory()).trim()
                : "";
        if (!category.isEmpty()) {
            binding.txtDetailPaneCategory.setText(category);
            binding.txtDetailPaneCategory.setVisibility(View.VISIBLE);
        } else {
            binding.txtDetailPaneCategory.setVisibility(View.GONE);
        }

        binding.txtDetailPaneName.setText(recipe.getName());
        List<String> meta = new ArrayList<>();
        if (recipe.getChef() != null && !recipe.getChef().trim().isEmpty()) {
            meta.add(getString(R.string.label_by_chef, recipe.getChef().trim()));
        }
        if (recipe.getPrepTimeMinutes() > 0) {
            meta.add(getString(R.string.meta_prep_mins, recipe.getPrepTimeMinutes()));
        }
        if (recipe.getCookTimeMinutes() > 0) {
            meta.add(getString(R.string.meta_cook_mins, recipe.getCookTimeMinutes()));
        }
        if (recipe.getServings() > 0) {
            meta.add(getString(R.string.meta_servings, recipe.getServings()));
        }
        binding.txtDetailPaneMeta.setText(String.join(" \u2022 ", meta));
        String ingredients = recipe.getIngredients();
        binding.tvDetailPaneIngredientsLabel.setVisibility(View.VISIBLE);
        binding.txtDetailPaneIngredients.setText(
                ingredients != null && !ingredients.trim().isEmpty()
                        ? ingredients.trim()
                        : getString(R.string.empty_ingredients_placeholder));
        binding.btnOpenFullRecipe.setVisibility(View.VISIBLE);
    }

    private void showSortMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, SORT_NEWEST, 0, R.string.sort_newest);
        menu.add(0, SORT_AZ, 1, R.string.sort_az);
        menu.add(0, SORT_QUICKEST, 2, R.string.sort_quickest);
        menu.add(0, SORT_FAVORITES, 3, R.string.sort_favorites);
        menu.setGroupCheckable(0, true, true);
        MenuItem selectedItem = menu.findItem(currentSortMode);
        if (selectedItem == null) {
            selectedItem = menu.findItem(SORT_NEWEST);
        }
        if (selectedItem != null) {
            selectedItem.setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            currentSortMode = item.getItemId();
            ThemeHelper.saveSortMode(this, currentSortMode);
            item.setChecked(true);
            updateSortDescription();
            filterRecipes(binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_sort_changed, getString(sortLabelRes(currentSortMode))));
            return true;
        });
        popup.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateGreetingHeader();
    }

    private void updateGreetingHeader() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting;

        if (hour >= 4 && hour < 12) {
            greeting = getString(R.string.good_morning);
        } else if (hour >= 12 && hour < 17) {
            greeting = getString(R.string.good_afternoon);
        } else if (hour >= 17 && hour < 22) {
            greeting = getString(R.string.good_evening);
        } else {
            greeting = getString(R.string.good_night);
        }

        binding.txtGreetingHeader.setText(getString(R.string.greeting_chef, greeting));
    }

    private int sortLabelRes(int sortMode) {
        switch (sortMode) {
            case SORT_AZ:
                return R.string.sort_az;
            case SORT_QUICKEST:
                return R.string.sort_quickest;
            case SORT_FAVORITES:
                return R.string.sort_favorites;
            case SORT_NEWEST:
            default:
                return R.string.sort_newest;
        }
    }

    private void updateSortDescription() {
        binding.btnSortRecipes.setContentDescription(getString(
                R.string.desc_sort_recipes_current, getString(sortLabelRes(currentSortMode))));
    }

    private void updateThemeToggleDescription() {
        int mode = ThemeHelper.getSavedAppearance(this);
        int labelRes = mode == ThemeHelper.APPEARANCE_LIGHT
                ? R.string.theme_mode_light
                : mode == ThemeHelper.APPEARANCE_DARK
                        ? R.string.theme_mode_dark
                        : R.string.theme_mode_system;
        binding.btnThemeToggle.setContentDescription(
                getString(R.string.desc_theme_current, getString(labelRes)));
    }

    private void filterRecipes(String query) {
        filterRecipes(query, false);
    }

    private void filterRecipes(String query, boolean announceResults) {
        List<RecipeEntity> filtered = RecipeFilterHelper.filterRecipes(
                fullRecipeList, query, selectedCategory, selectedLabelId,
                labelCrossRefs, allLabels, currentSortMode, Locale.getDefault());
        filteredRecipeList.clear();
        filteredRecipeList.addAll(filtered);
        recipeAdapter.submitList(filtered);
        updateRecipeListVisibility(filtered);
        if (announceResults) {
            AccessibilityUtils.announce(binding.getRoot(), getResources().getQuantityString(
                    R.plurals.announce_recipe_results_plurals, filtered.size(), filtered.size()));
        }
    }

    private String currentSearchQuery() {
        return binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "";
    }

    private void rebuildLabelChips() {
        binding.chipGroupLabels.removeAllViews();

        // Show total recipe count for All Labels.
        addLabelChip(0, getString(R.string.cat_with_count,
                getString(R.string.cat_all_labels), fullRecipeList.size()));

        // Show recipe count for each individual label.
        for (RecipeLabelEntity label : allLabels) {
            String name = label.getName() != null ? label.getName() : "";

            int count = RecipeLabelUtil.countRecipesForLabel(
                    label.getId(), labelCrossRefs);

            addLabelChip(label.getId(),
                    getString(R.string.cat_with_count, name, count));
        }
    }

    private void addLabelChip(int labelId, String text) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(labelId == selectedLabelId);
        chip.setChipCornerRadius(12f * getResources().getDisplayMetrics().density);
        chip.setOnClickListener(v -> {
            selectedLabelId = labelId;
            rebuildLabelChips();
            filterRecipes(currentSearchQuery());
        });
        binding.chipGroupLabels.addView(chip);
    }

    private void showManageLabelsDialog() {
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.action_add_label));
        for (RecipeLabelEntity label : allLabels) items.add(label.getName());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_manage_labels)
                .setItems(items.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which == 0) {
                        showLabelNameDialog(R.string.dialog_add_label_title, "",
                                name -> recipeViewModel.createLabel(name));
                    } else {
                        showLabelActionsDialog(allLabels.get(which - 1));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showLabelActionsDialog(RecipeLabelEntity label) {
        CharSequence[] actions = {getString(R.string.action_rename), getString(R.string.action_delete)};
        new MaterialAlertDialogBuilder(this)
                .setTitle(label.getName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showLabelNameDialog(R.string.dialog_rename_label_title, label.getName(),
                                name -> recipeViewModel.renameLabel(label.getId(), name));
                    } else {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.dialog_delete_label_title)
                                .setMessage(getString(R.string.dialog_delete_label_message, label.getName()))
                                .setPositiveButton(R.string.action_delete,
                                        (d, w) -> recipeViewModel.deleteLabel(label.getId()))
                                .setNegativeButton(R.string.action_cancel, null)
                                .show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private interface LabelNameCallback { void onName(String name); }

    private void showLabelNameDialog(@StringRes int titleRes, String initial, LabelNameCallback callback) {
        EditText input = new EditText(this);
        input.setHint(R.string.hint_label_name);
        input.setText(initial);
        input.setSelection(input.getText().length());
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);
        new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setView(input)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String name = RecipeLabelUtil.normalizeName(input.getText().toString());
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.toast_label_name_required, Toast.LENGTH_SHORT).show();
                    } else {
                        callback.onName(name);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openRandomRecipe() {
        List<RecipeEntity> pool = !filteredRecipeList.isEmpty() ? filteredRecipeList : fullRecipeList;
        if (pool.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_recipes_add_first, Toast.LENGTH_SHORT).show();
            return;
        }
        RecipeEntity picked = pool.get(randomPicker.nextInt(pool.size()));
        Toast.makeText(this, getString(R.string.toast_surprise_recipe, picked.getName()), Toast.LENGTH_SHORT).show();
        openRecipe(picked);
    }

    static boolean matchesCategory(RecipeEntity recipe, String category) {
        return RecipeFilterHelper.matchesCategory(recipe, category);
    }

    static int countRecipesForCategory(List<RecipeEntity> recipes, String category) {
        return RecipeFilterHelper.countForCategory(recipes, category);
    }

    private void updateCategoryChipCounts() {
        updateCategoryChipLabel(binding.chipAll, RecipeFilterHelper.CATEGORY_ALL, R.string.cat_all);
        updateCategoryChipLabel(binding.chipFavorites, RecipeFilterHelper.CATEGORY_FAVORITES, R.string.cat_favorites);
        updateCategoryChipLabel(binding.chipQuick, RecipeFilterHelper.CATEGORY_QUICK, R.string.cat_quick);
        updateCategoryChipLabel(binding.chipBreakfast, RecipeFilterHelper.CATEGORY_BREAKFAST, R.string.cat_breakfast);
        updateCategoryChipLabel(binding.chipMainCourse, RecipeFilterHelper.CATEGORY_MAIN_COURSE, R.string.cat_main_course);
        updateCategoryChipLabel(binding.chipSweets, RecipeFilterHelper.CATEGORY_SWEETS, R.string.cat_sweets);
        updateCategoryChipLabel(binding.chipSnacks, RecipeFilterHelper.CATEGORY_SNACKS, R.string.cat_snacks);
        updateCategoryChipLabel(binding.chipBeverages, RecipeFilterHelper.CATEGORY_BEVERAGES, R.string.cat_beverages);
        updateCategoryChipLabel(binding.chipSideDish, RecipeFilterHelper.CATEGORY_SIDE_DISH, R.string.cat_side_dish);
    }

    private void updateCategoryChipLabel(Chip chip, String categoryKey, @StringRes int labelRes) {
        int count = countRecipesForCategory(fullRecipeList, categoryKey);
        chip.setText(getString(R.string.cat_with_count, getString(labelRes), count));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShortcutIntent(intent);
    }

    /**
     * Launch-time backup reminder check (#109). Re-arms the alarm (alarms do
     * not survive a reboot) and, if a reminder is due, shows it in the app so
     * it still reaches users who have not granted notification permission.
     */
    private void checkBackupReminderOnLaunch() {
        long now = System.currentTimeMillis();
        BackupReminderHelper.ensureBaseline(this, now);
        if (BackupReminderHelper.shouldShowNow(this, now)) {
            BackupReminderHelper.markShown(this, now);
            BackupReminderReceiver.schedule(this);
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.dialog_backup_reminder_title)
                    .setMessage(R.string.dialog_backup_reminder_message)
                    .setPositiveButton(R.string.action_backup_now, (dialog, which) ->
                            startActivity(new Intent(MainActivity.this, SettingsActivity.class)))
                    .setNegativeButton(R.string.action_backup_reminder_later, null)
                    .show();
        } else {
            BackupReminderReceiver.schedule(this);
        }
    }

    private void handleShortcutIntent(Intent intent) {
        if (intent == null)
            return;
        String action = intent.getAction();
        if (AnnapurnaApp.ACTION_SHORTCUT_ADD_RECIPE.equals(action)) {
            intent.setAction(null);
            ShortcutManagerCompat.reportShortcutUsed(this, SHORTCUT_ADD_RECIPE);
            startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
        } else if (AnnapurnaApp.ACTION_SHORTCUT_GROCERY.equals(action)) {
            intent.setAction(null);
            ShortcutManagerCompat.reportShortcutUsed(this, SHORTCUT_GROCERY_LIST);
            selectTab(TAB_GROCERY);
        }
    }

    private void updateRecipeListVisibility(List<RecipeEntity> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            binding.rvRecipes.setVisibility(View.GONE);
            binding.layoutEmptyState.setVisibility(View.VISIBLE);
            boolean hasAnyRecipes = !fullRecipeList.isEmpty();
            binding.txtEmptyTitle.setText(hasAnyRecipes ? R.string.empty_filtered_title : R.string.empty_recipes_title);
            binding.txtEmptySubtitle
                    .setText(hasAnyRecipes ? R.string.empty_filtered_subtitle : R.string.empty_recipes_subtitle);
            binding.btnEmptyAddRecipe.setVisibility(hasAnyRecipes ? View.GONE : View.VISIBLE);
            binding.btnClearFilters.setVisibility(hasAnyRecipes ? View.VISIBLE : View.GONE);
        } else {
            binding.rvRecipes.setVisibility(View.VISIBLE);
            binding.layoutEmptyState.setVisibility(View.GONE);
        }
    }
}
