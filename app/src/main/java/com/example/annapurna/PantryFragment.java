// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.pm.PackageManager;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.annapurna.databinding.FragmentPantryBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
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

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted) && diskExecutor != null) {
                    diskExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(
                            requireContext().getApplicationContext()));
                }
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

        binding.btnPantryAdd.setOnClickListener(v -> showPantryItemDialog(null));
        binding.btnPantryClearSearch.setOnClickListener(v -> binding.etPantrySearch.setText(""));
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
        diskExecutor.execute(() -> db.pantryDao().deletePantryItem(item));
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

    private void showPantryItemDialog(@Nullable PantryItemEntity item) {
        boolean editing = item != null;
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(requireContext());
        etName.setHint(R.string.hint_pantry_item);
        etName.setSingleLine(true);
        etName.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        if (editing && item.getName() != null) etName.setText(item.getName());
        root.addView(etName);

        EditText etQuantity = new EditText(requireContext());
        etQuantity.setHint(R.string.hint_pantry_quantity);
        etQuantity.setSingleLine(true);
        etQuantity.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (editing && item.getQuantity() != null
                && !GroceryGroupingHelper.PANTRY_IN_STOCK.equals(item.getQuantity().trim())) {
            etQuantity.setText(item.getQuantity());
        }
        root.addView(etQuantity);

        Long[] selectedExpiry = {editing ? item.getExpiryDateMillis() : null};
        LinearLayout expiryRow = new LinearLayout(requireContext());
        expiryRow.setOrientation(LinearLayout.HORIZONTAL);
        expiryRow.setPadding(0, (int) (8 * density), 0, 0);
        MaterialButton btnExpiryDate = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnExpiryDate.setMinHeight((int) (48 * density));
        MaterialButton btnClearExpiry = new MaterialButton(requireContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClearExpiry.setText(R.string.pantry_expiry_clear_date);
        btnClearExpiry.setMinHeight((int) (48 * density));
        Runnable updateExpiryButtons = () -> {
            if (selectedExpiry[0] == null) {
                btnExpiryDate.setText(R.string.pantry_expiry_date_optional);
                btnClearExpiry.setVisibility(View.GONE);
            } else {
                btnExpiryDate.setText(getString(R.string.pantry_expiry_date_format,
                        DateFormat.getDateInstance(DateFormat.MEDIUM,
                                LanguageHelper.effectiveLocale(requireContext()))
                                .format(new Date(selectedExpiry[0]))));
                btnClearExpiry.setVisibility(View.VISIBLE);
            }
        };
        btnExpiryDate.setOnClickListener(v -> showExpiryDatePicker(selectedExpiry[0], picked -> {
            selectedExpiry[0] = picked;
            updateExpiryButtons.run();
        }));
        btnClearExpiry.setOnClickListener(v -> {
            selectedExpiry[0] = null;
            updateExpiryButtons.run();
        });
        updateExpiryButtons.run();
        expiryRow.addView(btnExpiryDate, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        expiryRow.addView(btnClearExpiry);
        root.addView(expiryRow);

        TextView txtHelp = new TextView(requireContext());
        txtHelp.setText(R.string.pantry_expiry_dialog_hint);
        txtHelp.setTextSize(12f);
        txtHelp.setPadding(0, (int) (8 * density), 0, 0);
        root.addView(txtHelp);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(editing ? R.string.pantry_edit_title : R.string.pantry_add_title)
                .setView(root)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String name = etName.getText() != null ? etName.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.toast_label_name_required,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String quantity = etQuantity.getText() != null
                            ? etQuantity.getText().toString().trim() : "";
                    if (quantity.isEmpty()) quantity = GroceryGroupingHelper.PANTRY_IN_STOCK;
                    Long expiryMillis = selectedExpiry[0];
                    final String finalName = name;
                    final String finalQuantity = quantity;
                    final int editingId = editing ? item.getId() : -1;
                    diskExecutor.execute(() -> {
                        List<PantryItemEntity> existing = db.pantryDao().getAllPantryItemsList();
                        for (PantryItemEntity candidate : existing) {
                            if (candidate.getId() == editingId) continue;
                            if (candidate.getName() != null
                                    && candidate.getName().trim().equalsIgnoreCase(finalName)) {
                                requireActivity().runOnUiThread(() -> {
                                    if (!isActivityUnavailable()) {
                                        Toast.makeText(requireContext(),
                                                R.string.toast_pantry_already_exists,
                                                Toast.LENGTH_SHORT).show();
                                    }
                                });
                                return;
                            }
                        }
                        PantryItemEntity entity = editing ? item : new PantryItemEntity();
                        entity.setName(finalName);
                        entity.setQuantity(finalQuantity);
                        entity.setExpiryDateMillis(expiryMillis);
                        if (editing) {
                            db.pantryDao().updatePantryItem(entity);
                        } else {
                            db.pantryDao().insertPantryItem(entity);
                        }
                        onPantryExpiryChanged();
                        requireActivity().runOnUiThread(() -> {
                            if (!isActivityUnavailable()) {
                                Toast.makeText(requireContext(),
                                        R.string.toast_pantry_item_saved, Toast.LENGTH_SHORT).show();
                            }
                        });
                    });
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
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
                                        newItem.getExpiryDateMillis());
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
            final TextView tvName;
            final TextView tvBadge;
            final TextView tvQuantity;
            final TextView tvExpiry;
            final ImageButton btnMore;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                cbAvailable = itemView.findViewById(R.id.cbPantryAvailable);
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
