// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.widget.FrameLayout;

import java.util.List;

/**
 * Standalone entry point for the grocery list (notifications, shortcuts, tests).
 * The screen itself lives in {@link GroceryListFragment} so MainActivity can host
 * it as a real bottom tab.
 */
public class GroceryListActivity extends BaseActivity {

    static final int SORT_DEFAULT = GroceryGroupingHelper.SORT_DEFAULT;
    static final int SORT_AZ = GroceryGroupingHelper.SORT_AZ;

    static List<GroceryItemEntity> sortGroceryItems(List<GroceryItemEntity> items, int sortMode) {
        return GroceryGroupingHelper.sortGroceryItems(items, sortMode);
    }

    static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        return GroceryGroupingHelper.snapshotPurchasedItems(items);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout container = new FrameLayout(this);
        container.setId(R.id.tabContentContainer);
        setContentView(container);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.tabContentContainer, GroceryListFragment.newInstance(false))
                    .commit();
        }
    }
}
