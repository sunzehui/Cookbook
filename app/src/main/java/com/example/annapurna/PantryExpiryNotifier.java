// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Periodic pantry expiry check: a daily inexact alarm (rescheduled on boot
 * and on every app start) plus an opportunistic check when the app opens.
 * All matching items are reported in a single summary notification, and
 * {@link PantryExpiryUtil} signatures in preferences stop the same item
 * state from being notified again on later checks.
 */
public final class PantryExpiryNotifier {

    public static final String CHANNEL_ID = "annapurna_pantry_expiry";

    static final String KEY_NOTIFIED_SIGNATURES = "pantry_expiry_notified_signatures";

    private static final int NOTIFICATION_ID = 4101;
    private static final int ALARM_REQUEST_CODE = 4102;

    private PantryExpiryNotifier() {
    }

    public static void ensureNotificationChannel(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_pantry_expiry_name),
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription(
                context.getString(R.string.notification_channel_pantry_expiry_desc));
        nm.createNotificationChannel(channel);
    }

    /** (Re)schedules the daily check, or cancels it when the toggle is off. */
    public static void schedulePeriodicCheck(Context context) {
        if (context == null) return;
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());
        if (!ThemeHelper.isPantryExpiryNotificationsEnabled(appContext)) {
            cancelPeriodicCheck(appContext);
            return;
        }
        ensureNotificationChannel(appContext);
        AlarmManager alarmManager =
                (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;
        alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                PantryExpiryUtil.nextDailyCheckMillis(System.currentTimeMillis()),
                AlarmManager.INTERVAL_DAY,
                alarmPendingIntent(appContext)
        );
    }

    public static void cancelPeriodicCheck(Context context) {
        if (context == null) return;
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());
        AlarmManager alarmManager =
                (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            PendingIntent existing = PendingIntent.getBroadcast(
                    appContext,
                    ALARM_REQUEST_CODE,
                    new Intent(appContext, PantryExpiryReceiver.class),
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
            );
            if (existing != null) {
                alarmManager.cancel(existing);
                existing.cancel();
            }
        }
        NotificationManager nm =
                (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIFICATION_ID);
    }

    private static PendingIntent alarmPendingIntent(Context appContext) {
        return PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                new Intent(appContext, PantryExpiryReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    /**
     * Runs one expiry check and posts at most one summary notification.
     * Must be called off the main thread (it queries Room).
     *
     * @return number of items included in the notification, 0 if none was posted
     */
    public static int checkAndNotify(Context context) {
        return checkAndNotify(context, System.currentTimeMillis());
    }

    static int checkAndNotify(Context context, long nowMillis) {
        if (context == null) return 0;
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());
        if (!ThemeHelper.isPantryExpiryNotificationsEnabled(appContext)) return 0;

        AppDatabase db = AppDatabase.getInstance(appContext);
        List<PantryItemEntity> expiring = db.pantryDao().getExpiringPantryItemsList(
                PantryExpiryUtil.expiryThresholdMillis(nowMillis));

        SharedPreferences prefs = ThemeHelper.getPrefs(appContext);
        Set<String> notified = new HashSet<>(
                prefs.getStringSet(KEY_NOTIFIED_SIGNATURES, new HashSet<>()));
        List<PantryItemEntity> toNotify =
                PantryExpiryUtil.selectItemsToNotify(expiring, nowMillis, notified);
        if (toNotify.isEmpty()) {
            pruneSignatures(appContext, db, nowMillis, notified);
            return 0;
        }

        if (!hasNotificationPermission(appContext)) {
            // Do not record signatures: once permission is granted, the next
            // check should still be able to report these items.
            return 0;
        }

        ensureNotificationChannel(appContext);
        postSummaryNotification(appContext, toNotify, nowMillis);

        for (PantryItemEntity item : toNotify) {
            notified.add(PantryExpiryUtil.notificationSignature(item, nowMillis));
        }
        pruneSignatures(appContext, db, nowMillis, notified);
        return toNotify.size();
    }

    private static void pruneSignatures(
            Context appContext, AppDatabase db, long nowMillis, Set<String> notified) {
        Set<String> retained = PantryExpiryUtil.retainCurrentSignatures(
                db.pantryDao().getAllPantryItemsList(), nowMillis, notified);
        ThemeHelper.getPrefs(appContext).edit()
                .putStringSet(KEY_NOTIFIED_SIGNATURES, retained)
                .apply();
    }

    static boolean hasNotificationPermission(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void postSummaryNotification(
            Context appContext, List<PantryItemEntity> items, long nowMillis) {
        DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(appContext));
        List<String> names = new ArrayList<>();
        StringBuilder lines = new StringBuilder();
        for (PantryItemEntity item : items) {
            String name = item.getName() != null ? item.getName() : "";
            names.add(name);
            if (lines.length() > 0) lines.append('\n');
            int formatRes = PantryExpiryUtil.isExpired(item, nowMillis)
                    ? R.string.pantry_expiry_expired_format
                    : R.string.pantry_expiry_date_format;
            lines.append(appContext.getString(R.string.bullet_item_format, name))
                    .append(" — ")
                    .append(appContext.getString(formatRes,
                            dateFormat.format(new Date(item.getExpiryDateMillis()))));
        }

        Intent openIntent = new Intent(appContext, PantryActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                appContext,
                ALARM_REQUEST_CODE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String title = appContext.getResources().getQuantityString(
                R.plurals.pantry_expiry_notification_title_plurals,
                items.size(), items.size());
        NotificationCompat.Builder builder = new NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_grocery_list)
                .setContentTitle(title)
                .setContentText(appContext.getString(
                        R.string.pantry_expiry_notification_body, joinNames(names)))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(lines.toString()))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, builder.build());
        }
    }

    private static String joinNames(List<String> names) {
        StringBuilder joined = new StringBuilder();
        for (String name : names) {
            if (joined.length() > 0) joined.append(", ");
            joined.append(name);
        }
        return joined.toString();
    }
}
