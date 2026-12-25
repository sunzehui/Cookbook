// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PantrySortAndFilterTest {

    private static final long NOW = PantryExpiryUtil.startOfDayMillis(System.currentTimeMillis())
            + 12 * 60 * 60 * 1000L;

    private static PantryItemEntity item(int id, String name, boolean available, Long expiryOffsetDays) {
        PantryItemEntity item = new PantryItemEntity(name, "In Stock",
                expiryOffsetDays == null ? null
                        : NOW + expiryOffsetDays * PantryExpiryUtil.DAY_MILLIS);
        item.setId(id);
        item.setAvailable(available);
        return item;
    }

    @Test
    public void expiredAndExpiringComeBeforeFreshAndOutOfStock() {
        PantryItemEntity expired = item(1, "Milk", true, -1L);
        PantryItemEntity expiring = item(2, "Yogurt", true, 1L);
        PantryItemEntity fresh = item(3, "Rice", true, 30L);
        PantryItemEntity unavailable = item(4, "Salt", false, null);

        List<PantryItemEntity> sorted = PantryFragment.sortPantryItems(
                Arrays.asList(unavailable, fresh, expiring, expired), NOW);

        assertEquals(Arrays.asList(expired, expiring, fresh, unavailable), sorted);
    }

    @Test
    public void filterMatchesExpiryAndAvailabilityStates() {
        PantryItemEntity expired = item(1, "Milk", true, -1L);
        PantryItemEntity expiring = item(2, "Yogurt", true, 1L);
        PantryItemEntity fresh = item(3, "Rice", true, 30L);
        PantryItemEntity unavailable = item(4, "Salt", false, null);

        assertTrue(PantryFragment.matchesFilter(expired, PantryFragment.FILTER_ALL, NOW));
        assertFalse(PantryFragment.matchesFilter(expiring, PantryFragment.FILTER_EXPIRED, NOW));
        assertTrue(PantryFragment.matchesFilter(expired, PantryFragment.FILTER_EXPIRED, NOW));
        assertTrue(PantryFragment.matchesFilter(expiring, PantryFragment.FILTER_EXPIRING, NOW));
        assertFalse(PantryFragment.matchesFilter(expired, PantryFragment.FILTER_EXPIRING, NOW));
        assertTrue(PantryFragment.matchesFilter(fresh, PantryFragment.FILTER_IN_STOCK, NOW));
        assertFalse(PantryFragment.matchesFilter(unavailable, PantryFragment.FILTER_IN_STOCK, NOW));
        assertTrue(PantryFragment.matchesFilter(unavailable, PantryFragment.FILTER_OUT_OF_STOCK, NOW));
    }
}
