// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GroceryListSortTest {

    private static GroceryItemEntity makeItem(int id, String name, boolean purchased) {
        GroceryItemEntity item = new GroceryItemEntity(name, "Manual");
        item.setId(id);
        item.setPurchased(purchased);
        return item;
    }

    @Test
    public void sortGroceryItems_handlesNullAndEmptyList() {
        assertTrue(GroceryListActivity.sortGroceryItems(null, GroceryListActivity.SORT_DEFAULT).isEmpty());
        assertTrue(GroceryListActivity.sortGroceryItems(null, GroceryListActivity.SORT_AZ).isEmpty());
        assertTrue(GroceryListActivity.sortGroceryItems(Collections.emptyList(), GroceryListActivity.SORT_AZ).isEmpty());
    }

    @Test
    public void sortGroceryItems_preservesOrderInDefaultMode() {
        GroceryItemEntity milk = makeItem(3, "Milk", false);
        GroceryItemEntity apples = makeItem(2, "Apples", false);
        GroceryItemEntity bread = makeItem(1, "Bread", true);

        List<GroceryItemEntity> result = GroceryListActivity.sortGroceryItems(
                Arrays.asList(milk, apples, bread),
                GroceryListActivity.SORT_DEFAULT
        );

        assertEquals(Arrays.asList(milk, apples, bread), result);
    }

    @Test
    public void sortGroceryItems_sortsCaseInsensitivelyAcrossPurchasedStates() {
        GroceryItemEntity milk = makeItem(1, "milk", false);
        GroceryItemEntity apples = makeItem(2, "Apples", false);
        GroceryItemEntity butter = makeItem(3, "butter", false);
        GroceryItemEntity carrots = makeItem(4, "carrots", true);
        GroceryItemEntity bananas = makeItem(5, "Bananas", true);

        List<GroceryItemEntity> result = GroceryListActivity.sortGroceryItems(
                Arrays.asList(milk, carrots, apples, bananas, butter),
                GroceryListActivity.SORT_AZ
        );

        assertEquals(5, result.size());
        assertEquals("Apples", result.get(0).getName());
        assertFalse(result.get(0).isPurchased());
        assertEquals("Bananas", result.get(1).getName());
        assertTrue(result.get(1).isPurchased());
        assertEquals("butter", result.get(2).getName());
        assertFalse(result.get(2).isPurchased());
        assertEquals("carrots", result.get(3).getName());
        assertTrue(result.get(3).isPurchased());
        assertEquals("milk", result.get(4).getName());
        assertFalse(result.get(4).isPurchased());
    }

    @Test
    public void sortGroceryItems_handlesWhitespaceAndBreaksTiesDeterministically() {
        GroceryItemEntity sugar = makeItem(1, "  sugar", false);
        GroceryItemEntity olderSalt = makeItem(2, "salt", false);
        GroceryItemEntity newerSalt = makeItem(5, "Salt", false);

        List<GroceryItemEntity> result = GroceryListActivity.sortGroceryItems(
                Arrays.asList(sugar, olderSalt, newerSalt),
                GroceryListActivity.SORT_AZ
        );

        assertEquals(3, result.size());
        assertEquals(5, result.get(0).getId());
        assertEquals(2, result.get(1).getId());
        assertEquals(1, result.get(2).getId());
    }
}

