// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.annapurna.databinding.DialogPantryImportBinding;
import com.example.annapurna.databinding.DialogPantryItemBinding;
import com.example.annapurna.databinding.FragmentPantryBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Dedicated pantry tab for managing in-stock staples, quantities and expiry dates. */
public class PantryFragment extends Fragment {

    public static final String ARG_IN_TAB_MODE = "arg_in_tab_mode";

    static final int FILTER_ALL = 0;
    static final int FILTER_IN_STOCK = 1;
    static final int FILTER_EXPIRING = 2;
    static final int FILTER_EXPIRED = 3;
    static final int FILTER_OUT_OF_STOCK = 4;

    private static final int MENU_EDIT = 1;
    private static final int MENU_SET_EXPIRY = 2;
    private static final int MENU_CLEAR_EXPIRY = 3;
    private static final int MENU_DELETE = 4;

    public static PantryFragment newInstance(boolean inTabMode) {
        PantryFragment fragment = new PantryFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IN_TAB_MODE, inTabMode);
        fragment.setArguments(args);
        return fragment;
    }

    private FragmentPantryBinding binding;
    private AppDatabase db;
    private ExecutorService diskExecutor;
    private PantryAdapter pantryAdapter;
    private List<PantryItemEntity> allPantryItems = new ArrayList<>();
    private int currentFilter = FILTER_ALL;
    private boolean askedNotificationPermissionThisSession = false;
    private static final String DIR_PANTRY_IMAGES = "pantry_images";

    private DialogPantryItemBinding createDialogBinding;
    private File pendingPhotoFile;
    private DialogPantryItemBinding pickerDialogBinding;
    private String[] pickerDialogImageUri;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted) && diskExecutor != null) {
                    diskExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(
                            requireContext().getApplicationContext()));
                }
            });

    private final ActivityResultLauncher<Uri> takePhotoLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (success && pendingPhotoFile != null && createDialogBinding != null) {
                    recognizePantryPhoto(createDialogBinding, pendingPhotoFile);
                } else if (createDialogBinding != null) {
                    createDialogBinding.pbPantryPhoto.setVisibility(View.GONE);
                }
            });

    /** Lets the user pick a photo for the pantry item being created/edited. */
    private final ActivityResultLauncher<String> pantryImagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                DialogPantryItemBinding dialog = pickerDialogBinding;
                String[] holder = pickerDialogImageUri;
                if (uri == null || dialog == null || holder == null || !isAdded()) return;
                final Context appContext = requireContext().getApplicationContext();
                diskExecutor.execute(() -> {
                    String copied = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                            appContext, uri, DIR_PANTRY_IMAGES, "pantry_img_", ".jpg",
                            LocalMediaStorageHelper.MAX_LOCAL_PHOTO_COPY_BYTES);
                    requireActivity().runOnUiThread(() -> {
                        if (isActivityUnavailable() || pickerDialogBinding != dialog) return;
                        if (copied == null) {
                            Toast.makeText(requireContext(), R.string.pantry_image_pick_failed,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        holder[0] = copied;
                        updatePantryImagePreview(dialog, copied);
                    });
                });
            });

    private boolean isActivityUnavailable() {
        return !isAdded() || requireActivity().isFinishing() || requireActivity().isDestroyed();
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPantryBinding.inflate(inflater, container, false);
        db = AppDatabase.getInstance(requireContext().getApplicationContext());
        diskExecutor = ((AnnapurnaApp) requireActivity().getApplication()).getDiskIOExecutor();

        AccessibilityUtils.setHeading(binding.tvPantryTitle);
        Bundle args = getArguments();
        if (args != null && args.getBoolean(ARG_IN_TAB_MODE)) {
            binding.btnPantryBack.setVisibility(View.GONE);
        } else {
            binding.btnPantryBack.setOnClickListener(v -> requireActivity().finish());
        }

        binding.btnPantryClearSearch.setOnClickListener(v -> binding.etPantrySearch.setText(""));
        binding.btnPantryImport.setOnClickListener(v -> showPantryImportDialog());
        binding.etPantrySearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.btnPantryClearSearch.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                refreshList();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        binding.chipGroupPantryFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            if (checkedId == R.id.chipPantryInStock) currentFilter = FILTER_IN_STOCK;
            else if (checkedId == R.id.chipPantryExpiring) currentFilter = FILTER_EXPIRING;
            else if (checkedId == R.id.chipPantryExpired) currentFilter = FILTER_EXPIRED;
            else if (checkedId == R.id.chipPantryOutOfStock) currentFilter = FILTER_OUT_OF_STOCK;
            else currentFilter = FILTER_ALL;
            refreshList();
        });

        pantryAdapter = new PantryAdapter(new PantryAdapter.OnPantryItemClickListener() {
            @Override
            public void onAvailabilityChanged(PantryItemEntity item, boolean available) {
                diskExecutor.execute(() -> {
                    item.setAvailable(available);
                    db.pantryDao().updatePantryItem(item);
                });
                AccessibilityUtils.announce(binding.getRoot(), getString(
                        available ? R.string.pantry_stat_in_stock : R.string.pantry_stat_out_of_stock,
                        item.getName()));
            }

            @Override
            public void onMoreClicked(View anchor, PantryItemEntity item) {
                showItemMenu(anchor, item);
            }
        });
        binding.rvPantryList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPantryList.setAdapter(pantryAdapter);

        db.pantryDao().getAllPantryItems().observe(getViewLifecycleOwner(), items -> {
            allPantryItems = items != null ? items : new ArrayList<>();
            refreshList();
        });
        return binding.getRoot();
    }

    private void refreshList() {
        long now = System.currentTimeMillis();
        int inStock = 0;
        int expiring = 0;
        int expired = 0;
        for (PantryItemEntity item : allPantryItems) {
            if (item.isAvailable()) inStock++;
            if (isExpiringSoon(item, now)) expiring++;
            if (PantryExpiryUtil.isExpired(item, now)) expired++;
        }
        binding.tvPantryStatInStock.setText(String.valueOf(inStock));
        binding.tvPantryStatExpiring.setText(String.valueOf(expiring));
        binding.tvPantryStatExpired.setText(String.valueOf(expired));

        String query = binding.etPantrySearch.getText() != null
                ? binding.etPantrySearch.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        List<PantryItemEntity> filtered = new ArrayList<>();
        for (PantryItemEntity item : allPantryItems) {
            if (!matchesFilter(item, currentFilter, now)) continue;
            String name = item.getName() == null ? "" : item.getName().toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !name.contains(query)) continue;
            filtered.add(item);
        }
        List<PantryItemEntity> sorted = sortPantryItems(filtered, now);
        pantryAdapter.submitList(sorted);

        boolean showEmpty = sorted.isEmpty();
        binding.rvPantryList.setVisibility(showEmpty ? View.GONE : View.VISIBLE);
        binding.layoutPantryEmpty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        if (showEmpty) {
            boolean isFiltered = currentFilter != FILTER_ALL || !query.isEmpty();
            binding.tvPantryEmptyTitle.setText(
                    isFiltered ? R.string.pantry_empty_filtered_title : R.string.pantry_empty_hint);
            binding.tvPantryEmptySubtitle.setText(
                    isFiltered ? R.string.pantry_empty_filtered_subtitle : R.string.pantry_dialog_hint);
        }
    }

    static boolean isExpiringSoon(PantryItemEntity item, long nowMillis) {
        return item != null && item.isAvailable()
                && !PantryExpiryUtil.isExpired(item, nowMillis)
                && PantryExpiryUtil.isExpiringSoonOrExpired(item, nowMillis);
    }

    static boolean matchesFilter(PantryItemEntity item, int filter, long nowMillis) {
        if (item == null) return false;
        switch (filter) {
            case FILTER_IN_STOCK:
                return item.isAvailable();
            case FILTER_EXPIRING:
                return isExpiringSoon(item, nowMillis);
            case FILTER_EXPIRED:
                return PantryExpiryUtil.isExpired(item, nowMillis);
            case FILTER_OUT_OF_STOCK:
                return !item.isAvailable();
            default:
                return true;
        }
    }

    /** Expired and expiring staples come first, then fresh in-stock items, then out-of-stock. */
    static List<PantryItemEntity> sortPantryItems(List<PantryItemEntity> items, long nowMillis) {
        List<PantryItemEntity> sorted = new ArrayList<>();
        if (items != null) {
            for (PantryItemEntity item : items) {
                if (item != null) sorted.add(item);
            }
        }
        sorted.sort((a, b) -> {
            int availability = Boolean.compare(b.isAvailable(), a.isAvailable());
            if (availability != 0) return availability;
            int rankA = statusRank(a, nowMillis);
            int rankB = statusRank(b, nowMillis);
            if (rankA != rankB) return Integer.compare(rankA, rankB);
            String nameA = a.getName() == null ? "" : a.getName().trim();
            String nameB = b.getName() == null ? "" : b.getName().trim();
            int nameCmp = nameA.compareToIgnoreCase(nameB);
            return nameCmp != 0 ? nameCmp : Integer.compare(b.getId(), a.getId());
        });
        return sorted;
    }

    private static int statusRank(PantryItemEntity item, long nowMillis) {
        if (!item.isAvailable()) return 3;
        if (PantryExpiryUtil.isExpired(item, nowMillis)) return 0;
        if (isExpiringSoon(item, nowMillis)) return 1;
        return 2;
    }

    private void showItemMenu(View anchor, PantryItemEntity item) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        Menu menu = popup.getMenu();
        menu.add(0, MENU_EDIT, 0, R.string.action_edit);
        menu.add(0, MENU_SET_EXPIRY, 1, R.string.pantry_expiry_set_date);
        if (item.getExpiryDateMillis() != null) {
            menu.add(0, MENU_CLEAR_EXPIRY, 2, R.string.pantry_expiry_clear_date);
        }
        menu.add(0, MENU_DELETE, 3, R.string.action_delete);
        popup.setOnMenuItemClickListener(menuItem -> {
            int id = menuItem.getItemId();
            if (id == MENU_EDIT) {
                showPantryItemDialog(item);
            } else if (id == MENU_SET_EXPIRY) {
                showExpiryDatePicker(item.getExpiryDateMillis(), picked ->
                        saveExpiryDate(item, picked));
            } else if (id == MENU_CLEAR_EXPIRY) {
                saveExpiryDate(item, null);
            } else if (id == MENU_DELETE) {
                deletePantryItem(item);
            }
            return true;
        });
        popup.show();
    }

    private void deletePantryItem(PantryItemEntity item) {
        final Context appContext = requireContext().getApplicationContext();
        diskExecutor.execute(() -> {
            db.pantryDao().deletePantryItem(item);
            deleteOwnedPantryImage(appContext, item.getImageUri());
        });
        if (item.getExpiryDateMillis() != null) onPantryExpiryChanged();
        Toast.makeText(requireContext(), R.string.toast_pantry_item_deleted, Toast.LENGTH_SHORT).show();
    }

    private void saveExpiryDate(PantryItemEntity item, Long expiryMillis) {
        diskExecutor.execute(() -> {
            item.setExpiryDateMillis(expiryMillis);
            db.pantryDao().updatePantryItem(item);
        });
        onPantryExpiryChanged();
    }

    /** Opens the creation dialog from the host activity's context-aware FAB. */
    public void showCreateDialog() {
        if (isAdded()) showPantryItemDialog(null);
    }

    private void showPantryItemDialog(@Nullable PantryItemEntity item) {
        boolean editing = item != null;
        DialogPantryItemBinding dialog = DialogPantryItemBinding.inflate(getLayoutInflater());
        if (!editing) createDialogBinding = dialog;
        dialog.btnPantryPhoto.setVisibility(editing ? View.GONE : View.VISIBLE);

        if (editing) {
            if (item.getName() != null) dialog.etPantryName.setText(item.getName());
            if (item.getQuantity() != null
                    && !GroceryGroupingHelper.PANTRY_IN_STOCK.equals(item.getQuantity().trim())) {
                dialog.etPantryQuantity.setText(item.getQuantity());
            }
        }

        Long[] selectedExpiry = {editing ? item.getExpiryDateMillis() : null};
        Runnable updateExpiryButtons = () -> {
            if (selectedExpiry[0] == null) {
                dialog.btnPantryExpiryDate.setText(R.string.pantry_expiry_date_optional);
                dialog.btnPantryClearExpiry.setVisibility(View.GONE);
            } else {
                dialog.btnPantryExpiryDate.setText(getString(R.string.pantry_expiry_date_format,
                        DateFormat.getDateInstance(DateFormat.MEDIUM,
                                LanguageHelper.effectiveLocale(requireContext()))
                                .format(new Date(selectedExpiry[0]))));
                dialog.btnPantryClearExpiry.setVisibility(View.VISIBLE);
            }
        };
        dialog.btnPantryExpiryDate.setOnClickListener(v -> showExpiryDatePicker(selectedExpiry[0], picked -> {
            selectedExpiry[0] = picked;
            updateExpiryButtons.run();
        }));
        dialog.btnPantryClearExpiry.setOnClickListener(v -> {
            selectedExpiry[0] = null;
            updateExpiryButtons.run();
        });
        updateExpiryButtons.run();

        dialog.btnPantryPhoto.setOnClickListener(v -> launchPantryCamera(dialog));

        String initialImage = editing ? item.getImageUri() : null;
        final String[] pickedImageUri = {initialImage};
        final boolean[] imageSaved = {false};
        pickerDialogBinding = dialog;
        pickerDialogImageUri = pickedImageUri;
        updatePantryImagePreview(dialog, initialImage);
        dialog.btnPantryPickImage.setOnClickListener(v -> {
            pickerDialogBinding = dialog;
            pickerDialogImageUri = pickedImageUri;
            try {
                pantryImagePickerLauncher.launch("image/*");
            } catch (Exception e) {
                Toast.makeText(requireContext(), R.string.pantry_image_pick_failed,
                        Toast.LENGTH_SHORT).show();
            }
        });
        dialog.btnPantryClearImage.setOnClickListener(v -> {
            pickedImageUri[0] = null;
            updatePantryImagePreview(dialog, null);
        });

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(editing ? R.string.pantry_edit_title : R.string.pantry_add_title)
                .setView(dialog.getRoot())
                .setPositiveButton(R.string.action_save, (d, which) -> {
                    List<PantryItemEntity> candidates = collectPantryCandidates(dialog, item,
                            selectedExpiry[0], pickedImageUri[0]);
                    if (candidates.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.toast_pantry_name_required,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    savePantryCandidates(candidates, editing ? item.getId() : -1,
                            selectedExpiry[0] != null);
                    imageSaved[0] = true;
                    if (editing && initialImage != null
                            && (pickedImageUri[0] == null || !initialImage.equals(pickedImageUri[0]))) {
                        deleteOwnedPantryImage(requireContext().getApplicationContext(), initialImage);
                    }
                    if (!editing) createDialogBinding = null;
                })
                .setNegativeButton(R.string.action_cancel, null)
                .setOnDismissListener(d -> {
                    if (createDialogBinding == dialog) createDialogBinding = null;
                    if (pickerDialogBinding == dialog) {
                        pickerDialogBinding = null;
                        pickerDialogImageUri = null;
                    }
                    Context ctx = getContext();
                    if (!imageSaved[0] && ctx != null && pickedImageUri[0] != null
                            && !pickedImageUri[0].equals(initialImage)) {
                        deleteOwnedPantryImage(ctx.getApplicationContext(), pickedImageUri[0]);
                    }
                })
                .show();
    }

    private void updatePantryImagePreview(DialogPantryItemBinding dialog, @Nullable String imageUri) {
        ImageView preview = dialog.ivPantryItemImage;
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        if (imageUri == null || imageUri.trim().isEmpty()) {
            Glide.with(this).clear(preview);
            preview.setPadding(pad, pad, pad, pad);
            preview.setImageTintList(android.content.res.ColorStateList.valueOf(
                    ThemeHelper.resolveColorAttr(requireContext(), R.attr.kitchenTextSecondary)));
            preview.setImageResource(R.drawable.ic_pantry);
            preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            dialog.btnPantryClearImage.setVisibility(View.GONE);
        } else {
            preview.setPadding(0, 0, 0, 0);
            preview.setImageTintList(null);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(this).load(imageUri.trim()).centerCrop().into(preview);
            dialog.btnPantryClearImage.setVisibility(View.VISIBLE);
        }
    }

    /** Deletes a pantry image only when it lives inside the app's pantry_images folder. */
    private static void deleteOwnedPantryImage(Context appContext, @Nullable String uriString) {
        if (appContext == null || uriString == null || uriString.trim().isEmpty()) return;
        try {
            String path = uriString.trim();
            if (path.startsWith("file://")) {
                Uri parsed = Uri.parse(path);
                path = parsed.getPath() != null ? parsed.getPath()
                        : path.substring("file://".length());
            } else if (path.contains("://")) {
                return;
            }
            File dir = new File(appContext.getFilesDir(), DIR_PANTRY_IMAGES);
            File file = new File(path);
            String dirPath = dir.getCanonicalPath() + File.separator;
            if (file.getCanonicalPath().startsWith(dirPath)) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        } catch (Exception ignored) {
        }
    }

    private void showPantryImportDialog() {
        DialogPantryImportBinding dialog = DialogPantryImportBinding.inflate(getLayoutInflater());
        dialog.btnPantryImportCopyPrompt.setOnClickListener(v -> {
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String prompt = getString(R.string.pantry_import_ai_prompt, today);
            ClipboardManager clipboard = (ClipboardManager) requireContext()
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(
                        getString(R.string.pantry_import_title), prompt));
                Toast.makeText(requireContext(), R.string.pantry_import_prompt_copied,
                        Toast.LENGTH_SHORT).show();
            }
        });
        AlertDialog alertDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pantry_import_title)
                .setView(dialog.getRoot())
                .setPositiveButton(R.string.pantry_import_confirm, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        alertDialog.setOnShowListener(d -> alertDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String raw = dialog.etPantryImportJson.getText() != null
                            ? dialog.etPantryImportJson.getText().toString() : "";
                    if (raw.trim().isEmpty()) {
                        Toast.makeText(requireContext(), R.string.pantry_import_empty,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        PantryImportParser.Result result = PantryImportParser.parse(raw);
                        if (result.items.isEmpty()) {
                            Toast.makeText(requireContext(), R.string.pantry_import_nothing,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        alertDialog.dismiss();
                        boolean hasExpiry = false;
                        for (PantryItemEntity candidate : result.items) {
                            if (candidate.getExpiryDateMillis() != null) {
                                hasExpiry = true;
                                break;
                            }
                        }
                        savePantryCandidates(result.items, -1, hasExpiry);
                    } catch (Exception e) {
                        String message = e.getMessage() != null ? e.getMessage() : "";
                        Toast.makeText(requireContext(),
                                getString(R.string.pantry_import_invalid, message),
                                Toast.LENGTH_LONG).show();
                    }
                }));
        alertDialog.show();
    }

    private void launchPantryCamera(DialogPantryItemBinding dialog) {
        AiAgentConfig config = AiAgentConfig.load(requireContext());
        if (!config.isConfigured()) {
            Toast.makeText(requireContext(), R.string.ai_error_not_configured,
                    Toast.LENGTH_LONG).show();
            return;
        }
        File dir = new File(requireContext().getCacheDir(), "pantry_photos");
        if (!dir.exists() && !dir.mkdirs()) {
            Toast.makeText(requireContext(), R.string.pantry_photo_error, Toast.LENGTH_SHORT).show();
            return;
        }
        File photo = new File(dir, "pantry_" + System.currentTimeMillis() + ".jpg");
        Uri uri = FileProvider.getUriForFile(requireContext(),
                requireContext().getPackageName() + ".fileprovider", photo);
        pendingPhotoFile = photo;
        dialog.pbPantryPhoto.setVisibility(View.VISIBLE);
        dialog.tvPantryPhotoStatus.setText(R.string.pantry_photo_recognizing);
        dialog.tvPantryPhotoStatus.setVisibility(View.VISIBLE);
        try {
            takePhotoLauncher.launch(uri);
        } catch (Exception e) {
            dialog.pbPantryPhoto.setVisibility(View.GONE);
            Toast.makeText(requireContext(), R.string.pantry_photo_error, Toast.LENGTH_SHORT).show();
        }
    }

    /** Calls the configured vision model and lists recognized items as selectable checkboxes. */
    private void recognizePantryPhoto(DialogPantryItemBinding dialog, File photo) {
        AiAgentConfig config = AiAgentConfig.load(requireContext());
        dialog.pbPantryPhoto.setVisibility(View.VISIBLE);
        dialog.tvPantryPhotoStatus.setText(R.string.pantry_photo_recognizing);
        dialog.tvPantryPhotoStatus.setVisibility(View.VISIBLE);
        diskExecutor.execute(() -> {
            try {
                List<AiVisionClient.RecognizedItem> recognized =
                        AiVisionClient.recognizePhoto(config, photo);
                requireActivity().runOnUiThread(() -> {
                    if (isActivityUnavailable() || createDialogBinding != dialog) return;
                    dialog.pbPantryPhoto.setVisibility(View.GONE);
                    dialog.layoutPantryRecognized.removeAllViews();
                    dialog.layoutPantryRecognized.setVisibility(View.VISIBLE);
                    if (recognized.isEmpty()) {
                        dialog.tvPantryPhotoStatus.setText(R.string.pantry_photo_empty);
                        return;
                    }
                    dialog.tvPantryPhotoStatus.setText(R.string.pantry_photo_hint);
                    for (AiVisionClient.RecognizedItem recognizedItem : recognized) {
                        CheckBox box = new CheckBox(requireContext());
                        String label = recognizedItem.quantity.isEmpty()
                                ? recognizedItem.name
                                : getString(R.string.pantry_recognized_format,
                                        recognizedItem.name, recognizedItem.quantity);
                        box.setText(label);
                        box.setTag(recognizedItem);
                        box.setChecked(true);
                        dialog.layoutPantryRecognized.addView(box);
                    }
                });
            } catch (Exception e) {
                requireActivity().runOnUiThread(() -> {
                    if (isActivityUnavailable()) return;
                    dialog.pbPantryPhoto.setVisibility(View.GONE);
                    dialog.tvPantryPhotoStatus.setText(
                            e.getMessage() != null ? e.getMessage()
                                    : getString(R.string.pantry_photo_error));
                });
            }
        });
    }

    private List<PantryItemEntity> collectPantryCandidates(DialogPantryItemBinding dialog,
                                                           @Nullable PantryItemEntity editingItem,
                                                           Long expiryMillis,
                                                           @Nullable String imageUri) {
        List<PantryItemEntity> candidates = new ArrayList<>();
        String name = dialog.etPantryName.getText() != null
                ? dialog.etPantryName.getText().toString().trim() : "";
        String quantity = dialog.etPantryQuantity.getText() != null
                ? dialog.etPantryQuantity.getText().toString().trim() : "";
        if (editingItem != null) {
            if (!name.isEmpty()) {
                editingItem.setName(name);
                editingItem.setQuantity(quantity.isEmpty()
                        ? GroceryGroupingHelper.PANTRY_IN_STOCK : quantity);
                editingItem.setExpiryDateMillis(expiryMillis);
                editingItem.setImageUri(imageUri);
                candidates.add(editingItem);
            }
            return candidates;
        }
        if (!name.isEmpty()) {
            PantryItemEntity manual = new PantryItemEntity();
            manual.setName(name);
            manual.setQuantity(quantity.isEmpty()
                    ? GroceryGroupingHelper.PANTRY_IN_STOCK : quantity);
            manual.setExpiryDateMillis(expiryMillis);
            manual.setImageUri(imageUri);
            candidates.add(manual);
        }
        for (int i = 0; i < dialog.layoutPantryRecognized.getChildCount(); i++) {
            View child = dialog.layoutPantryRecognized.getChildAt(i);
            if (child instanceof CheckBox && ((CheckBox) child).isChecked()
                    && child.getTag() instanceof AiVisionClient.RecognizedItem) {
                AiVisionClient.RecognizedItem recognized = (AiVisionClient.RecognizedItem) child.getTag();
                PantryItemEntity entity = new PantryItemEntity();
                entity.setName(recognized.name);
                entity.setQuantity(recognized.quantity.isEmpty()
                        ? GroceryGroupingHelper.PANTRY_IN_STOCK : recognized.quantity);
                entity.setExpiryDateMillis(expiryMillis);
                candidates.add(entity);
            }
        }
        return candidates;
    }

    private void savePantryCandidates(List<PantryItemEntity> candidates, int editingId,
                                      boolean hasExpiry) {
        diskExecutor.execute(() -> {
            List<PantryItemEntity> existing = db.pantryDao().getAllPantryItemsList();
            Set<String> existingNames = new java.util.HashSet<>();
            for (PantryItemEntity current : existing) {
                if (current.getId() != editingId && current.getName() != null) {
                    existingNames.add(current.getName().trim().toLowerCase(Locale.ROOT));
                }
            }
            List<PantryItemEntity> toInsert = new ArrayList<>();
            for (PantryItemEntity candidate : candidates) {
                String key = candidate.getName() == null ? ""
                        : candidate.getName().trim().toLowerCase(Locale.ROOT);
                if (key.isEmpty() || !existingNames.add(key)) continue;
                toInsert.add(candidate);
            }
            if (editingId > 0 && !candidates.isEmpty()) {
                db.pantryDao().updatePantryItem(candidates.get(0));
            }
            if (!toInsert.isEmpty()) {
                db.pantryDao().insertPantryItems(toInsert);
            }
            if (hasExpiry) onPantryExpiryChanged();
            requireActivity().runOnUiThread(() -> {
                if (!isActivityUnavailable()) {
                    String message = editingId > 0
                            ? getString(R.string.toast_pantry_item_saved)
                            : (toInsert.isEmpty()
                                    ? getString(R.string.toast_pantry_already_exists)
                                    : getString(R.string.toast_pantry_items_added, toInsert.size()));
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void showExpiryDatePicker(Long currentMillis, Consumer<Long> onPicked) {
        Calendar calendar = Calendar.getInstance();
        if (currentMillis != null) calendar.setTimeInMillis(currentMillis);
        new DatePickerDialog(requireContext(), (view, year, month, dayOfMonth) -> {
            Calendar picked = Calendar.getInstance();
            picked.set(year, month, dayOfMonth, 0, 0, 0);
            picked.set(Calendar.MILLISECOND, 0);
            onPicked.accept(picked.getTimeInMillis());
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** After an expiry date is set: keep the daily check scheduled and run one now. */
    private void onPantryExpiryChanged() {
        if (!ThemeHelper.isPantryExpiryNotificationsEnabled(requireContext())) return;
        PantryExpiryNotifier.schedulePeriodicCheck(requireContext());
        requireActivity().runOnUiThread(this::requestNotificationPermissionIfNeeded);
        diskExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(
                requireContext().getApplicationContext()));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (askedNotificationPermissionThisSession
                || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            askedNotificationPermissionThisSession = true;
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private static class PantryAdapter extends ListAdapter<PantryItemEntity, PantryAdapter.ViewHolder> {

        interface OnPantryItemClickListener {
            void onAvailabilityChanged(PantryItemEntity item, boolean available);
            void onMoreClicked(View anchor, PantryItemEntity item);
        }

        private static final DiffUtil.ItemCallback<PantryItemEntity> DIFF_CALLBACK =
                new DiffUtil.ItemCallback<PantryItemEntity>() {
                    @Override
                    public boolean areItemsTheSame(@NonNull PantryItemEntity oldItem,
                                                   @NonNull PantryItemEntity newItem) {
                        return oldItem.getId() == newItem.getId();
                    }

                    @Override
                    public boolean areContentsTheSame(@NonNull PantryItemEntity oldItem,
                                                      @NonNull PantryItemEntity newItem) {
                        return oldItem.isAvailable() == newItem.isAvailable()
                                && java.util.Objects.equals(oldItem.getName(), newItem.getName())
                                && java.util.Objects.equals(oldItem.getQuantity(), newItem.getQuantity())
                                && java.util.Objects.equals(oldItem.getExpiryDateMillis(),
                                        newItem.getExpiryDateMillis())
                                && java.util.Objects.equals(oldItem.getImageUri(),
                                        newItem.getImageUri());
                    }
                };

        private final OnPantryItemClickListener listener;

        PantryAdapter(OnPantryItemClickListener listener) {
            super(DIFF_CALLBACK);
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_pantry, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            PantryItemEntity item = getItem(position);
            holder.bind(item, listener);
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final CheckBox cbAvailable;
            final ImageView ivImage;
            final TextView tvName;
            final TextView tvBadge;
            final TextView tvQuantity;
            final TextView tvExpiry;
            final ImageButton btnMore;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                cbAvailable = itemView.findViewById(R.id.cbPantryAvailable);
                ivImage = itemView.findViewById(R.id.ivPantryItemImage);
                tvName = itemView.findViewById(R.id.tvPantryItemName);
                tvBadge = itemView.findViewById(R.id.tvPantryItemBadge);
                tvQuantity = itemView.findViewById(R.id.tvPantryItemQuantity);
                tvExpiry = itemView.findViewById(R.id.tvPantryItemExpiry);
                btnMore = itemView.findViewById(R.id.btnPantryItemMore);
            }

            void bind(PantryItemEntity item, OnPantryItemClickListener listener) {
                cbAvailable.setOnCheckedChangeListener(null);
                cbAvailable.setChecked(item.isAvailable());
                cbAvailable.setContentDescription(item.getName());
                cbAvailable.setOnCheckedChangeListener((button, checked) ->
                        listener.onAvailabilityChanged(item, checked));

                String imageUri = item.getImageUri() == null ? "" : item.getImageUri().trim();
                if (imageUri.isEmpty()) {
                    Glide.with(itemView).clear(ivImage);
                    int pad = Math.round(10 * itemView.getResources().getDisplayMetrics().density);
                    ivImage.setPadding(pad, pad, pad, pad);
                    ivImage.setImageTintList(android.content.res.ColorStateList.valueOf(
                            ThemeHelper.resolveColorAttr(itemView.getContext(),
                                    R.attr.kitchenTextSecondary)));
                    ivImage.setImageResource(R.drawable.ic_pantry);
                    ivImage.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                } else {
                    ivImage.setPadding(0, 0, 0, 0);
                    ivImage.setImageTintList(null);
                    ivImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    Glide.with(itemView).load(imageUri).centerCrop().into(ivImage);
                }

                String name = item.getName() == null ? "" : item.getName();
                tvName.setText(name);
                tvName.setPaintFlags(item.isAvailable()
                        ? tvName.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG
                        : tvName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

                String quantity = item.getQuantity() == null ? "" : item.getQuantity().trim();
                if (quantity.isEmpty() || GroceryGroupingHelper.PANTRY_IN_STOCK.equals(quantity)) {
                    tvQuantity.setVisibility(View.GONE);
                } else {
                    tvQuantity.setVisibility(View.VISIBLE);
                    tvQuantity.setText(quantity);
                }

                long now = System.currentTimeMillis();
                DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM,
                        LanguageHelper.effectiveLocale(itemView.getContext()));
                if (item.getExpiryDateMillis() == null) {
                    tvExpiry.setText("");
                } else {
                    int formatRes = PantryExpiryUtil.isExpired(item, now)
                            ? R.string.pantry_expiry_expired_format
                            : R.string.pantry_expiry_date_format;
                    tvExpiry.setText(itemView.getContext().getString(formatRes,
                            dateFormat.format(new Date(item.getExpiryDateMillis()))));
                }

                int badgeRes = 0;
                int badgeColor = ThemeHelper.resolveColorAttr(
                        itemView.getContext(), R.attr.kitchenTextSecondary);
                if (PantryExpiryUtil.isExpired(item, now)) {
                    badgeRes = R.string.pantry_stat_expired;
                    badgeColor = ContextCompat.getColor(itemView.getContext(), R.color.error);
                } else if (isExpiringSoon(item, now)) {
                    badgeRes = R.string.pantry_stat_expiring;
                    badgeColor = ThemeHelper.resolveColorAttr(
                            itemView.getContext(), R.attr.kitchenPrimary);
                } else if (!item.isAvailable()) {
                    badgeRes = R.string.pantry_stat_out_of_stock;
                }
                if (badgeRes == 0) {
                    tvBadge.setVisibility(View.GONE);
                } else {
                    tvBadge.setVisibility(View.VISIBLE);
                    tvBadge.setText(badgeRes);
                    tvBadge.setTextColor(badgeColor);
                    tvBadge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            ThemeHelper.resolveColorAttr(
                                    itemView.getContext(), R.attr.kitchenSurfaceTonal)));
                }

                btnMore.setContentDescription(itemView.getContext().getString(
                        R.string.pantry_more_actions, name));
                btnMore.setOnClickListener(v -> listener.onMoreClicked(v, item));
            }
        }
    }
}
