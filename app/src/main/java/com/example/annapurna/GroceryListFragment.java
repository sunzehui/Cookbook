// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.annapurna.databinding.ActivityGroceryListBinding;
import com.example.annapurna.databinding.DialogGroceryCreateBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;

public class GroceryListFragment extends Fragment {

    public static final String ARG_IN_TAB_MODE = "arg_in_tab_mode";

    public static GroceryListFragment newInstance(boolean inTabMode) {
        GroceryListFragment fragment = new GroceryListFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IN_TAB_MODE, inTabMode);
        fragment.setArguments(args);
        return fragment;
    }

    private boolean isActivityUnavailable() {
        return !isAdded() || requireActivity().isFinishing() || requireActivity().isDestroyed();
    }


    static final int SORT_DEFAULT = GroceryGroupingHelper.SORT_DEFAULT;
    static final int SORT_AZ = GroceryGroupingHelper.SORT_AZ;
    private static final String MIME_TEXT_PLAIN = "text/plain";
    private static final String STATE_SORT_MODE = "state_sort_mode";

    private ActivityGroceryListBinding binding;
    private GroceryAdapter groceryAdapter;
    private List<GroceryItemEntity> currentGroceryItems = new ArrayList<>();
    private int currentSortMode = SORT_DEFAULT;
    private AppDatabase db;
    private ExecutorService diskExecutor;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            currentSortMode = savedInstanceState.getInt(STATE_SORT_MODE, SORT_DEFAULT);
        }
        binding = ActivityGroceryListBinding.inflate(inflater, container, false);

        db = AppDatabase.getInstance(requireContext().getApplicationContext());
        diskExecutor = ((AnnapurnaApp) requireActivity().getApplication()).getDiskIOExecutor();

        binding.btnGroceryBack.setOnClickListener(v -> requireActivity().finish());
        AccessibilityUtils.setHeading(binding.tvProgressTitle);
        updateSortDescription();

        binding.rvGroceryList.setLayoutManager(new LinearLayoutManager(requireContext()));
        groceryAdapter = new GroceryAdapter(new GroceryAdapter.OnGroceryItemClickListener() {
            @Override
            public void onItemCheckChanged(GroceryItemEntity item, boolean isChecked) {
                diskExecutor.execute(() -> db.groceryDao().updatePurchasedStatus(item.getId(), isChecked));
                AccessibilityUtils.announce(binding.getRoot(), getString(
                        isChecked
                                ? R.string.announce_grocery_purchased
                                : R.string.announce_grocery_not_purchased,
                        item.getName()));
            }

            @Override
            public void onItemDeleted(GroceryItemEntity item) {
                deleteGroceryItemWithUndo(item);
            }
        });
        binding.rvGroceryList.setAdapter(groceryAdapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                0,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public boolean onMove(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    @NonNull RecyclerView.ViewHolder target
            ) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    List<GroceryItemEntity> items = groceryAdapter.getCurrentList();
                    if (pos < items.size()) {
                        deleteGroceryItemWithUndo(items.get(pos));
                    }
                }
            }
        }).attachToRecyclerView(binding.rvGroceryList);

        binding.btnAddGroceryItem.setOnClickListener(v -> addManualGroceryItem());
        binding.etAddGroceryItem.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addManualGroceryItem();
                return true;
            }
            return false;
        });
        binding.btnSortGrocery.setOnClickListener(this::showSortMenu);
        binding.btnClearPurchased.setOnClickListener(v -> clearPurchasedItems());
        binding.btnCopyGrocery.setOnClickListener(v -> copyGroceryList());
        binding.btnShareGrocery.setOnClickListener(v -> shareGroceryList());
        binding.btnClearAll.setOnClickListener(v -> clearAllItems());
        binding.btnCheckPantry.setOnClickListener(v -> checkPantryItems());
        binding.btnManagePantry.setOnClickListener(v -> openPantryScreen());

        observeGroceryItems();
    
        Bundle args = getArguments();
        if (args != null && args.getBoolean(ARG_IN_TAB_MODE)) {
            binding.btnGroceryBack.setVisibility(View.GONE);
        }
        return binding.getRoot();
}

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SORT_MODE, currentSortMode);
    }

    private void deleteGroceryItemWithUndo(GroceryItemEntity item) {
        diskExecutor.execute(() -> db.groceryDao().deleteGroceryItem(item));
        Snackbar.make(
                binding.getRoot(),
                getString(R.string.toast_grocery_item_removed, item.getName()),
                Snackbar.LENGTH_LONG
        )
                .setAction(R.string.action_undo, v ->
                        diskExecutor.execute(() -> db.groceryDao().insertGroceryItem(item)))
                .show();
    }

    private void observeGroceryItems() {
        db.groceryDao().getAllGroceryItems().observe(getViewLifecycleOwner(), items -> {
            currentGroceryItems = items != null ? items : new ArrayList<>();
            applySortAndSubmitList();

            int total = currentGroceryItems.size();
            int purchased = GroceryGroupingHelper.countPurchased(currentGroceryItems);

            String progressText = getResources().getQuantityString(
                    R.plurals.grocery_progress_count_plurals, total, purchased, total);
            binding.tvProgressCount.setText(progressText);
            binding.tvProgressCount.setContentDescription(
                    getString(R.string.desc_grocery_progress, progressText));
            binding.pbGroceryProgress.setMax(total > 0 ? total : 1);
            binding.pbGroceryProgress.setProgress(purchased);

            if (total == 0) {
                binding.rvGroceryList.setVisibility(View.GONE);
                binding.layoutGroceryEmpty.setVisibility(View.VISIBLE);
            } else {
                binding.rvGroceryList.setVisibility(View.VISIBLE);
                binding.layoutGroceryEmpty.setVisibility(View.GONE);
            }
        });
    }

    private void showSortMenu(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        Menu menu = popup.getMenu();
        menu.add(0, SORT_DEFAULT, 0, R.string.sort_grocery_default);
        menu.add(0, SORT_AZ, 1, R.string.sort_az);
        menu.setGroupCheckable(0, true, true);
        MenuItem selectedItem = menu.findItem(currentSortMode);
        if (selectedItem == null) {
            selectedItem = menu.findItem(SORT_DEFAULT);
        }
        if (selectedItem != null) {
            selectedItem.setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            currentSortMode = item.getItemId();
            item.setChecked(true);
            updateSortDescription();
            applySortAndSubmitList();
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_sort_changed, getString(sortLabelRes(currentSortMode))));
            return true;
        });
        popup.show();
    }

    private int sortLabelRes(int sortMode) {
        return sortMode == SORT_AZ ? R.string.sort_az : R.string.sort_grocery_default;
    }

    private void updateSortDescription() {
        binding.btnSortGrocery.setContentDescription(getString(
                R.string.desc_sort_grocery_current, getString(sortLabelRes(currentSortMode))));
    }

    private void applySortAndSubmitList() {
        groceryAdapter.submitList(sortGroceryItems(currentGroceryItems, currentSortMode));
    }

    static List<GroceryItemEntity> sortGroceryItems(List<GroceryItemEntity> items, int sortMode) {
        return GroceryGroupingHelper.sortGroceryItems(items, sortMode);
    }

    private void addManualGroceryItem() {
        String name = binding.etAddGroceryItem.getText() != null
                ? binding.etAddGroceryItem.getText().toString().trim()
                : "";
        if (name.isEmpty()) {
            Toast.makeText(requireContext(), R.string.toast_enter_item_name, Toast.LENGTH_SHORT).show();
            return;
        }

        diskExecutor.execute(() -> {
            if (GroceryGroupingHelper.hasUnpurchasedDuplicate(
                    db.groceryDao().getAllGroceryItemsList(), name)) {
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        Toast.makeText(requireContext(), R.string.toast_item_already_in_list, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            GroceryItemEntity newItem = new GroceryItemEntity(name, getString(R.string.source_manual_add));
            db.groceryDao().insertGroceryItem(newItem);
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    binding.etAddGroceryItem.setText("");
                    Toast.makeText(requireContext(), R.string.toast_item_added, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void clearPurchasedItems() {
        diskExecutor.execute(() -> {
            List<GroceryItemEntity> clearedItems =
                    snapshotPurchasedItems(db.groceryDao().getAllGroceryItemsList());
            if (!clearedItems.isEmpty()) {
                db.groceryDao().deletePurchasedItems();
            }
            requireActivity().runOnUiThread(() -> {
                if (isActivityUnavailable()) {
                    return;
                }
                if (clearedItems.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.toast_cleared_purchased, Toast.LENGTH_SHORT).show();
                    return;
                }
                Snackbar.make(
                        binding.getRoot(),
                        R.string.toast_cleared_purchased,
                        Snackbar.LENGTH_LONG
                )
                        .setAction(R.string.action_undo, v ->
                                diskExecutor.execute(() ->
                                        db.groceryDao().insertGroceryItems(clearedItems)))
                        .show();
            });
        });
    }

    static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        return GroceryGroupingHelper.snapshotPurchasedItems(items);
    }

    private void clearAllItems() {
        if (currentGroceryItems.isEmpty()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_clear_grocery_title)
                .setMessage(R.string.dialog_clear_grocery_message)
                .setPositiveButton(R.string.action_clear_all, (dialog, which) -> diskExecutor.execute(() -> {
                    db.groceryDao().deleteAllGroceryItems();
                    requireActivity().runOnUiThread(() -> {
                        if (!isActivityUnavailable()) {
                            Toast.makeText(requireContext(), R.string.toast_shopping_list_cleared, Toast.LENGTH_SHORT).show();
                        }
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void checkPantryItems() {
        diskExecutor.execute(() -> {
            List<PantryItemEntity> pantryItems = db.pantryDao().getAvailablePantryItemsList();
            if (pantryItems.isEmpty()) {
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        Toast.makeText(requireContext(), R.string.toast_no_pantry_items, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            List<Integer> matchedIds = GroceryGroupingHelper.pantryMatchIds(
                    db.groceryDao().getAllGroceryItemsList(), pantryItems);
            for (int matchedId : matchedIds) {
                db.groceryDao().updatePurchasedStatus(matchedId, true);
            }
            int matched = matchedIds.size();

            final int count = matched;
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    String msg = getResources().getQuantityString(
                            R.plurals.toast_matched_pantry_plurals, count, count);
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String buildGroceryListBody() {
        return RecipeScalerUtil.formatGroceryShareBody(
                GroceryGroupingHelper.unpurchasedNames(
                        sortGroceryItems(currentGroceryItems, currentSortMode)),
                getString(R.string.title_grocery_list),
                getString(R.string.share_footer)
        );
    }

    private void copyGroceryList() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(requireContext(), R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard =
                (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(requireContext(), R.string.toast_grocery_copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(
                getString(R.string.title_grocery_list), body));
        Toast.makeText(requireContext(), R.string.toast_grocery_copied, Toast.LENGTH_SHORT).show();
    }

    private void shareGroceryList() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(requireContext(), R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType(MIME_TEXT_PLAIN);
        shareIntent.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_grocery_chooser)));
    }

    private void openPantryScreen() {
        Bundle args = getArguments();
        if (args != null && args.getBoolean(ARG_IN_TAB_MODE)
                && requireActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).selectTab(MainActivity.TAB_PANTRY);
        } else {
            startActivity(new Intent(requireContext(), PantryActivity.class));
        }
    }

    /** Dedicated creation window opened from the host activity's context-aware FAB. */
    public void showCreateDialog() {
        if (!isAdded()) return;
        DialogGroceryCreateBinding dialog = DialogGroceryCreateBinding.inflate(getLayoutInflater());
        final List<RecipeEntity>[] recipesHolder = new List[]{new ArrayList<>()};
        final String[] selectedRecipe = {""};

        dialog.chipGroupGroceryMode.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int id = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            dialog.layoutGroceryManual.setVisibility(
                    id == R.id.chipGroceryManual ? View.VISIBLE : View.GONE);
            dialog.layoutGroceryRecipe.setVisibility(
                    id == R.id.chipGroceryRecipe ? View.VISIBLE : View.GONE);
            dialog.layoutGroceryPantry.setVisibility(
                    id == R.id.chipGroceryPantry ? View.VISIBLE : View.GONE);
            if (id == R.id.chipGroceryRecipe) {
                loadRecipesForCreateDialog(dialog, recipesHolder, selectedRecipe);
            } else if (id == R.id.chipGroceryPantry) {
                loadPantryForCreateDialog(dialog);
            }
        });

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_new_grocery_item)
                .setView(dialog.getRoot())
                .setPositiveButton(R.string.action_add, (d, which) ->
                        submitCreateDialog(dialog, selectedRecipe[0]))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void loadRecipesForCreateDialog(DialogGroceryCreateBinding dialog,
                                            List<RecipeEntity>[] recipesHolder,
                                            String[] selectedRecipe) {
        diskExecutor.execute(() -> {
            List<RecipeEntity> recipes = db.recipeDao().getAllRecipesList();
            requireActivity().runOnUiThread(() -> {
                if (isActivityUnavailable()) return;
                recipesHolder[0] = recipes;
                dialog.btnChooseGroceryRecipe.setOnClickListener(v -> {
                    if (recipes.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.toast_no_recipes_add_first,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String[] names = new String[recipes.size()];
                    for (int i = 0; i < recipes.size(); i++) names[i] = recipes.get(i).getName();
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.grocery_create_select_recipe)
                            .setItems(names, (picker, which) -> {
                                RecipeEntity recipe = recipes.get(which);
                                selectedRecipe[0] = recipe.getName();
                                dialog.btnChooseGroceryRecipe.setText(recipe.getName());
                                renderIngredientCheckboxes(dialog, recipe);
                            })
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                });
            });
        });
    }

    private void renderIngredientCheckboxes(DialogGroceryCreateBinding dialog, RecipeEntity recipe) {
        dialog.layoutGroceryRecipeIngredients.removeAllViews();
        for (String line : parseIngredientLines(recipe.getIngredients())) {
            CheckBox box = new CheckBox(requireContext());
            box.setText(line);
            box.setTag(line);
            box.setChecked(true);
            dialog.layoutGroceryRecipeIngredients.addView(box);
        }
    }

    /** Splits a recipe's ingredient text into clean, deduplicated lines. */
    static List<String> parseIngredientLines(String ingredients) {
        List<String> lines = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (ingredients == null) return lines;
        for (String raw : ingredients.split("\n|,")) {
            String clean = raw.trim().replaceAll("^[•\\-\\*]\\s*", "").trim();
            if (!clean.isEmpty() && seen.add(clean.toLowerCase(Locale.ROOT))) {
                lines.add(clean);
            }
        }
        return lines;
    }

    private void loadPantryForCreateDialog(DialogGroceryCreateBinding dialog) {
        if (dialog.layoutGroceryPantryItems.getChildCount() > 0) return;
        diskExecutor.execute(() -> {
            List<PantryItemEntity> items = db.pantryDao().getAvailablePantryItemsList();
            requireActivity().runOnUiThread(() -> {
                if (isActivityUnavailable()) return;
                dialog.layoutGroceryPantryItems.removeAllViews();
                if (items.isEmpty()) {
                    TextView empty = new TextView(requireContext());
                    empty.setText(R.string.pantry_empty_hint);
                    empty.setTextColor(ThemeHelper.resolveColorAttr(
                            requireContext(), R.attr.kitchenTextSecondary));
                    dialog.layoutGroceryPantryItems.addView(empty);
                    return;
                }
                for (PantryItemEntity item : items) {
                    CheckBox box = new CheckBox(requireContext());
                    box.setText(item.getName());
                    box.setTag(item.getName());
                    dialog.layoutGroceryPantryItems.addView(box);
                }
            });
        });
    }

    private void submitCreateDialog(DialogGroceryCreateBinding dialog, String selectedRecipe) {
        int mode = dialog.chipGroupGroceryMode.getCheckedChipId();
        List<String> names = new ArrayList<>();
        String source;
        if (mode == R.id.chipGroceryRecipe) {
            source = selectedRecipe;
            for (int i = 0; i < dialog.layoutGroceryRecipeIngredients.getChildCount(); i++) {
                View child = dialog.layoutGroceryRecipeIngredients.getChildAt(i);
                if (child instanceof CompoundButton && ((CompoundButton) child).isChecked()
                        && child.getTag() instanceof String) {
                    names.add((String) child.getTag());
                }
            }
        } else if (mode == R.id.chipGroceryPantry) {
            source = getString(R.string.source_pantry);
            for (int i = 0; i < dialog.layoutGroceryPantryItems.getChildCount(); i++) {
                View child = dialog.layoutGroceryPantryItems.getChildAt(i);
                if (child instanceof CompoundButton && ((CompoundButton) child).isChecked()
                        && child.getTag() instanceof String) {
                    names.add((String) child.getTag());
                }
            }
        } else {
            source = getString(R.string.source_manual_add);
            String name = dialog.etCreateGroceryName.getText() != null
                    ? dialog.etCreateGroceryName.getText().toString().trim() : "";
            if (!name.isEmpty()) names.add(name);
        }

        if (names.isEmpty()) {
            Toast.makeText(requireContext(),
                    mode == R.id.chipGroceryManual
                            ? R.string.toast_grocery_name_required
                            : R.string.toast_grocery_select_items,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        diskExecutor.execute(() -> {
            Set<String> existingKeys = new HashSet<>();
            for (GroceryItemEntity item : db.groceryDao().getAllGroceryItemsList()) {
                if (item.getName() != null) {
                    existingKeys.add(item.getName().trim().toLowerCase(Locale.ROOT));
                }
            }
            RecipeDetailHelper.GroceryInsertPlan plan =
                    RecipeDetailHelper.planGroceryInsert(names, existingKeys, source);
            if (!plan.itemsToAdd.isEmpty()) {
                db.groceryDao().insertGroceryItems(plan.itemsToAdd);
            }
            final int added = plan.itemsToAdd.size();
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    Toast.makeText(requireContext(),
                            getString(R.string.toast_grocery_added_count, added),
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static class GroceryAdapter extends ListAdapter<GroceryItemEntity, GroceryAdapter.ViewHolder> {

        interface OnGroceryItemClickListener {
            void onItemCheckChanged(GroceryItemEntity item, boolean isChecked);
            void onItemDeleted(GroceryItemEntity item);
        }

        private static final DiffUtil.ItemCallback<GroceryItemEntity> DIFF_CALLBACK =
                new DiffUtil.ItemCallback<GroceryItemEntity>() {
                    @Override
                    public boolean areItemsTheSame(@NonNull GroceryItemEntity oldItem, @NonNull GroceryItemEntity newItem) {
                        return oldItem.getId() == newItem.getId();
                    }

                    @Override
                    public boolean areContentsTheSame(@NonNull GroceryItemEntity oldItem, @NonNull GroceryItemEntity newItem) {
                        return GroceryGroupingHelper.sameItemContents(oldItem, newItem);
                    }
                };

        private final OnGroceryItemClickListener listener;

        GroceryAdapter(OnGroceryItemClickListener listener) {
            super(DIFF_CALLBACK);
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_grocery, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GroceryItemEntity item = getItem(position);

            holder.tvGroceryName.setText(item.getName());

            android.content.Context ctx = holder.itemView.getContext();
            String source = item.getSource() != null && !item.getSource().isEmpty()
                    ? ctx.getString(R.string.label_source_prefix, item.getSource())
                    : "";
            holder.cbItem.setContentDescription(source.isEmpty()
                    ? item.getName()
                    : ctx.getString(R.string.desc_grocery_item_with_source, item.getName(), source));
            AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                    item.isPurchased() ? R.string.a11y_purchased : R.string.a11y_not_purchased));
            holder.btnDeleteGrocery.setContentDescription(
                    ctx.getString(R.string.desc_delete_grocery_item, item.getName()));

            holder.cbItem.setOnCheckedChangeListener(null);
            holder.cbItem.setChecked(item.isPurchased());

            applyStrikeThrough(holder.tvGroceryName, item.isPurchased());
            holder.itemView.setAlpha(item.isPurchased() ? 0.6f : 1.0f);

            holder.cbItem.setOnCheckedChangeListener((buttonView, isChecked) -> {
                item.setPurchased(isChecked);
                AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                        isChecked ? R.string.a11y_purchased : R.string.a11y_not_purchased));
                applyStrikeThrough(holder.tvGroceryName, isChecked);
                holder.itemView.setAlpha(isChecked ? 0.6f : 1.0f);
                if (listener != null) {
                    listener.onItemCheckChanged(item, isChecked);
                }
            });

            holder.btnDeleteGrocery.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemDeleted(item);
                }
            });
        }

        private void applyStrikeThrough(TextView textView, boolean strike) {
            if (strike) {
                textView.setPaintFlags(textView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            } else {
                textView.setPaintFlags(textView.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
            }
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            CheckBox cbItem;
            TextView tvGroceryName;
            ImageButton btnDeleteGrocery;

            ViewHolder(View itemView) {
                super(itemView);
                cbItem = itemView.findViewById(R.id.cbGroceryItem);
                tvGroceryName = itemView.findViewById(R.id.tvGroceryName);
                btnDeleteGrocery = itemView.findViewById(R.id.btnDeleteGrocery);
            }
        }
    }
}
