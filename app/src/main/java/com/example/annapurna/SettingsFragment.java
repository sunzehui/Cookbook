// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.annapurna.databinding.ActivitySettingsBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;

public class SettingsFragment extends Fragment {

    public static final String ARG_IN_TAB_MODE = "arg_in_tab_mode";

    public static SettingsFragment newInstance(boolean inTabMode) {
        SettingsFragment fragment = new SettingsFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IN_TAB_MODE, inTabMode);
        fragment.setArguments(args);
        return fragment;
    }

    private boolean isActivityUnavailable() {
        return !isAdded() || requireActivity().isFinishing() || requireActivity().isDestroyed();
    }


    private RadioGroup rgAppearance;
    private RadioGroup rgThemes;
    private ExecutorService diskExecutor;
    private boolean pendingZipIncludeVideos = false;
    private ActivitySettingsBinding binding;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // Optional: the launch-time reminder dialog still works if denied.
            });

    private final ActivityResultLauncher<String> createJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri != null) exportBackup(uri, false, false);
            });

    private final ActivityResultLauncher<String> createZipLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
                if (uri != null) exportBackup(uri, true, pendingZipIncludeVideos);
            });

    private final ActivityResultLauncher<String> pantryExpiryPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted)) {
                    diskExecutor.execute(
                            () -> PantryExpiryNotifier.checkAndNotify(requireContext().getApplicationContext()));
                }
            });

    private final ActivityResultLauncher<String[]> openBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importBackup(uri);
            });

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = ActivitySettingsBinding.inflate(inflater, container, false);
        restoreScrollPosition(savedInstanceState);

        diskExecutor = ((AnnapurnaApp) requireActivity().getApplication()).getDiskIOExecutor();

        rgAppearance = binding.rgAppearance;
        rgThemes = binding.rgThemes;

        setUpMimoTtsControls();

        binding.btnBack.setOnClickListener(v -> requireActivity().finish());

        setSelectedLanguageRadio();
        setSelectedAppearanceRadio();
        setSelectedThemeRadio();

        binding.switchCookingMode.setChecked(ThemeHelper.isCookingModeEnabled(requireContext()));
        binding.switchCookingMode.setOnCheckedChangeListener((btn, isChecked) ->
                ThemeHelper.setCookingModeEnabled(requireContext(), isChecked)
        );

        binding.switchTranslateImports.setChecked(ThemeHelper.isTranslateImportsEnabled(requireContext()));
        binding.switchTranslateImports.setOnCheckedChangeListener((btn, isChecked) ->
                ThemeHelper.setTranslateImportsEnabled(requireContext(), isChecked)
        );

        binding.switchPantryExpiryNotifications.setChecked(
                ThemeHelper.isPantryExpiryNotificationsEnabled(requireContext()));
        binding.switchPantryExpiryNotifications.setOnCheckedChangeListener((btn, isChecked) -> {
            ThemeHelper.setPantryExpiryNotificationsEnabled(requireContext(), isChecked);
            if (isChecked) {
                PantryExpiryNotifier.schedulePeriodicCheck(requireContext());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && ContextCompat.checkSelfPermission(
                                requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    pantryExpiryPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                } else {
                    diskExecutor.execute(
                            () -> PantryExpiryNotifier.checkAndNotify(requireContext().getApplicationContext()));
                }
            } else {
                PantryExpiryNotifier.cancelPeriodicCheck(requireContext());
            }
        });

        setUpBackupReminderControls();

        binding.btnExportJson.setOnClickListener(v -> showExportFormatDialog());
        binding.btnImportJson.setOnClickListener(v -> openBackupLauncher.launch(new String[]{
                "application/zip",
                "application/x-zip-compressed",
                "application/json",
                "application/octet-stream"
        }));
        binding.btnLoadSamples.setOnClickListener(v -> confirmLoadSampleRecipes());
        binding.btnClearData.setOnClickListener(v -> showSelectiveDeleteDialog());
        binding.btnOpenAiRecipe.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AiRecipeActivity.class)));
        binding.btnAboutUs.setOnClickListener(v -> startActivity(new Intent(requireContext(), AboutActivity.class)));
        binding.btnCheckUpdates.setOnClickListener(v -> performUpdateCheck());
        binding.txtAppVersion.setText(getString(R.string.version_label, BuildConfig.VERSION_NAME));
    
        Bundle args = getArguments();
        if (args != null && args.getBoolean(ARG_IN_TAB_MODE)) {
            binding.btnBack.setVisibility(View.GONE);
        }
        return binding.getRoot();
}

    private void performUpdateCheck() {
        Toast.makeText(requireContext(), R.string.toast_checking_for_updates, Toast.LENGTH_SHORT).show();
        UpdateChecker.checkForUpdates(requireContext(), diskExecutor, new UpdateChecker.UpdateCheckCallback() {
            private boolean checkFailed;

            @Override
            public void onError(String message) {
                checkFailed = true;
                requireActivity().runOnUiThread(() -> {
                    if (isActivityUnavailable()) return;
                    binding.txtUpdateStatus.setVisibility(android.view.View.GONE);
                    Toast.makeText(requireContext(),
                            R.string.toast_update_check_failed, Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResult(boolean hasUpdate, String latestVersion, String downloadUrl) {
                // onError already reported the failure; the fallback result
                // that follows it must not claim the app is up to date.
                if (checkFailed) return;
                requireActivity().runOnUiThread(() -> {
                    if (isActivityUnavailable()) return;
                    if (hasUpdate) {
                        String msg = getString(R.string.update_available_format, latestVersion);
                        binding.txtUpdateStatus.setVisibility(android.view.View.VISIBLE);
                        binding.txtUpdateStatus.setText(msg);
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle(R.string.update_available_dialog_title)
                                .setMessage(getString(R.string.update_available_dialog_msg, latestVersion))
                                .setPositiveButton(R.string.action_download_update, (dialog, which) -> {
                                    try {
                                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)));
                                    } catch (Exception ignored) {
                                    }
                                })
                                .setNegativeButton(R.string.action_cancel, null)
                                .show();
                    } else {
                        binding.txtUpdateStatus.setVisibility(android.view.View.GONE);
                        Toast.makeText(requireContext(),
                                getString(R.string.toast_latest_version, BuildConfig.VERSION_NAME),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private static final String KEY_SETTINGS_SCROLL_Y = "settings_last_scroll_y";

    private void saveCurrentScrollPosition() {
        if (binding != null && binding.scrollViewSettings != null) {
            int y = binding.scrollViewSettings.getScrollY();
            ThemeHelper.getPrefs(requireContext()).edit().putInt(KEY_SETTINGS_SCROLL_Y, y).apply();
        }
    }

    private void restoreScrollPosition(Bundle savedInstanceState) {
        int savedScrollY = 0;
        if (savedInstanceState != null) {
            savedScrollY = savedInstanceState.getInt(KEY_SETTINGS_SCROLL_Y, 0);
        }
        if (savedScrollY <= 0) {
            savedScrollY = ThemeHelper.getPrefs(requireContext()).getInt(KEY_SETTINGS_SCROLL_Y, 0);
        }
        if (savedScrollY > 0) {
            final int targetY = savedScrollY;
            ThemeHelper.getPrefs(requireContext()).edit().remove(KEY_SETTINGS_SCROLL_Y).apply();
            if (binding != null && binding.scrollViewSettings != null) {
                binding.scrollViewSettings.getViewTreeObserver().addOnGlobalLayoutListener(
                        new ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                if (binding != null && binding.scrollViewSettings != null) {
                                    binding.scrollViewSettings.getViewTreeObserver()
                                            .removeOnGlobalLayoutListener(this);
                                    binding.scrollViewSettings.scrollTo(0, targetY);
                                }
                            }
                        });
            }
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (binding != null && binding.scrollViewSettings != null) {
            outState.putInt(KEY_SETTINGS_SCROLL_Y, binding.scrollViewSettings.getScrollY());
        }
    }

    private final RadioGroup.OnCheckedChangeListener appearanceChangeListener = (group, checkedId) -> {
        int selectedMode = ThemeHelper.APPEARANCE_SYSTEM;
        if (checkedId == R.id.rbAppearanceLight) selectedMode = ThemeHelper.APPEARANCE_LIGHT;
        else if (checkedId == R.id.rbAppearanceDark) selectedMode = ThemeHelper.APPEARANCE_DARK;

        if (ThemeHelper.getSavedAppearance(requireContext()) != selectedMode) {
            saveCurrentScrollPosition();
            ThemeHelper.saveAppearance(requireContext(), selectedMode);
            TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());
        }
    };

    private final RadioGroup.OnCheckedChangeListener themeChangeListener = (group, checkedId) -> {
        String selectedTheme = ThemeHelper.THEME_KESAR;
        if (checkedId == R.id.rbTulsi) selectedTheme = ThemeHelper.THEME_TULSI;
        else if (checkedId == R.id.rbMitti) selectedTheme = ThemeHelper.THEME_MITTI;
        else if (checkedId == R.id.rbMasala) selectedTheme = ThemeHelper.THEME_MASALA;
        else if (checkedId == R.id.rbHaldi) selectedTheme = ThemeHelper.THEME_HALDI;

        String currentTheme = ThemeHelper.getSavedKitchenTheme(requireContext());
        if (!currentTheme.equals(selectedTheme)) {
            saveCurrentScrollPosition();
            ThemeHelper.saveKitchenTheme(requireContext(), selectedTheme);
            TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());
            requireActivity().recreate();
        }
    };

    private final RadioGroup.OnCheckedChangeListener languageChangeListener = (group, checkedId) -> {
        String selected = LanguageHelper.LANGUAGE_SYSTEM;
        if (checkedId == R.id.rbLanguageHindi) selected = LanguageHelper.LANGUAGE_HINDI;
        else if (checkedId == R.id.rbLanguageMarathi) selected = LanguageHelper.LANGUAGE_MARATHI;
        else if (checkedId == R.id.rbLanguageGujarati) selected = LanguageHelper.LANGUAGE_GUJARATI;
        else if (checkedId == R.id.rbLanguageTamil) selected = LanguageHelper.LANGUAGE_TAMIL;
        else if (checkedId == R.id.rbLanguageChinese) selected = LanguageHelper.LANGUAGE_CHINESE;
        else if (checkedId == R.id.rbLanguageEnglish) selected = LanguageHelper.LANGUAGE_ENGLISH;
        if (!selected.equals(LanguageHelper.getSavedLanguage(requireContext()))) {
            saveCurrentScrollPosition();
            LanguageHelper.saveAndApplyLanguage(requireContext(), selected);
            TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());
        }
    };

    private void setRadioCheckedNoAnim(RadioGroup group, int targetId) {
        if (group == null) return;
        group.setOnCheckedChangeListener(null);
        for (int i = 0; i < group.getChildCount(); i++) {
            View v = group.getChildAt(i);
            if (v instanceof RadioButton) {
                RadioButton rb = (RadioButton) v;
                rb.jumpDrawablesToCurrentState();
                rb.setChecked(rb.getId() == targetId);
                rb.jumpDrawablesToCurrentState();
            }
        }
    }

    private void setSelectedLanguageRadio() {
        if (binding == null || binding.rgLanguage == null) return;
        String savedLanguage = LanguageHelper.getSavedLanguage(requireContext());
        int activeId = R.id.rbLanguageSystem;
        if (LanguageHelper.LANGUAGE_HINDI.equals(savedLanguage)) activeId = R.id.rbLanguageHindi;
        else if (LanguageHelper.LANGUAGE_MARATHI.equals(savedLanguage)) activeId = R.id.rbLanguageMarathi;
        else if (LanguageHelper.LANGUAGE_GUJARATI.equals(savedLanguage)) activeId = R.id.rbLanguageGujarati;
        else if (LanguageHelper.LANGUAGE_TAMIL.equals(savedLanguage)) activeId = R.id.rbLanguageTamil;
        else if (LanguageHelper.LANGUAGE_CHINESE.equals(savedLanguage)) activeId = R.id.rbLanguageChinese;
        else if (LanguageHelper.LANGUAGE_ENGLISH.equals(savedLanguage)) activeId = R.id.rbLanguageEnglish;
        setRadioCheckedNoAnim(binding.rgLanguage, activeId);
        binding.rgLanguage.setOnCheckedChangeListener(languageChangeListener);
    }

    private void setSelectedAppearanceRadio() {
        if (rgAppearance == null) return;
        int mode = ThemeHelper.getSavedAppearance(requireContext());
        int activeId = R.id.rbAppearanceSystem;
        if (mode == ThemeHelper.APPEARANCE_LIGHT) activeId = R.id.rbAppearanceLight;
        else if (mode == ThemeHelper.APPEARANCE_DARK) activeId = R.id.rbAppearanceDark;
        setRadioCheckedNoAnim(rgAppearance, activeId);
        rgAppearance.setOnCheckedChangeListener(appearanceChangeListener);
    }

    private void setSelectedThemeRadio() {
        if (rgThemes == null) return;
        String theme = ThemeHelper.getSavedKitchenTheme(requireContext());

        int activeRadioId = R.id.rbKesar;
        if (ThemeHelper.THEME_TULSI.equals(theme)) activeRadioId = R.id.rbTulsi;
        else if (ThemeHelper.THEME_MITTI.equals(theme)) activeRadioId = R.id.rbMitti;
        else if (ThemeHelper.THEME_MASALA.equals(theme)) activeRadioId = R.id.rbMasala;
        else if (ThemeHelper.THEME_HALDI.equals(theme)) activeRadioId = R.id.rbHaldi;

        setRadioCheckedNoAnim(rgThemes, activeRadioId);
        rgThemes.setOnCheckedChangeListener(themeChangeListener);
    }

    private void confirmLoadSampleRecipes() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_load_samples_title)
                .setMessage(R.string.dialog_load_samples_message)
                .setPositiveButton(R.string.action_load_recipes, (dialog, which) -> loadSampleRecipes())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void loadSampleRecipes() {
        diskExecutor.execute(() -> {
            AppDatabase db = AppDatabase.getInstance(requireContext().getApplicationContext());
            List<RecipeEntity> existing = db.recipeDao().getAllRecipesList();
            List<RecipeEntity> starters = SampleRecipeSeeder.createStarterRecipes(
                    LanguageHelper.effectiveAppLanguageCode(requireContext()));
            List<RecipeEntity> unique = BackupHelper.deduplicateNewRecipes(existing, starters);

            for (RecipeEntity recipe : unique) {
                db.recipeDao().insertRecipe(recipe);
            }
            if (!unique.isEmpty()) {
                TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());
            }

            final int added = unique.size();
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    if (added == 0) {
                        Toast.makeText(requireContext(), R.string.toast_sample_recipes_already_exist, Toast.LENGTH_SHORT).show();
                    } else {
                        String msg = getResources().getQuantityString(
                                R.plurals.toast_sample_recipes_loaded_plurals, added, added);
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        });
    }

    private void showSelectiveDeleteDialog() {
        diskExecutor.execute(() -> {
            AppDatabase db = AppDatabase.getInstance(requireContext().getApplicationContext());
            List<RecipeEntity> recipeList = db.recipeDao().getAllRecipesList();

            if (recipeList == null || recipeList.isEmpty()) {
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        Toast.makeText(requireContext(), R.string.toast_no_recipes_to_delete, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            String[] recipeTitles = new String[recipeList.size()];
            boolean[] checkedItems = new boolean[recipeList.size()];

            for (int i = 0; i < recipeList.size(); i++) {
                recipeTitles[i] = recipeList.get(i).getName();
                checkedItems[i] = false;
            }

            requireActivity().runOnUiThread(() -> {
                if (isActivityUnavailable()) return;
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.dialog_delete_selected_title)
                        .setMultiChoiceItems(recipeTitles, checkedItems, (dialog, which, isChecked) ->
                                checkedItems[which] = isChecked)
                        .setPositiveButton(R.string.action_delete_selected, (dialog, which) -> {
                            List<Integer> idsToDelete = new ArrayList<>();
                            for (int i = 0; i < checkedItems.length; i++) {
                                if (checkedItems[i]) {
                                    idsToDelete.add(recipeList.get(i).getId());
                                }
                            }
                            if (!idsToDelete.isEmpty()) {
                                deleteSelectedRecipes(idsToDelete);
                            } else {
                                Toast.makeText(requireContext(), R.string.toast_no_recipes_selected, Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        });
    }

    private void deleteSelectedRecipes(List<Integer> recipeIds) {
        diskExecutor.execute(() -> {
            try {
                AppDatabase db = AppDatabase.getInstance(requireContext().getApplicationContext());
                db.mealPlanDao().deleteMealPlansByRecipeIds(recipeIds);
                db.recipeDao().deleteRecipesByIds(recipeIds);
                MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(requireContext().getApplicationContext());
                TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        String msg = getResources().getQuantityString(
                                R.plurals.toast_recipes_deleted_plurals, recipeIds.size(), recipeIds.size());
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        Toast.makeText(requireContext(), R.string.toast_delete_recipes_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void setUpMimoTtsControls() {
        binding.switchMimoTts.setChecked(MimoTtsConfig.isEnabled(requireContext()));
        binding.etMimoTtsApiKey.setText(MimoTtsConfig.getApiKey(requireContext()));
        binding.etMimoTtsVoice.setText(MimoTtsConfig.getVoice(requireContext()));

        TextWatcher saveOnChange = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                MimoTtsConfig.save(requireContext(), binding.switchMimoTts.isChecked(),
                        binding.etMimoTtsApiKey.getText().toString(),
                        binding.etMimoTtsVoice.getText().toString());
            }
        };
        binding.etMimoTtsApiKey.addTextChangedListener(saveOnChange);
        binding.etMimoTtsVoice.addTextChangedListener(saveOnChange);
        binding.switchMimoTts.setOnCheckedChangeListener((button, checked) ->
                MimoTtsConfig.save(requireContext(), checked,
                        binding.etMimoTtsApiKey.getText().toString(),
                        binding.etMimoTtsVoice.getText().toString()));
    }

    private void setUpBackupReminderControls() {
        BackupReminderHelper.ensureBaseline(requireContext(), System.currentTimeMillis());
        boolean enabled = BackupReminderHelper.isEnabled(requireContext());
        binding.switchBackupReminder.setChecked(enabled);
        setSelectedBackupReminderIntervalRadio();
        updateBackupReminderControlsEnabled(enabled);
        updateLastBackupText();

        binding.switchBackupReminder.setOnCheckedChangeListener((btn, isChecked) -> {
            BackupReminderHelper.setEnabled(requireContext(), isChecked);
            updateBackupReminderControlsEnabled(isChecked);
            if (isChecked) requestNotificationPermissionIfNeeded();
        });
        binding.rgBackupReminderInterval.setOnCheckedChangeListener((group, checkedId) -> {
            int days = BackupReminderHelper.DEFAULT_INTERVAL_DAYS;
            if (checkedId == R.id.rbBackupReminder7) days = 7;
            else if (checkedId == R.id.rbBackupReminder14) days = 14;
            else if (checkedId == R.id.rbBackupReminder90) days = 90;
            if (BackupReminderHelper.getIntervalDays(requireContext()) != days) {
                BackupReminderHelper.setIntervalDays(requireContext(), days);
            }
        });
    }

    private void setSelectedBackupReminderIntervalRadio() {
        int days = BackupReminderHelper.getIntervalDays(requireContext());
        int activeId = R.id.rbBackupReminder30;
        if (days == 7) activeId = R.id.rbBackupReminder7;
        else if (days == 14) activeId = R.id.rbBackupReminder14;
        else if (days == 90) activeId = R.id.rbBackupReminder90;
        binding.rgBackupReminderInterval.check(activeId);
    }

    private void updateBackupReminderControlsEnabled(boolean enabled) {
        for (int i = 0; i < binding.rgBackupReminderInterval.getChildCount(); i++) {
            binding.rgBackupReminderInterval.getChildAt(i).setEnabled(enabled);
        }
    }

    private void updateLastBackupText() {
        long lastBackupAt = BackupReminderHelper.getLastBackupAtMs(requireContext());
        if (lastBackupAt > 0L) {
            String date = DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(requireContext())).format(new Date(lastBackupAt));
            binding.txtLastBackup.setText(getString(R.string.settings_backup_last_on, date));
        } else {
            binding.txtLastBackup.setText(R.string.settings_backup_last_never);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void showExportFormatDialog() {
        String[] options = new String[]{
                getString(R.string.option_export_zip),
                getString(R.string.option_export_zip_with_videos),
                getString(R.string.option_export_json)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_export_format_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        pendingZipIncludeVideos = false;
                        createZipLauncher.launch("Annapurna_Backup.zip");
                    } else if (which == 1) {
                        pendingZipIncludeVideos = true;
                        createZipLauncher.launch("Annapurna_Backup_With_Videos.zip");
                    } else {
                        createJsonLauncher.launch("Annapurna_Backup.json");
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void exportBackup(Uri uri, boolean asZip, boolean includeVideos) {
        diskExecutor.execute(() -> {
            AppDatabase db = AppDatabase.getInstance(requireContext().getApplicationContext());
            BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
            bundle.recipes.addAll(db.recipeDao().getAllRecipesList());
            bundle.mealPlans.addAll(db.mealPlanDao().getAllMealPlansList());
            bundle.groceryItems.addAll(db.groceryDao().getAllGroceryItemsList());
            bundle.pantryItems.addAll(db.pantryDao().getAllPantryItemsList());
            bundle.labels.addAll(db.recipeLabelDao().getAllLabelsList());
            Map<Integer, String> labelNamesById = new HashMap<>();
            for (RecipeLabelEntity label : bundle.labels) labelNamesById.put(label.getId(), label.getName());
            Map<Integer, List<String>> namesByRecipe = new HashMap<>();
            for (RecipeLabelCrossRef ref : db.recipeLabelDao().getAllCrossRefsList()) {
                String n = labelNamesById.get(ref.getLabelId());
                if (n != null) namesByRecipe.computeIfAbsent(ref.getRecipeId(), k -> new ArrayList<>()).add(n);
            }
            for (RecipeEntity recipe : bundle.recipes) {
                recipe.setLabelNames(namesByRecipe.getOrDefault(recipe.getId(), new ArrayList<>()));
            }

            boolean success = asZip
                    ? BackupHelper.exportFullBackupToZip(requireContext().getApplicationContext(), uri, bundle, includeVideos)
                    : BackupHelper.exportFullBackupToJson(requireContext().getApplicationContext(), uri, bundle);
            if (success) {
                BackupReminderHelper.recordSuccessfulBackup(
                        requireContext().getApplicationContext(), System.currentTimeMillis());
            }
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    if (success) updateLastBackupText();
                    Toast.makeText(requireContext(),
                            success ? R.string.toast_export_success : R.string.toast_export_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void importBackup(Uri uri) {
        diskExecutor.execute(() -> {
            BackupHelper.BackupBundle bundle = BackupHelper.importFullBackup(requireContext().getApplicationContext(), uri);
            if (bundle.recipes.isEmpty() && bundle.mealPlans.isEmpty()
                    && bundle.groceryItems.isEmpty() && bundle.pantryItems.isEmpty()
                    && bundle.labels.isEmpty()) {
                MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(requireContext().getApplicationContext());
                requireActivity().runOnUiThread(() -> {
                    if (!isActivityUnavailable()) {
                        Toast.makeText(requireContext(), R.string.toast_import_empty_or_failed, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            AppDatabase db = AppDatabase.getInstance(requireContext().getApplicationContext());
            List<RecipeEntity> existingRecipes = db.recipeDao().getAllRecipesList();
            List<RecipeEntity> uniqueNew = BackupHelper.deduplicateNewRecipes(existingRecipes, bundle.recipes);
            int skippedDuplicates = bundle.recipes.size() - uniqueNew.size();

            Map<String, Integer> recipeIdsByName = new HashMap<>();
            for (RecipeEntity existing : existingRecipes) {
                if (existing.getName() != null) {
                    recipeIdsByName.put(existing.getName().trim().toLowerCase(Locale.ROOT), existing.getId());
                }
            }
            for (RecipeEntity recipe : uniqueNew) {
                long newId = db.recipeDao().insertRecipe(recipe);
                recipe.setId((int) newId);
                if (recipe.getName() != null) {
                    recipeIdsByName.put(recipe.getName().trim().toLowerCase(Locale.ROOT), (int) newId);
                }
            }

            // Restore labels (including unassigned ones) and assignments. Duplicate recipes
            // that were skipped still gain any labels carried by the backup.
            Map<String, Integer> recipeIdsByKey = new HashMap<>();
            for (RecipeEntity existing : existingRecipes) {
                recipeIdsByKey.put(BackupHelper.recipeDedupKeyForRestore(existing), existing.getId());
            }
            for (RecipeEntity recipe : uniqueNew) {
                recipeIdsByKey.put(BackupHelper.recipeDedupKeyForRestore(recipe), recipe.getId());
            }
            for (RecipeLabelEntity label : bundle.labels) {
                ensureLabel(db, label.getName());
            }
            for (RecipeEntity recipe : bundle.recipes) {
                Integer targetId = recipeIdsByKey.get(BackupHelper.recipeDedupKeyForRestore(recipe));
                if (targetId == null) continue;
                List<RecipeLabelCrossRef> refs = new ArrayList<>();
                for (String labelName : RecipeLabelUtil.normalizeNames(recipe.getLabelNames())) {
                    int labelId = ensureLabel(db, labelName);
                    if (labelId > 0) refs.add(new RecipeLabelCrossRef(targetId, labelId));
                }
                if (!refs.isEmpty()) db.recipeLabelDao().insertCrossRefs(refs);
            }

            // Clean up any extracted ZIP photos belonging to duplicate recipes that were skipped
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(requireContext().getApplicationContext());

            // Restore meal plans (remapping recipeId by name when present)
            for (MealPlanEntity plan : bundle.mealPlans) {
                MealPlanEntity existingSlot = db.mealPlanDao().getMealPlan(plan.getDayOfWeek(), plan.getMealType());
                if (existingSlot == null) {
                    String nameKey = plan.getRecipeName() != null ? plan.getRecipeName().trim().toLowerCase(Locale.ROOT) : "";
                    Integer mappedId = recipeIdsByName.get(nameKey);
                    if (mappedId != null) {
                        plan.setRecipeId(mappedId);
                    }
                    db.mealPlanDao().insertOrUpdateMealPlan(plan);
                }
            }

            // Restore grocery items (avoid duplicates)
            Set<String> existingGrocery = new HashSet<>();
            for (GroceryItemEntity g : db.groceryDao().getAllGroceryItemsList()) {
                if (g.getName() != null) existingGrocery.add(g.getName().trim().toLowerCase(Locale.ROOT));
            }
            List<GroceryItemEntity> newGrocery = new ArrayList<>();
            for (GroceryItemEntity g : bundle.groceryItems) {
                String key = g.getName() != null ? g.getName().trim().toLowerCase(Locale.ROOT) : "";
                if (!key.isEmpty() && existingGrocery.add(key)) {
                    newGrocery.add(g);
                }
            }
            if (!newGrocery.isEmpty()) {
                db.groceryDao().insertGroceryItems(newGrocery);
            }

            // Restore pantry items (avoid duplicates)
            Set<String> existingPantry = new HashSet<>();
            for (PantryItemEntity p : db.pantryDao().getAllPantryItemsList()) {
                if (p.getName() != null) existingPantry.add(p.getName().trim().toLowerCase(Locale.ROOT));
            }
            for (PantryItemEntity p : bundle.pantryItems) {
                String key = p.getName() != null ? p.getName().trim().toLowerCase(Locale.ROOT) : "";
                if (!key.isEmpty() && existingPantry.add(key)) {
                    db.pantryDao().insertPantryItem(p);
                }
            }

            TodayMealWidgetProvider.sendRefreshBroadcast(requireContext().getApplicationContext());

            final int importedCount = uniqueNew.size();
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    String msg = getResources().getQuantityString(
                            R.plurals.toast_import_summary_plurals, importedCount, importedCount, skippedDuplicates);
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private static int ensureLabel(AppDatabase db, String rawName) {
        String name = RecipeLabelUtil.normalizeName(rawName);
        if (name.isEmpty()) return -1;
        RecipeLabelEntity existing = db.recipeLabelDao().getLabelByName(name);
        if (existing != null) return existing.getId();
        long id = db.recipeLabelDao().insertLabel(new RecipeLabelEntity(name));
        if (id > 0) return (int) id;
        RecipeLabelEntity raced = db.recipeLabelDao().getLabelByName(name);
        return raced != null ? raced.getId() : -1;
    }
}
