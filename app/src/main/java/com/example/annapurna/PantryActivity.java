// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.widget.FrameLayout;

/**
 * Standalone entry point for the pantry screen (expiry notifications, shortcuts).
 * The screen itself lives in {@link PantryFragment} so MainActivity can host it
 * as a bottom tab.
 */
public class PantryActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout container = new FrameLayout(this);
        container.setId(R.id.tabContentContainer);
        setContentView(container);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.tabContentContainer, PantryFragment.newInstance(false))
                    .commit();
        }
    }
}
