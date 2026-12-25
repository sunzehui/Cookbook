// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public class GroceryGroupingHelperTest {

    private static GroceryItemEntity item(int id, String name, boolean purchased) {
        GroceryItemEntity item = new GroceryItemEntity(name, "Manual");
        item.setId(id);
        item.setPurchased(purchased);
        return item;
    }

    @Test
    public void sortGroceryItems_azSortsByNameWithoutMutatingInput() {
        List<GroceryItemEntity> items = Arrays.asList(
                item(1, "zucchini", false),
                item(2, "Apples", true),
                item(3, "banana", false),
                item(4, "Banana", false));
        List<GroceryItemEntity> sorted =
                GroceryGroupingHelper.sortGroceryItems(items, GroceryGroupingHelper.SORT_AZ);
        // Single source group: A-Z by name, ties break newest first.
        assertEquals(Arrays.asList(2, 4, 3, 1),
                Arrays.asList(sorted.get(0).getId(), sorted.get(1).getId(),
                        sorted.get(2).getId(), sorted.get(3).getId()));
        assertEquals(1, items.get(0).getId());
        assertEquals(items, GroceryGroupingHelper.sortGroceryItems(
                items, GroceryGroupingHelper.SORT_DEFAULT));
        assertTrue(GroceryGroupingHelper.sortGroceryItems(null, GroceryGroupingHelper.SORT_AZ).isEmpty());
    }

    @Test
    public void snapshotPurchasedItems_copiesOnlyPurchased() {
        GroceryItemEntity bought = item(2, "Milk", true);
        bought.setTimestamp(999L);
        List<GroceryItemEntity> snapshot = GroceryGroupingHelper.snapshotPurchasedItems(
                Arrays.asList(item(1, "Eggs", false), bought));
        assertEquals(1, snapshot.size());
        assertNotSame(bought, snapshot.get(0));
        assertEquals(2, snapshot.get(0).getId());
        assertEquals("Milk", snapshot.get(0).getName());
        assertEquals("Manual", snapshot.get(0).getSource());
        assertTrue(snapshot.get(0).isPurchased());
        assertEquals(999L, snapshot.get(0).getTimestamp());
        assertTrue(GroceryGroupingHelper.snapshotPurchasedItems(null).isEmpty());
    }

    @Test
    public void countsAndNames_skipPurchasedAndBlanks() {
        List<GroceryItemEntity> items = Arrays.asList(
                item(1, "Milk", true),
                item(2, "Eggs", false),
                item(3, "  ", false),
                item(4, null, false),
                item(5, "Bread", true));
        assertEquals(2, GroceryGroupingHelper.countPurchased(items));
        assertEquals(0, GroceryGroupingHelper.countPurchased(null));
        assertEquals(Collections.singletonList("Eggs"),
                GroceryGroupingHelper.unpurchasedNames(items));
        assertTrue(GroceryGroupingHelper.unpurchasedNames(null).isEmpty());
    }

    @Test
    public void duplicateChecks_areCaseInsensitiveAndScoped() {
        List<GroceryItemEntity> grocery = Arrays.asList(
                item(1, " Milk ", false), item(2, "Eggs", true));
        assertTrue(GroceryGroupingHelper.hasUnpurchasedDuplicate(grocery, "milk"));
        // A purchased row does not block re-adding the item.
        assertFalse(GroceryGroupingHelper.hasUnpurchasedDuplicate(grocery, "eggs"));
        assertFalse(GroceryGroupingHelper.hasUnpurchasedDuplicate(null, "milk"));

        List<PantryItemEntity> pantry = Collections.singletonList(
                new PantryItemEntity("Rice", GroceryGroupingHelper.PANTRY_IN_STOCK));
        assertTrue(GroceryGroupingHelper.hasPantryDuplicate(pantry, "rice"));
        assertFalse(GroceryGroupingHelper.hasPantryDuplicate(pantry, "dal"));
        assertFalse(GroceryGroupingHelper.hasPantryDuplicate(null, "rice"));
    }

    @Test
    public void pantryMatchIds_returnsUnpurchasedMatchesInOrder() {
        List<GroceryItemEntity> grocery = Arrays.asList(
                item(1, "2 cups rice", false),
                item(2, "paneer", false),
                item(3, "rice flour", true),
                item(4, null, false));
        List<PantryItemEntity> pantry = Arrays.asList(
                new PantryItemEntity("rice", "In Stock"),
                new PantryItemEntity("paneer", "In Stock"));
        assertEquals(Arrays.asList(1, 2),
                GroceryGroupingHelper.pantryMatchIds(grocery, pantry));
        assertTrue(GroceryGroupingHelper.pantryMatchIds(null, pantry).isEmpty());
        assertTrue(GroceryGroupingHelper.pantryMatchIds(grocery, null).isEmpty());
    }

    @Test
    public void sameItemContents_ignoresTimestampOnly() {
        GroceryItemEntity a = item(1, "Milk", false);
        GroceryItemEntity b = item(1, "Milk", false);
        b.setTimestamp(a.getTimestamp() + 1000L);
        assertTrue(GroceryGroupingHelper.sameItemContents(a, b));
        b.setPurchased(true);
        assertFalse(GroceryGroupingHelper.sameItemContents(a, b));
        b.setPurchased(false);
        b.setSource("Weekly Plan");
        assertFalse(GroceryGroupingHelper.sameItemContents(a, b));
    }
}
