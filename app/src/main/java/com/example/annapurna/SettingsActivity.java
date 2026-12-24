// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.widget.FrameLayout;

/**
 * Standalone entry point for Settings (reminders, tests).
 * The screen itself lives in {@link SettingsFragment} so MainActivity can host
 * it as a real bottom tab.
 */
public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout container = new FrameLayout(this);
        container.setId(R.id.tabContentContainer);
        setContentView(container);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.tabContentContainer, SettingsFragment.newInstance(false))
                    .commit();
        }
    }
}
