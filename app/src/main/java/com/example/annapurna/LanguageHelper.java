// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.LocaleList;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

/**
 * App language selection: system default, English, Hindi, Marathi, Gujarati, Tamil, or Simplified Chinese.
 *
 * Activities get the chosen language through AppCompat per-app locales.
 * Receivers, notifications and the home screen widget do not go through an
 * activity, so they wrap their context with {@link #localizedContext(Context)}
 * before reading strings.
 */
public final class LanguageHelper {

    public static final String LANGUAGE_SYSTEM = "system";
    public static final String LANGUAGE_ENGLISH = "en";
    public static final String LANGUAGE_HINDI = "hi";
    public static final String LANGUAGE_MARATHI = "mr";
    public static final String LANGUAGE_GUJARATI = "gu";
    public static final String LANGUAGE_TAMIL = "ta";
    public static final String LANGUAGE_CHINESE = "zh";

    private static final String PREFS_NAME = ThemeHelper.PREF_NAME;
    private static final String KEY_LANGUAGE = "app_language";

    private LanguageHelper() {
    }

    public static String getSavedLanguage(Context context) {
        SharedPreferences prefs =
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM);
        if (LANGUAGE_ENGLISH.equals(saved)
                || LANGUAGE_HINDI.equals(saved)
                || LANGUAGE_MARATHI.equals(saved)
                || LANGUAGE_GUJARATI.equals(saved)
                || LANGUAGE_TAMIL.equals(saved)
                || LANGUAGE_CHINESE.equals(saved)) {
            return saved;
        }
        return LANGUAGE_SYSTEM;
    }

    /** Saves the choice and applies it app wide. Activities recreate. */
    public static void saveAndApplyLanguage(Context context, String language) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, language)
                .apply();
        applyLanguage(language);
    }

    public static void applySavedLanguage(Context context) {
        applyLanguage(getSavedLanguage(context));
    }

    private static void applyLanguage(String language) {
        if (LANGUAGE_SYSTEM.equals(language)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList());
        } else {
            // Use the full region tag so resource resolution and Android 12+
            // per-app locales both pick values-zh-rCN.
            String tag = LANGUAGE_CHINESE.equals(language) ? "zh-CN" : language;
            AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(tag));
        }
    }

    /** The locale the app should speak and format with right now. */
    public static Locale effectiveLocale(Context context) {
        String saved = getSavedLanguage(context);
        if (LANGUAGE_HINDI.equals(saved)) return new Locale("hi", "IN");
        if (LANGUAGE_MARATHI.equals(saved)) return new Locale("mr", "IN");
        if (LANGUAGE_GUJARATI.equals(saved)) return new Locale("gu", "IN");
        if (LANGUAGE_TAMIL.equals(saved)) return new Locale("ta", "IN");
        if (LANGUAGE_CHINESE.equals(saved)) return new Locale("zh", "CN");
        if (LANGUAGE_ENGLISH.equals(saved)) return Locale.ENGLISH;
        LocaleListCompat appLocales = AppCompatDelegate.getApplicationLocales();
        if (!appLocales.isEmpty()) {
            Locale first = appLocales.get(0);
            if (first != null) return first;
        }
        return Locale.getDefault();
    }

    public static boolean isHindiSelected(Context context) {
        return LANGUAGE_HINDI.equals(effectiveLocale(context).getLanguage());
    }

    public static boolean isMarathiSelected(Context context) {
        return LANGUAGE_MARATHI.equals(effectiveLocale(context).getLanguage());
    }

    public static boolean isGujaratiSelected(Context context) {
        return LANGUAGE_GUJARATI.equals(effectiveLocale(context).getLanguage());
    }

    public static boolean isTamilSelected(Context context) {
        return LANGUAGE_TAMIL.equals(effectiveLocale(context).getLanguage());
    }

    public static boolean isChineseSelected(Context context) {
        return LANGUAGE_CHINESE.equals(effectiveLocale(context).getLanguage());
    }

    /** Language code ("hi", "mr", "gu", "ta", "zh", or "en") used for on-device import translation and starter recipes. */
    public static String effectiveAppLanguageCode(Context context) {
        String lang = effectiveLocale(context).getLanguage();
        if (LANGUAGE_HINDI.equals(lang)) return LANGUAGE_HINDI;
        if (LANGUAGE_MARATHI.equals(lang)) return LANGUAGE_MARATHI;
        if (LANGUAGE_GUJARATI.equals(lang)) return LANGUAGE_GUJARATI;
        if (LANGUAGE_TAMIL.equals(lang)) return LANGUAGE_TAMIL;
        if (LANGUAGE_CHINESE.equals(lang)) return LANGUAGE_CHINESE;
        return LANGUAGE_ENGLISH;
    }

    /**
     * Returns a context whose resources use the selected app language.
     * Use this in receivers, notification builders and the widget, which
     * otherwise follow the system language only.
     */
    public static Context localizedContext(Context context) {
        String saved = getSavedLanguage(context);
        if (LANGUAGE_SYSTEM.equals(saved)) return context;
        Locale locale = effectiveLocale(context);
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLocales(new LocaleList(locale));
        return context.createConfigurationContext(config);
    }
}
