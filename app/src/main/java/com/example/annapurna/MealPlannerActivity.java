// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.widget.FrameLayout;

/**
 * Standalone entry point for the weekly meal planner (widgets, shortcuts, tests).
 * The screen itself lives in {@link MealPlannerFragment} so MainActivity can host
 * it as a real bottom tab.
 */
public class MealPlannerActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout container = new FrameLayout(this);
        container.setId(R.id.tabContentContainer);
        setContentView(container);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.tabContentContainer, MealPlannerFragment.newInstance(false))
                    .commit();
        }
    }
}
