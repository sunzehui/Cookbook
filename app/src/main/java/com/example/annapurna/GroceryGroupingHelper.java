// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure grocery list logic lifted out of GroceryListActivity: sorting,
 * purchased snapshots for undo, duplicate checks, and pantry matching.
 */
public final class GroceryGroupingHelper {

    public static final int SORT_DEFAULT = 0;
    public static final int SORT_AZ = 1;

    /** Stored quantity text for pantry items added without a quantity. */
    public static final String PANTRY_IN_STOCK = "In Stock";

    private GroceryGroupingHelper() {
    }

    static String sourceOf(GroceryItemEntity item) {
        return item.getSource() == null ? "" : item.getSource().trim();
    }

    public static List<GroceryItemEntity> sortGroceryItems(
            List<GroceryItemEntity> items, int sortMode) {
        List<GroceryItemEntity> sorted = new ArrayList<>();
        if (items == null) return sorted;
        Map<String, List<GroceryItemEntity>> groups = new LinkedHashMap<>();
        for (GroceryItemEntity item : items) {
            if (item != null) {
                groups.computeIfAbsent(sourceOf(item), key -> new ArrayList<>()).add(item);
            }
        }
        for (List<GroceryItemEntity> group : groups.values()) {
            if (sortMode == SORT_AZ) {
                group.sort((a, b) -> {
                    String nameA = a.getName() != null ? a.getName().trim() : "";
                    String nameB = b.getName() != null ? b.getName().trim() : "";
                    int cmp = nameA.compareToIgnoreCase(nameB);
                    return cmp != 0 ? cmp : Integer.compare(b.getId(), a.getId());
                });
            }
            sorted.addAll(group);
        }
        return sorted;
    }

    public static GroceryItemEntity copyItem(GroceryItemEntity item) {
        GroceryItemEntity copy = new GroceryItemEntity();
        copy.setId(item.getId());
        copy.setName(item.getName());
        copy.setSource(item.getSource());
        copy.setPurchased(item.isPurchased());
        copy.setTimestamp(item.getTimestamp());
        return copy;
    }

    /** Detached copies of the purchased items, so clearing them can be undone. */
    public static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        List<GroceryItemEntity> snapshot = new ArrayList<>();
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && item.isPurchased()) {
                    snapshot.add(copyItem(item));
                }
            }
        }
        return snapshot;
    }

    public static int countPurchased(List<GroceryItemEntity> items) {
        int purchased = 0;
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && item.isPurchased()) {
                    purchased++;
                }
            }
        }
        return purchased;
    }

    /** Names still to buy, in the given (already sorted) order, blanks dropped. */
    public static List<String> unpurchasedNames(List<GroceryItemEntity> sortedItems) {
        List<String> names = new ArrayList<>();
        if (sortedItems != null) {
            for (GroceryItemEntity item : sortedItems) {
                if (item != null && !item.isPurchased()
                        && item.getName() != null && !item.getName().trim().isEmpty()) {
                    names.add(item.getName());
                }
            }
        }
        return names;
    }

    /** True when an unpurchased item already carries this name (case-insensitive). */
    public static boolean hasUnpurchasedDuplicate(List<GroceryItemEntity> items, String name) {
        if (items != null && name != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && !item.isPurchased() && item.getName() != null
                        && item.getName().trim().equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when a pantry item already carries this name (case-insensitive). */
    public static boolean hasPantryDuplicate(List<PantryItemEntity> items, String name) {
        return findPantryItem(items, name) != null;
    }

    static PantryItemEntity findPantryItem(List<PantryItemEntity> items, String name) {
        if (items != null && name != null) {
            for (PantryItemEntity item : items) {
                if (item != null && item.getName() != null
                        && item.getName().trim().equalsIgnoreCase(name)) {
                    return item;
                }
            }
        }
        return null;
    }

    /**
     * Ids of unpurchased grocery items found in the pantry, in list order,
     * for the caller to mark purchased.
     */
    public static List<Integer> pantryMatchIds(
            List<GroceryItemEntity> groceryItems, List<PantryItemEntity> pantryItems) {
        List<Integer> matchedIds = new ArrayList<>();
        if (groceryItems == null || pantryItems == null) {
            return matchedIds;
        }
        for (GroceryItemEntity grocery : groceryItems) {
            if (grocery == null || grocery.isPurchased() || grocery.getName() == null) {
                continue;
            }
            for (PantryItemEntity pantry : pantryItems) {
                if (pantry != null
                        && RecipeScalerUtil.matchesPantryItem(grocery.getName(), pantry.getName())) {
                    matchedIds.add(grocery.getId());
                    break;
                }
            }
        }
        return matchedIds;
    }

    /** Row-content equality for list diffing (timestamp deliberately excluded). */
    public static boolean sameItemContents(GroceryItemEntity oldItem, GroceryItemEntity newItem) {
        return oldItem.getId() == newItem.getId()
                && Objects.equals(oldItem.getName(), newItem.getName())
                && Objects.equals(oldItem.getSource(), newItem.getSource())
                && oldItem.isPurchased() == newItem.isPurchased();
    }
}
