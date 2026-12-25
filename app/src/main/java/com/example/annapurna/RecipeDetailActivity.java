// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.example.annapurna.databinding.ActivityRecipeDetailBinding;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class RecipeDetailActivity extends BaseActivity {

    public static final String EXTRA_RECIPE_ID = "RECIPE_ID";
    public static final int RESULT_RECIPE_DELETED = 2001;
    private static final String TAG = "RecipeDetail";

    // Saved-instance state for the cooking session, so activity recreation
    // (theme/language change, process death) resumes where the user left off.
    private static final String STATE_COOKING_MODE_OPEN = "state_cooking_mode_open";
    private static final String STATE_KEEP_SCREEN_ON = "state_keep_screen_on";
    private static final String STATE_STEP_INDEX = "state_step_index";
    private static final String STATE_SERVING_COUNT = "state_serving_count";
    private static final String STATE_LAST_BASE_SERVINGS = "state_last_base_servings";
    private static final String STATE_USE_METRIC_UNITS = "state_use_metric_units";
    private static final String STATE_ASKED_NOTIFICATION_PERMISSION =
            "state_asked_notification_permission";
    private static final String STATE_TIMER_COUNTDOWN_MODE = "state_timer_countdown_mode";
    private static final String STATE_TIMER_RUNNING = "state_timer_running";
    private static final String STATE_TIMER_SECONDS_ELAPSED = "state_timer_seconds_elapsed";
    private static final String STATE_TIMER_COUNTDOWN_REMAINING =
            "state_timer_countdown_remaining";
    private static final String STATE_TIMER_LAST_TICK_MS = "state_timer_last_tick_ms";

    /** Older extra key some callers still use for the recipe id. */
    private static final String EXTRA_RECIPE_ID_LEGACY = "EXTRA_RECIPE_ID";
    private static final String MIME_TEXT_PLAIN = "text/plain";
    private static final String TTS_STEP_UTTERANCE_PREFIX = "RecipeStep_";

    private ActivityRecipeDetailBinding binding;
    private RecipeViewModel recipeViewModel;
    private LiveData<RecipeEntity> observedRecipeLiveData;
    private int recipeId = -1;
    private RecipeEntity currentRecipe;
    private TextToSpeech textToSpeech;
    private MediaPlayer mimoMediaPlayer;
    private int mimoRequestId = 0;
    private boolean isTtsReady = false;
    private Locale ttsLocale = Locale.getDefault();
    private boolean ttsUsedFallbackLanguage = false;
    private boolean isTtsPlayingAll = false;
    private final List<String> instructionSteps = new ArrayList<>();
    private int currentStepIndex = 0;

    private int servingCount = RecipeScalerUtil.DEFAULT_BASE_SERVINGS;
    private int lastBaseServings = -1;
    private boolean useMetricUnits = false;
    private boolean askedNotificationPermissionThisSession = false;
    private int detectedStepTimerMinutes = 0;
    private boolean pendingCookingModeOpen = false;
    private boolean pendingKeepScreenOn = true;

    private CookingTimerController timerController;
    private RecipeMediaController mediaController;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                // Notification permission is optional; foreground chimes and in-app dialog still work if denied.
            });

    private final ActivityResultLauncher<String> createMarkdownLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/markdown"), uri -> {
                if (uri != null && currentRecipe != null) {
                    writeRecipeExportToUri(uri,
                            RecipeScalerUtil.formatRecipeMarkdown(currentRecipe, servingCount, useMetricUnits));
                }
            });

    private final ActivityResultLauncher<String> createHtmlLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/html"), uri -> {
                if (uri != null && currentRecipe != null) {
                    writeRecipeExportToUri(uri,
                            RecipeScalerUtil.formatRecipeHtml(currentRecipe, servingCount, useMetricUnits));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRecipeDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (getIntent() != null) {
            recipeId = getIntent().getIntExtra(EXTRA_RECIPE_ID, -1);
            if (recipeId == -1) {
                recipeId = getIntent().getIntExtra(EXTRA_RECIPE_ID_LEGACY, -1);
            }
        }

        if (recipeId == -1) {
            Toast.makeText(this, R.string.toast_recipe_not_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        restoreSessionFields(savedInstanceState);

        timerController = new CookingTimerController(
                this,
                binding.txtTimerDisplay,
                binding.btnStartTimer,
                binding.cookingMode.txtCookingTimerDisplay,
                binding.cookingMode.btnCookingTimerToggle,
                new CookingTimerController.HostCallbacks() {
                    @Override
                    public int getRecipeId() {
                        return recipeId;
                    }

                    @Override
                    public String getRecipeName() {
                        return currentRecipe != null ? currentRecipe.getName() : getString(R.string.app_name);
                    }

                    @Override
                    public void onRequestNotificationPermissionIfNeeded() {
                        requestNotificationPermissionIfNeeded();
                    }

                    @Override
                    public void onCountdownCompletedInForeground(String recipeName) {
                        if (!isFinishing() && !isDestroyed()) {
                            new MaterialAlertDialogBuilder(RecipeDetailActivity.this)
                                    .setTitle(R.string.timer_finished_title)
                                    .setMessage(getString(R.string.timer_finished_toast, recipeName))
                                    .setPositiveButton(R.string.action_ok, null)
                                    .show();
                        }
                    }
                }
        );

        mediaController = new RecipeMediaController(
                this,
                binding,
                new RecipeMediaController.HostCallbacks() {
                    @Override
                    public void onApplyKeepScreenOn() {
                        applyCurrentKeepScreenOnState();
                    }

                    @Override
                    public void onSavePlaybackPosition(long newPosition) {
                        if (currentRecipe != null) {
                            currentRecipe.setVideoPlaybackPosition(newPosition);
                            recipeViewModel.updateRecipe(currentRecipe);
                        }
                    }
                }
        );

        setupOnBackPressedDispatcher();
        initViews();
        applyRestoredSessionState(savedInstanceState);
        setupViewModel();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_COOKING_MODE_OPEN,
                binding != null
                        && binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE);
        outState.putBoolean(STATE_KEEP_SCREEN_ON,
                binding != null && binding.cookingMode.switchCookingKeepScreenOn.isChecked());
        outState.putInt(STATE_STEP_INDEX, currentStepIndex);
        outState.putInt(STATE_SERVING_COUNT, servingCount);
        outState.putInt(STATE_LAST_BASE_SERVINGS, lastBaseServings);
        outState.putBoolean(STATE_USE_METRIC_UNITS, useMetricUnits);
        outState.putBoolean(STATE_ASKED_NOTIFICATION_PERMISSION,
                askedNotificationPermissionThisSession);
        if (timerController != null) {
            outState.putBoolean(STATE_TIMER_COUNTDOWN_MODE, timerController.isCountdownMode());
            outState.putBoolean(STATE_TIMER_RUNNING, timerController.isRunning());
            outState.putLong(STATE_TIMER_SECONDS_ELAPSED, timerController.getSecondsElapsed());
            outState.putLong(STATE_TIMER_COUNTDOWN_REMAINING,
                    timerController.getCountdownRemainingSeconds());
            outState.putLong(STATE_TIMER_LAST_TICK_MS, timerController.getLastTickElapsedMs());
        }
    }

    private void restoreSessionFields(Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            return;
        }
        pendingCookingModeOpen = savedInstanceState.getBoolean(STATE_COOKING_MODE_OPEN, false);
        pendingKeepScreenOn = savedInstanceState.getBoolean(STATE_KEEP_SCREEN_ON, true);
        currentStepIndex = Math.max(0, savedInstanceState.getInt(STATE_STEP_INDEX, 0));
        servingCount = RecipeDetailHelper.clampServingCount(savedInstanceState.getInt(
                STATE_SERVING_COUNT, RecipeScalerUtil.DEFAULT_BASE_SERVINGS));
        // Restoring the base servings keeps the recipe observer from overwriting
        // the restored serving count with the recipe's default on first load.
        lastBaseServings = savedInstanceState.getInt(STATE_LAST_BASE_SERVINGS, -1);
        useMetricUnits = savedInstanceState.getBoolean(STATE_USE_METRIC_UNITS, false);
        askedNotificationPermissionThisSession = savedInstanceState.getBoolean(
                STATE_ASKED_NOTIFICATION_PERMISSION, false);
    }

    private void applyRestoredSessionState(Bundle savedInstanceState) {
        updateUnitToggleLabel();
        if (savedInstanceState == null) {
            return;
        }
        if (timerController != null && savedInstanceState.containsKey(STATE_TIMER_RUNNING)) {
            // Restores mode/running state against the original timer anchor;
            // the pending background alert is left exactly as scheduled.
            timerController.restoreTimerState(
                    savedInstanceState.getBoolean(STATE_TIMER_COUNTDOWN_MODE, false),
                    savedInstanceState.getBoolean(STATE_TIMER_RUNNING, false),
                    savedInstanceState.getLong(STATE_TIMER_SECONDS_ELAPSED, 0L),
                    savedInstanceState.getLong(STATE_TIMER_COUNTDOWN_REMAINING, 0L),
                    savedInstanceState.getLong(STATE_TIMER_LAST_TICK_MS, 0L));
        }
        if (pendingCookingModeOpen) {
            showCookingOverlay(pendingKeepScreenOn);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (askedNotificationPermissionThisSession || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            askedNotificationPermissionThisSession = true;
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void setupOnBackPressedDispatcher() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (mediaController != null && mediaController.handleBackPressed()) {
                    return;
                }
                if (binding != null && binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE) {
                    closeCookingMode();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mediaController != null) {
            mediaController.onStart(currentRecipe);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (getWindow() != null) {
            getWindow().getDecorView().post(this::applyCurrentKeepScreenOnState);
        }
        if (mediaController != null) {
            mediaController.onResume();
        }
        if (timerController != null) {
            timerController.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mediaController != null) {
            mediaController.onPause();
        }
    }

    private void applyCurrentKeepScreenOnState() {
        boolean keepOn = (binding != null && binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE)
                ? binding.cookingMode.switchCookingKeepScreenOn.isChecked()
                : ThemeHelper.isCookingModeEnabled(this);
        updateCookingMode(keepOn);
    }

    private void updateCookingMode(boolean enabled) {
        if (enabled) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().getDecorView().setKeepScreenOn(true);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setTurnScreenOn(true);
            }
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().getDecorView().setKeepScreenOn(false);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setTurnScreenOn(false);
            }
        }
    }

    private void initViews() {
        AccessibilityUtils.setHeading(binding.txtDetailTitle);
        AccessibilityUtils.setHeading(binding.lblIngredients);
        AccessibilityUtils.setHeading(binding.lblInstructions);
        AccessibilityUtils.setHeading(binding.cookingMode.txtCookingModeTitle);
        AccessibilityUtils.setPaneTitle(
                binding.cookingMode.layoutCookingOverlay, getString(R.string.cooking_mode_title));
        binding.btnTimer5m.setContentDescription(
                getResources().getQuantityString(R.plurals.desc_timer_preset_plurals, 5, 5));
        binding.btnTimer10m.setContentDescription(
                getResources().getQuantityString(R.plurals.desc_timer_preset_plurals, 10, 10));
        binding.btnTimer15m.setContentDescription(
                getResources().getQuantityString(R.plurals.desc_timer_preset_plurals, 15, 15));
        updateServingDisplay();
        mediaController.setupWebView();
        initTextToSpeech();
        setupListeners();
    }

    private int getBaseServings() {
        return currentRecipe != null ? currentRecipe.getServings() : RecipeScalerUtil.DEFAULT_BASE_SERVINGS;
    }

    private void updateServingDisplay() {
        binding.txtServingCount.setText(getResources().getQuantityString(
                R.plurals.servings_count_plurals, servingCount, servingCount));
        if (currentRecipe != null) {
            populateNutrition(currentRecipe);
            populateIngredientsChecklist(currentRecipe.getIngredients());
        }
    }

    private void setupListeners() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnDecreaseServings.setOnClickListener(v -> {
            if (servingCount > RecipeDetailHelper.MIN_SERVINGS) {
                servingCount--;
                updateServingDisplay();
            } else {
                AccessibilityUtils.announce(
                        binding.txtServingCount, binding.txtServingCount.getText());
            }
        });

        binding.btnIncreaseServings.setOnClickListener(v -> {
            if (servingCount < RecipeDetailHelper.MAX_SERVINGS) {
                servingCount++;
                updateServingDisplay();
            } else {
                AccessibilityUtils.announce(
                        binding.txtServingCount, binding.txtServingCount.getText());
            }
        });

        binding.btnCopyIngredients.setOnClickListener(v -> copyIngredientsToClipboard());

        binding.btnToggleUnits.setOnClickListener(v -> {
            useMetricUnits = !useMetricUnits;
            updateUnitToggleLabel();
            if (currentRecipe != null) {
                populateIngredientsChecklist(currentRecipe.getIngredients());
            }
            AccessibilityUtils.announce(
                    binding.btnToggleUnits, binding.btnToggleUnits.getText());
        });

        binding.btnDetailFavorite.setOnClickListener(v -> {
            if (currentRecipe != null) {
                recipeViewModel.toggleFavorite(currentRecipe.getId(), currentRecipe.isFavorite());
                AccessibilityUtils.announce(binding.getRoot(), getString(
                        currentRecipe.isFavorite()
                                ? R.string.announce_favorite_removed
                                : R.string.announce_favorite_added,
                        currentRecipe.getName()));
            }
        });

        binding.btnDetailDuplicate.setOnClickListener(v -> {
            if (currentRecipe != null) duplicateCurrentRecipe();
        });

        binding.btnDetailShare.setOnClickListener(v -> {
            if (currentRecipe != null) shareRecipe(currentRecipe);
        });

        binding.btnStartTimer.setOnClickListener(v -> timerController.toggleTimerRunning());
        binding.cookingMode.btnCookingTimerToggle.setOnClickListener(v -> timerController.toggleTimerRunning());
        binding.btnResetTimer.setOnClickListener(v -> timerController.resetTimer());

        binding.btnTimer5m.setOnClickListener(v -> timerController.startCountdownMinutes(5));
        binding.btnTimer10m.setOnClickListener(v -> timerController.startCountdownMinutes(10));
        binding.btnTimer15m.setOnClickListener(v -> timerController.startCountdownMinutes(15));
        binding.btnTimer20m.setOnClickListener(v -> timerController.startCountdownMinutes(20));
        binding.btnTimer30m.setOnClickListener(v -> timerController.startCountdownMinutes(30));
        binding.btnTimerCustom.setOnClickListener(v -> timerController.showCustomTimerDialog(this));

        binding.btnEditRecipe.setOnClickListener(v -> {
            if (currentRecipe != null) {
                Intent intent = new Intent(this, AddRecipeActivity.class);
                intent.putExtra(EXTRA_RECIPE_ID, currentRecipe.getId());
                startActivity(intent);
            }
        });

        binding.btnOpenExternal.setOnClickListener(v -> mediaController.openExternalVideoLink(currentRecipe));
        binding.btnMediaOpenApp.setOnClickListener(v -> mediaController.openExternalVideoLink(currentRecipe));
        binding.layoutVideoPlayOverlay.setOnClickListener(v -> {
            if (!mediaController.isInlineWebPlayerActive()) {
                mediaController.toggleInlineWebPlayer(currentRecipe);
                AccessibilityUtils.requestAccessibilityFocus(binding.btnMediaPlayToggle);
                AccessibilityUtils.announce(
                        binding.btnMediaPlayToggle, binding.btnMediaPlayToggle.getText());
            }
        });
        binding.btnMediaPlayToggle.setOnClickListener(v -> {
            mediaController.toggleInlineWebPlayer(currentRecipe);
            AccessibilityUtils.announce(
                    binding.btnMediaPlayToggle, binding.btnMediaPlayToggle.getText());
        });

        binding.btnDeleteRecipe.setOnClickListener(v -> confirmDeletion());

        binding.btnAddToGroceryList.setOnClickListener(v -> addIngredientsToGroceryList());
        binding.btnAddToMealPlan.setOnClickListener(v -> showAddToMealPlanDialog());

        binding.btnSpeakInstructions.setOnClickListener(v -> toggleSpeakInstructions());
        binding.btnPrevStep.setOnClickListener(v -> speakStepAt(currentStepIndex - 1));
        binding.btnNextStep.setOnClickListener(v -> speakStepAt(currentStepIndex + 1));

        // Step-by-Step Cooking Mode Overlay
        binding.btnCookingMode.setOnClickListener(v -> openCookingMode());
        binding.cookingMode.btnCookingIngredients.setOnClickListener(v -> showCookingIngredientsSheet());
        binding.cookingMode.btnCookingStepTimer.setOnClickListener(v -> {
            if (detectedStepTimerMinutes > 0 && timerController != null) {
                timerController.startCountdownMinutes(detectedStepTimerMinutes);
            }
        });
        binding.cookingMode.btnExitCookingMode.setOnClickListener(v -> closeCookingMode());
        binding.cookingMode.switchCookingKeepScreenOn.setOnCheckedChangeListener((btn, isChecked) -> {
            if (binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE) {
                updateCookingMode(isChecked);
            }
        });
        binding.cookingMode.btnCookingPrev.setOnClickListener(v -> {
            if (currentStepIndex > 0) {
                currentStepIndex--;
                updateStepIndicator();
                renderCookingOverlayStep();
            }
        });
        binding.cookingMode.btnCookingNext.setOnClickListener(v -> {
            if (currentStepIndex + 1 < instructionSteps.size()) {
                currentStepIndex++;
                updateStepIndicator();
                renderCookingOverlayStep();
            }
        });
        binding.cookingMode.btnCookingSpeak.setOnClickListener(v -> {
            isTtsPlayingAll = false;
            speakStepAt(currentStepIndex);
        });
    }

    private void duplicateCurrentRecipe() {
        if (currentRecipe == null) return;
        String copyName = getString(R.string.duplicate_recipe_name_format, currentRecipe.getName());
        RecipeEntity copy = RecipeDetailHelper.duplicateOf(currentRecipe, copyName);

        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(getApplicationContext());
            long newId = database.recipeDao().insertRecipe(copy);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || newId <= 0) return;
                recipeId = (int) newId;
                lastBaseServings = -1;
                if (mediaController != null) {
                    mediaController.resetMediaState();
                }
                observeCurrentRecipe();
                Toast.makeText(this, getString(R.string.toast_recipe_duplicated, copyName), Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void updateUnitToggleLabel() {
        binding.btnToggleUnits.setText(useMetricUnits
                ? R.string.unit_toggle_metric
                : R.string.unit_toggle_original);
    }

    private void openCookingMode() {
        renderCookingOverlayStep();
        showCookingOverlay(true);
    }

    private void showCookingOverlay(boolean keepScreenOn) {
        binding.topBar.setVisibility(View.GONE);
        binding.scrollDetailContent.setVisibility(View.GONE);
        // Set the switch before showing the overlay so its listener stays a no-op here.
        binding.cookingMode.switchCookingKeepScreenOn.setChecked(keepScreenOn);
        binding.cookingMode.layoutCookingOverlay.setVisibility(View.VISIBLE);
        updateCookingMode(keepScreenOn);
        timerController.renderTimerText();
        AccessibilityUtils.requestAccessibilityFocus(binding.cookingMode.txtCookingStepBody);
    }

    private void closeCookingMode() {
        binding.cookingMode.layoutCookingOverlay.setVisibility(View.GONE);
        binding.topBar.setVisibility(View.VISIBLE);
        binding.scrollDetailContent.setVisibility(View.VISIBLE);
        updateCookingMode(ThemeHelper.isCookingModeEnabled(this));
        AccessibilityUtils.requestAccessibilityFocus(binding.btnCookingMode);
        AccessibilityUtils.announce(
                binding.getRoot(), getString(R.string.announce_cooking_mode_closed));
    }

    private void showCookingIngredientsSheet() {
        if (currentRecipe == null) return;
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(this);
        String servingsLabel = getResources().getQuantityString(
                R.plurals.servings_count_plurals, servingCount, servingCount);
        header.setText(getString(
                R.string.cooking_ingredients_header_format,
                getString(R.string.label_ingredients_checklist),
                servingsLabel));
        header.setTextSize(18f);
        AccessibilityUtils.setHeading(header);
        header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
        header.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain));
        container.addView(header);

        ScrollView scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        scrollParams.topMargin = (int) (12 * density);
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);

        List<String> lines = RecipeScalerUtil.parseIngredientLines(currentRecipe.getIngredients());
        int mainColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain);
        int secondaryColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextSecondary);
        if (lines.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.cooking_ingredients_empty);
            empty.setTextColor(secondaryColor);
            empty.setTextSize(15f);
            listLayout.addView(empty);
        } else {
            int baseServings = getBaseServings();
            for (String line : lines) {
                String scaled = RecipeScalerUtil.scaleAndConvertIngredientLine(
                        line, baseServings, servingCount, useMetricUnits);
                CheckBox cb = new CheckBox(this);
                cb.setText(scaled);
                cb.setTextSize(16f);
                cb.setTextColor(mainColor);
                cb.setPadding(8, 12, 8, 12);
                cb.setMinHeight((int) (48 * density));
                cb.setOnCheckedChangeListener((btn, isChecked) -> {
                    if (isChecked) {
                        cb.setPaintFlags(cb.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                    } else {
                        cb.setPaintFlags(cb.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                    }
                });
                listLayout.addView(cb);
            }
        }

        scrollView.addView(listLayout);
        container.addView(scrollView);

        sheet.setContentView(container);
        sheet.show();
    }

    private void renderCookingOverlayStep() {
        if (instructionSteps.isEmpty()) {
            binding.cookingMode.txtCookingStepBadge.setText(R.string.cooking_mode_title);
            binding.cookingMode.txtCookingStepBody.setText(R.string.cooking_mode_no_steps);
            binding.cookingMode.txtCookingStepBody.setContentDescription(
                    getString(R.string.cooking_mode_no_steps));
            binding.cookingMode.btnCookingPrev.setEnabled(false);
            binding.cookingMode.btnCookingNext.setEnabled(false);
            binding.cookingMode.btnCookingSpeak.setEnabled(false);
            detectedStepTimerMinutes = 0;
            binding.cookingMode.btnCookingStepTimer.setVisibility(View.GONE);
            return;
        }
        currentStepIndex = RecipeDetailHelper.clampStepIndex(
                currentStepIndex, instructionSteps.size());
        String activeStep = instructionSteps.get(currentStepIndex);
        binding.cookingMode.txtCookingStepBadge.setText(getString(
                R.string.tts_step_indicator, currentStepIndex + 1, instructionSteps.size()));
        binding.cookingMode.txtCookingStepBody.setText(activeStep);
        binding.cookingMode.txtCookingStepBody.setContentDescription(getString(
                R.string.desc_cooking_step,
                binding.cookingMode.txtCookingStepBadge.getText(),
                activeStep));
        binding.cookingMode.btnCookingPrev.setEnabled(currentStepIndex > 0);
        binding.cookingMode.btnCookingNext.setEnabled(currentStepIndex + 1 < instructionSteps.size());
        binding.cookingMode.btnCookingSpeak.setEnabled(true);

        detectedStepTimerMinutes = CookingTimerController.extractStepDurationMinutes(activeStep);
        if (detectedStepTimerMinutes > 0) {
            binding.cookingMode.btnCookingStepTimer.setText(
                    getString(R.string.action_start_step_timer, detectedStepTimerMinutes));
            binding.cookingMode.btnCookingStepTimer.setVisibility(View.VISIBLE);
        } else {
            binding.cookingMode.btnCookingStepTimer.setVisibility(View.GONE);
        }
    }

    private void initTextToSpeech() {
        if (MimoTtsClient.isAvailable(this)) {
            // MiMo TTS streams synthesized WAV audio over HTTP instead of using
            // the platform on-device TextToSpeech engine.
            isTtsReady = true;
            return;
        }
        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS && textToSpeech != null) {
                // Read aloud follows the selected app language. Hindi uses a
                // Hindi India voice when one is installed, with a clear
                // message instead of silent English sounding Hindi text.
                Locale wanted = TtsLanguageHelper.resolveLocale(
                        TtsLanguageHelper.getSelectedLanguage(this), Locale.getDefault());
                ttsLocale = wanted;
                ttsUsedFallbackLanguage = false;
                android.speech.tts.Voice voice =
                        TtsLanguageHelper.pickVoice(textToSpeech.getVoices(), wanted);
                if (voice != null) {
                    textToSpeech.setVoice(voice);
                }
                int langResult = TextToSpeech.LANG_NOT_SUPPORTED;
                for (Locale candidate : TtsLanguageHelper.fallbackChain(wanted)) {
                    langResult = textToSpeech.setLanguage(candidate);
                    if (TtsLanguageHelper.isLanguageUsable(langResult)) {
                        ttsLocale = candidate;
                        ttsUsedFallbackLanguage =
                                !candidate.getLanguage().equals(wanted.getLanguage());
                        break;
                    }
                }
                isTtsReady = TtsLanguageHelper.isLanguageUsable(langResult);
                String selectedLang = TtsLanguageHelper.getSelectedLanguage(this);
                if (isTtsReady && ttsUsedFallbackLanguage) {
                    if (TtsLanguageHelper.LANGUAGE_HINDI.equals(selectedLang)) {
                        Toast.makeText(this, R.string.toast_tts_hindi_voice_missing,
                                Toast.LENGTH_LONG).show();
                    } else if (TtsLanguageHelper.LANGUAGE_MARATHI.equals(selectedLang)) {
                        Toast.makeText(this, R.string.toast_tts_marathi_voice_missing,
                                Toast.LENGTH_LONG).show();
                    }
                }
                textToSpeech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) {}

                    @Override
                    public void onDone(String utteranceId) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (isTtsPlayingAll && currentStepIndex + 1 < instructionSteps.size()) {
                                speakStepAt(currentStepIndex + 1);
                            } else {
                                isTtsPlayingAll = false;
                                binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
                            }
                        });
                    }

                    @Override
                    public void onError(String utteranceId) {
                        runOnUiThread(() -> {
                            isTtsPlayingAll = false;
                            binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
                        });
                    }
                });
            }
        });
    }

    private void refreshInstructionSteps(RecipeEntity recipe) {
        instructionSteps.clear();
        instructionSteps.addAll(RecipeScalerUtil.parseInstructionSteps(
                recipe.getInstructions(), recipe.getCookingNotes()));
        if (!instructionSteps.isEmpty()) {
            // Keep a restored step, clamped if the recipe now has fewer steps.
            currentStepIndex = RecipeDetailHelper.clampStepIndex(
                    currentStepIndex, instructionSteps.size());
        }
        binding.layoutTtsStepControls.setVisibility(instructionSteps.size() > 1 ? View.VISIBLE : View.GONE);
        updateStepIndicator();
        if (binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE) {
            renderCookingOverlayStep();
        }
    }

    private void updateStepIndicator() {
        if (!instructionSteps.isEmpty()) {
            currentStepIndex = RecipeDetailHelper.clampStepIndex(
                    currentStepIndex, instructionSteps.size());
            binding.txtTtsStepIndicator.setText(
                    getString(R.string.tts_step_indicator, currentStepIndex + 1, instructionSteps.size()));
            binding.txtTtsActiveStep.setText(instructionSteps.get(currentStepIndex));
            binding.txtTtsActiveStep.setContentDescription(getString(
                    R.string.desc_cooking_step,
                    binding.txtTtsStepIndicator.getText(),
                    instructionSteps.get(currentStepIndex)));
        }
    }

    private void speakStepAt(int index) {
        if (instructionSteps.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_instructions_tts, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!MimoTtsClient.isAvailable(this) && (textToSpeech == null || !isTtsReady)) {
            Toast.makeText(this, R.string.toast_tts_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        currentStepIndex = RecipeDetailHelper.clampStepIndex(index, instructionSteps.size());
        updateStepIndicator();
        if (binding.cookingMode.layoutCookingOverlay.getVisibility() == View.VISIBLE) {
            renderCookingOverlayStep();
        }
        String stepText = TtsLanguageHelper.spokenStep(
                getString(R.string.tts_step_indicator,
                        currentStepIndex + 1, instructionSteps.size()),
                instructionSteps.get(currentStepIndex), ttsLocale);
        binding.btnSpeakInstructions.setText(R.string.action_stop_reading);
        if (MimoTtsClient.isAvailable(this)) {
            speakWithMimo(stepText);
        } else {
            textToSpeech.speak(stepText, TextToSpeech.QUEUE_FLUSH, null,
                    TTS_STEP_UTTERANCE_PREFIX + currentStepIndex);
        }
    }

    private void speakWithMimo(String stepText) {
        stopMimoPlayback();
        final int requestId = mimoRequestId;
        MimoTtsClient.synthesize(this, stepText, new MimoTtsClient.Callback() {
            @Override
            public void onSuccess(File audioFile) {
                if (isFinishing() || isDestroyed() || requestId != mimoRequestId) return;
                MediaPlayer player = new MediaPlayer();
                mimoMediaPlayer = player;
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
                player.setOnCompletionListener(mp -> runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || requestId != mimoRequestId) return;
                    if (isTtsPlayingAll && currentStepIndex + 1 < instructionSteps.size()) {
                        speakStepAt(currentStepIndex + 1);
                    } else {
                        isTtsPlayingAll = false;
                        binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
                    }
                }));
                player.setOnErrorListener((mp, what, extra) -> {
                    onMimoPlaybackError(requestId, getString(R.string.mimo_tts_error_playback));
                    return true;
                });
                try {
                    player.setDataSource(audioFile.getAbsolutePath());
                    player.prepare();
                    player.start();
                } catch (IOException e) {
                    onMimoPlaybackError(requestId, getString(R.string.mimo_tts_error_playback));
                }
            }

            @Override
            public void onError(String message) {
                onMimoPlaybackError(requestId, message);
            }
        });
    }

    private void onMimoPlaybackError(int requestId, String message) {
        if (isFinishing() || isDestroyed() || requestId != mimoRequestId) return;
        stopMimoPlayback();
        isTtsPlayingAll = false;
        binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void stopMimoPlayback() {
        mimoRequestId++;
        if (mimoMediaPlayer != null) {
            mimoMediaPlayer.release();
            mimoMediaPlayer = null;
        }
    }

    private void toggleSpeakInstructions() {
        if (MimoTtsClient.isAvailable(this)) {
            if (isTtsPlayingAll || (mimoMediaPlayer != null && mimoMediaPlayer.isPlaying())) {
                stopMimoPlayback();
                isTtsPlayingAll = false;
                binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
            } else if (!instructionSteps.isEmpty()) {
                isTtsPlayingAll = true;
                speakStepAt(currentStepIndex);
            } else {
                Toast.makeText(this, R.string.toast_no_instructions_tts, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (textToSpeech == null || !isTtsReady) {
            Toast.makeText(this, R.string.toast_tts_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        if (textToSpeech.isSpeaking() || isTtsPlayingAll) {
            isTtsPlayingAll = false;
            textToSpeech.stop();
            binding.btnSpeakInstructions.setText(R.string.action_read_aloud);
        } else if (!instructionSteps.isEmpty()) {
            isTtsPlayingAll = true;
            speakStepAt(currentStepIndex);
        } else {
            Toast.makeText(this, R.string.toast_no_instructions_tts, Toast.LENGTH_SHORT).show();
        }
    }

    private void copyIngredientsToClipboard() {
        if (currentRecipe == null) {
            Toast.makeText(this, R.string.toast_no_valid_ingredients, Toast.LENGTH_SHORT).show();
            return;
        }
        String clipboardText = RecipeScalerUtil.formatIngredientsForClipboard(
                currentRecipe.getIngredients(), getBaseServings(), servingCount, useMetricUnits);
        if (clipboardText.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_valid_ingredients, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, R.string.toast_ingredients_copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(
                getString(R.string.action_copy_ingredients), clipboardText));
        Toast.makeText(this, R.string.toast_ingredients_copied, Toast.LENGTH_SHORT).show();
    }

    private void addIngredientsToGroceryList() {
        if (currentRecipe == null || !RecipeDetailHelper.hasText(currentRecipe.getIngredients())) {
            Toast.makeText(this, R.string.toast_no_ingredients_to_add, Toast.LENGTH_SHORT).show();
            return;
        }

        List<String> candidateNames = RecipeDetailHelper.scaledIngredientLines(
                currentRecipe.getIngredients(), getBaseServings(), servingCount, useMetricUnits);

        if (candidateNames.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_valid_ingredients, Toast.LENGTH_SHORT).show();
            return;
        }

        final String recipeName = currentRecipe.getName();
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(getApplicationContext());
            Set<String> existingKeys = RecipeDetailHelper.unpurchasedGroceryKeys(
                    database.groceryDao().getAllGroceryItemsList());
            List<PantryItemEntity> pantryItems = database.pantryDao().getAllPantryItemsList();
            List<RecipeDetailHelper.GroceryCandidateState> states =
                    RecipeDetailHelper.classifyGroceryCandidates(
                            candidateNames, existingKeys, pantryItems);

            CharSequence[] labels = new CharSequence[candidateNames.size()];
            boolean[] checked = new boolean[candidateNames.size()];
            for (int i = 0; i < candidateNames.size(); i++) {
                String candidate = candidateNames.get(i);
                RecipeDetailHelper.GroceryCandidateState state = states.get(i);
                if (state == RecipeDetailHelper.GroceryCandidateState.ON_LIST) {
                    labels[i] = getString(R.string.label_ingredient_on_grocery_format, candidate);
                } else if (state == RecipeDetailHelper.GroceryCandidateState.IN_PANTRY) {
                    labels[i] = getString(R.string.label_ingredient_in_pantry_format, candidate);
                } else {
                    labels[i] = candidate;
                }
                checked[i] = state == RecipeDetailHelper.GroceryCandidateState.NEW;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.dialog_select_grocery_ingredients_title)
                        .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) ->
                                checked[which] = isChecked)
                        .setPositiveButton(R.string.action_add_selected, (dialog, which) -> {
                            List<String> selectedNames = new ArrayList<>();
                            for (int i = 0; i < checked.length; i++) {
                                if (checked[i]) {
                                    selectedNames.add(candidateNames.get(i));
                                }
                            }
                            if (selectedNames.isEmpty()) {
                                Toast.makeText(this, R.string.toast_no_ingredients_selected, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            insertSelectedIngredientsToGrocery(selectedNames, recipeName);
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
            });
        });
    }

    private void insertSelectedIngredientsToGrocery(List<String> selectedNames, String recipeName) {
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(getApplicationContext());
            Set<String> existingKeys = RecipeDetailHelper.unpurchasedGroceryKeys(
                    database.groceryDao().getAllGroceryItemsList());
            RecipeDetailHelper.GroceryInsertPlan plan =
                    RecipeDetailHelper.planGroceryInsert(selectedNames, existingKeys, recipeName);

            if (!plan.itemsToAdd.isEmpty()) {
                database.groceryDao().insertGroceryItems(plan.itemsToAdd);
            }

            final int added = plan.itemsToAdd.size();
            final int dupSkipped = plan.skippedDuplicates;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    if (dupSkipped > 0) {
                        String msg = getResources().getQuantityString(
                                R.plurals.toast_grocery_skipped_duplicates_plurals, added, added, dupSkipped);
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    } else {
                        String msg = getResources().getQuantityString(
                                R.plurals.toast_added_ingredients_grocery_plurals, added, added, recipeName);
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        });
    }

    private void showAddToMealPlanDialog() {
        if (currentRecipe == null) return;

        String[] localizedDays = new String[]{
                getString(R.string.day_monday), getString(R.string.day_tuesday),
                getString(R.string.day_wednesday), getString(R.string.day_thursday),
                getString(R.string.day_friday), getString(R.string.day_saturday),
                getString(R.string.day_sunday)
        };
        String[] localizedMeals = new String[]{
                getString(R.string.meal_breakfast), getString(R.string.meal_lunch),
                getString(R.string.meal_snacks), getString(R.string.meal_dinner)
        };

        final int[] selectedDayIdx = {0};
        final int[] selectedMealIdx = {0};

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_select_day_title)
                .setSingleChoiceItems(localizedDays, 0, (dialog, which) -> selectedDayIdx[0] = which)
                .setPositiveButton(R.string.action_next, (dialog, which) -> {
                    String canonicalDay = RecipeDetailHelper.CANONICAL_DAYS[selectedDayIdx[0]];
                    String displayDay = localizedDays[selectedDayIdx[0]];
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(getString(R.string.dialog_select_meal_type_title, displayDay))
                            .setSingleChoiceItems(localizedMeals, 0, (d2, w2) -> selectedMealIdx[0] = w2)
                            .setPositiveButton(R.string.action_save, (d2, w2) -> {
                                String canonicalMeal = MealPlanFormatterUtil.CANONICAL_MEAL_TYPES[selectedMealIdx[0]];
                                String displayMeal = localizedMeals[selectedMealIdx[0]];
                                saveMealPlan(canonicalDay, canonicalMeal, displayDay, displayMeal);
                            })
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void saveMealPlan(String day, String mealType, String displayDay, String displayMeal) {
        if (currentRecipe == null) return;
        final int rId = currentRecipe.getId();
        final String rName = currentRecipe.getName();
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            AppDatabase database = AppDatabase.getInstance(getApplicationContext());
            MealPlanEntity plan = new MealPlanEntity(day, mealType, rId, rName);
            database.mealPlanDao().insertOrUpdateMealPlan(plan);
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, getString(R.string.toast_meal_planned, rName, displayDay, displayMeal), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void confirmDeletion() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_delete_recipe_title)
                .setMessage(R.string.dialog_delete_recipe_message)
                .setPositiveButton(R.string.action_delete, (dialog, which) -> {
                    if (currentRecipe != null) {
                        if (getCallingActivity() != null) {
                            Intent resultIntent = new Intent();
                            resultIntent.putExtra(EXTRA_RECIPE_ID, currentRecipe.getId());
                            setResult(RESULT_RECIPE_DELETED, resultIntent);
                            finish();
                        } else {
                            recipeViewModel.deleteRecipe(currentRecipe);
                            Toast.makeText(this, R.string.toast_recipe_deleted, Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void setupViewModel() {
        recipeViewModel = new ViewModelProvider(this).get(RecipeViewModel.class);
        observeCurrentRecipe();
    }

    private void observeCurrentRecipe() {
        if (observedRecipeLiveData != null) {
            observedRecipeLiveData.removeObservers(this);
        }
        observedRecipeLiveData = recipeViewModel.getRecipeById(recipeId);
        observedRecipeLiveData.observe(this, recipe -> {
            if (recipe != null) {
                currentRecipe = recipe;
                if (recipe.getServings() != lastBaseServings) {
                    lastBaseServings = recipe.getServings();
                    servingCount = recipe.getServings();
                }
                populateRecipeDetails(recipe);
            }
        });
    }

    private void populateRecipeDetails(RecipeEntity recipe) {
        setTitle(recipe.getName());
        binding.txtDetailTitle.setText(recipe.getName());
        binding.imgRecipeHero.setContentDescription(
                getString(R.string.desc_recipe_photo_for, recipe.getName()));
        binding.layoutVideoPlayOverlay.setContentDescription(
                getString(R.string.desc_play_recipe_video, recipe.getName()));
        binding.btnDetailShare.setContentDescription(
                getString(R.string.desc_share_recipe, recipe.getName()));
        binding.btnDetailDuplicate.setContentDescription(
                getString(R.string.desc_duplicate_recipe, recipe.getName()));
        binding.txtDetailChef.setText(getString(R.string.label_chef_prefix, recipe.getChef()));
        binding.txtDetailCategory.setText(RecipeAdapter.localizeCategory(this, recipe.getCategory()));

        List<String> metaParts = new ArrayList<>();
        if (recipe.getPrepTimeMinutes() > 0) {
            metaParts.add(getString(R.string.meta_prep_mins, recipe.getPrepTimeMinutes()));
        }
        if (recipe.getCookTimeMinutes() > 0) {
            metaParts.add(getString(R.string.meta_cook_mins, recipe.getCookTimeMinutes()));
        }
        if (RecipeDetailHelper.hasText(recipe.getDifficulty())) {
            metaParts.add(RecipeAdapter.localizeDifficulty(this, recipe.getDifficulty()));
        }
        if (RecipeDetailHelper.hasText(recipe.getOccasion())) {
            metaParts.add(getString(R.string.meta_occasion, recipe.getOccasion().trim()));
        }
        metaParts.add(getString(R.string.meta_servings, recipe.getServings()));

        binding.txtDetailMeta.setText(RecipeDetailHelper.joinMetaParts(metaParts));
        binding.txtDetailMeta.setVisibility(View.VISIBLE);

        binding.btnDetailFavorite.setImageResource(
                recipe.isFavorite() ? R.drawable.ic_star_filled : R.drawable.ic_star_outline
        );
        binding.btnDetailFavorite.setContentDescription(getString(
                recipe.isFavorite()
                        ? R.string.desc_remove_from_favorites
                        : R.string.desc_add_to_favorites,
                recipe.getName()));
        AccessibilityUtils.setStateDescription(binding.btnDetailFavorite, getString(
                recipe.isFavorite() ? R.string.a11y_favorite : R.string.a11y_not_favorite));

        if (RecipeDetailHelper.hasText(recipe.getSecretTip())) {
            binding.cardSecretTip.setVisibility(View.VISIBLE);
            binding.txtDetailSecretTip.setText(recipe.getSecretTip());
        } else {
            binding.cardSecretTip.setVisibility(View.GONE);
        }

        updateServingDisplay();

        if (RecipeDetailHelper.hasText(recipe.getCookingNotes())) {
            binding.cardNotes.setVisibility(View.VISIBLE);
            binding.txtDetailNotes.setText(recipe.getCookingNotes());
        } else {
            binding.cardNotes.setVisibility(View.GONE);
        }

        if (RecipeDetailHelper.hasText(recipe.getInstructions())) {
            binding.txtDetailInstructions.setText(recipe.getInstructions());
        } else {
            binding.txtDetailInstructions.setText(R.string.empty_instructions_placeholder);
        }
        refreshInstructionSteps(recipe);

        String vp = LinkParserUtil.normalizeWebUrl(recipe.getVideoPath());
        boolean isWebUrl = vp.startsWith("http://") || vp.startsWith("https://");
        binding.btnOpenExternal.setVisibility(isWebUrl ? View.VISIBLE : View.GONE);
        if (isWebUrl) {
            String src = LinkParserUtil.detectSource(vp);
            binding.btnOpenExternal.setText(RecipeMediaController.openActionResForSource(src));
        }

        mediaController.handleVideoPlayback(recipe);
    }

    private void populateNutrition(RecipeEntity recipe) {
        int baseServings = recipe.getServings();
        List<String> parts = new ArrayList<>();
        if (RecipeDetailHelper.hasText(recipe.getCalories())) {
            String cal = RecipeScalerUtil.scaleNutritionValue(recipe.getCalories(), baseServings, servingCount);
            parts.add(getString(R.string.nut_calories_format, cal));
        }
        if (RecipeDetailHelper.hasText(recipe.getProtein())) {
            String prot = RecipeScalerUtil.scaleNutritionValue(recipe.getProtein(), baseServings, servingCount);
            parts.add(getString(R.string.nut_protein_format, prot));
        }
        if (RecipeDetailHelper.hasText(recipe.getCarbs())) {
            String carbs = RecipeScalerUtil.scaleNutritionValue(recipe.getCarbs(), baseServings, servingCount);
            parts.add(getString(R.string.nut_carbs_format, carbs));
        }
        if (RecipeDetailHelper.hasText(recipe.getFats())) {
            String fats = RecipeScalerUtil.scaleNutritionValue(recipe.getFats(), baseServings, servingCount);
            parts.add(getString(R.string.nut_fats_format, fats));
        }

        if (!parts.isEmpty()) {
            binding.cardNutrition.setVisibility(View.VISIBLE);
            binding.txtDetailNutrition.setText(RecipeDetailHelper.joinNutritionParts(parts));
        } else {
            binding.cardNutrition.setVisibility(View.GONE);
        }
    }

    private void populateIngredientsChecklist(String rawIngredients) {
        binding.layoutIngredientsContainer.removeAllViews();

        int mainTextColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain);
        int secondaryTextColor = ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextSecondary);

        if (!RecipeDetailHelper.hasText(rawIngredients)) {
            TextView emptyText = new TextView(this);
            emptyText.setText(R.string.empty_ingredients_placeholder);
            emptyText.setTextColor(secondaryTextColor);
            binding.layoutIngredientsContainer.addView(emptyText);
            return;
        }

        int baseServings = getBaseServings();
        List<String> items = RecipeScalerUtil.parseIngredientLines(rawIngredients);
        for (String trimmed : items) {
            String scaledText = RecipeScalerUtil.scaleAndConvertIngredientLine(
                    trimmed, baseServings, servingCount, useMetricUnits);

            CheckBox checkBox = new CheckBox(this);
            checkBox.setText(scaledText);
            checkBox.setTextColor(mainTextColor);
            checkBox.setPadding(8, 8, 8, 8);
            checkBox.setMinHeight(
                    (int) (48 * getResources().getDisplayMetrics().density));

            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) {
                    checkBox.setPaintFlags(checkBox.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                } else {
                    checkBox.setPaintFlags(checkBox.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                }
            });

            binding.layoutIngredientsContainer.addView(checkBox);
        }
    }

    private void shareRecipe(RecipeEntity recipe) {
        String[] options = new String[]{
                getString(R.string.option_share_plain_text),
                getString(R.string.option_share_markdown),
                getString(R.string.option_share_zip_bundle),
                getString(R.string.option_export_markdown),
                getString(R.string.option_export_html)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_share_export_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        sharePlainTextRecipe(recipe);
                    } else if (which == 1) {
                        String md = RecipeScalerUtil.formatRecipeMarkdown(recipe, servingCount, useMetricUnits);
                        Intent shareIntent = new Intent(Intent.ACTION_SEND);
                        shareIntent.setType(MIME_TEXT_PLAIN);
                        shareIntent.putExtra(Intent.EXTRA_SUBJECT, recipe.getName());
                        shareIntent.putExtra(Intent.EXTRA_TEXT, md);
                        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_recipe_chooser)));
                    } else if (which == 2) {
                        shareRecipeZipBundle(recipe);
                    } else if (which == 3) {
                        createMarkdownLauncher.launch(
                                RecipeScalerUtil.suggestSafeExportFilename(recipe.getName(), "md"));
                    } else if (which == 4) {
                        createHtmlLauncher.launch(
                                RecipeScalerUtil.suggestSafeExportFilename(recipe.getName(), "html"));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void shareRecipeZipBundle(RecipeEntity recipe) {
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            File bundleFile = BackupHelper.exportSingleRecipeBundleToCache(getApplicationContext(), recipe, true);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (bundleFile == null || !bundleFile.exists()) {
                    Toast.makeText(this, R.string.toast_share_bundle_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                Uri contentUri = FileProvider.getUriForFile(
                        this,
                        getPackageName() + ".fileprovider",
                        bundleFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("application/zip");
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, recipe.getName());
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(shareIntent, getString(R.string.share_recipe_chooser)));
            });
        });
    }

    private void sharePlainTextRecipe(RecipeEntity recipe) {
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                getString(R.string.label_chef_prefix, recipe.getChef()),
                getString(R.string.label_ingredients_checklist),
                getString(R.string.label_instructions),
                RecipeDetailHelper.hasText(recipe.getOccasion())
                        ? getString(R.string.meta_occasion, recipe.getOccasion().trim())
                        : null,
                getString(R.string.label_moms_secret_tip),
                getString(R.string.label_additional_notes),
                getString(R.string.share_footer));
        String shareText = RecipeDetailHelper.buildPlainTextShare(recipe, labels,
                RecipeDetailHelper.scaledIngredientLines(
                        recipe.getIngredients(), getBaseServings(), servingCount, useMetricUnits));

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType(MIME_TEXT_PLAIN);
        shareIntent.putExtra(Intent.EXTRA_TEXT, shareText);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_recipe_chooser)));
    }

    private void writeRecipeExportToUri(Uri uri, String content) {
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            boolean success = false;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out != null) {
                    out.write(content.getBytes(StandardCharsets.UTF_8));
                    success = true;
                }
            } catch (Exception e) {
                Log.e(TAG, "Error exporting recipe: " + e.getMessage());
            }
            final boolean ok = success;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this,
                            ok ? R.string.toast_recipe_exported : R.string.toast_recipe_export_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (mediaController != null) {
            mediaController.onStop(currentRecipe);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timerController != null) {
            timerController.destroy();
        }
        stopMimoPlayback();
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        if (mediaController != null) {
            mediaController.destroy();
        }
    }
}
