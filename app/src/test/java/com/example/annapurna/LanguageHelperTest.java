// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class LanguageHelperTest {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences(ThemeHelper.PREF_NAME, Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void defaultsToSystem() {
        assertEquals(LanguageHelper.LANGUAGE_SYSTEM,
                LanguageHelper.getSavedLanguage(context));
    }

    @Test
    public void hindiSelectionPersistsAndLocalizesStrings() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_HINDI);
        assertEquals(LanguageHelper.LANGUAGE_HINDI,
                LanguageHelper.getSavedLanguage(context));
        assertEquals("hi", LanguageHelper.effectiveLocale(context).getLanguage());
        assertTrue(LanguageHelper.isHindiSelected(context));
        Context hindi = LanguageHelper.localizedContext(context);
        assertEquals("भाषा", hindi.getString(R.string.settings_language_header));
        assertEquals("हिंदी", hindi.getString(R.string.language_hindi));
    }

    @Test
    public void marathiSelectionPersistsAndLocalizesStrings() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_MARATHI);
        assertEquals(LanguageHelper.LANGUAGE_MARATHI,
                LanguageHelper.getSavedLanguage(context));
        assertEquals("mr", LanguageHelper.effectiveLocale(context).getLanguage());
        assertTrue(LanguageHelper.isMarathiSelected(context));
        assertEquals("mr", LanguageHelper.effectiveAppLanguageCode(context));
        Context marathi = LanguageHelper.localizedContext(context);
        assertEquals("भाषा", marathi.getString(R.string.settings_language_header));
    }

    @Test
    public void chineseSelectionPersistsAndLocalizesStrings() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_CHINESE);
        assertEquals(LanguageHelper.LANGUAGE_CHINESE,
                LanguageHelper.getSavedLanguage(context));
        assertEquals("zh", LanguageHelper.effectiveLocale(context).getLanguage());
        assertEquals("CN", LanguageHelper.effectiveLocale(context).getCountry());
        assertTrue(LanguageHelper.isChineseSelected(context));
        assertEquals("zh", LanguageHelper.effectiveAppLanguageCode(context));
        Context chinese = LanguageHelper.localizedContext(context);
        assertEquals("语言", chinese.getString(R.string.settings_language_header));
        assertEquals("简体中文", chinese.getString(R.string.language_chinese));
    }

    @Test
    public void englishSelectionLocalizesStrings() {
        LanguageHelper.saveAndApplyLanguage(context, LanguageHelper.LANGUAGE_ENGLISH);
        Context english = LanguageHelper.localizedContext(context);
        assertEquals("Language", english.getString(R.string.settings_language_header));
    }
}
