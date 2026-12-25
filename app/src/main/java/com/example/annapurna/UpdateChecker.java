// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks the GitHub Releases API for a newer version.
 *
 * <p>The check only runs when the user asks for it, is throttled to at most
 * one network request per {@link #CHECK_INTERVAL_MS}, and only ever talks to
 * allowlisted GitHub hosts. Failures are logged and reported through
 * {@link UpdateCheckCallback#onError(String)} instead of being swallowed;
 * {@link UpdateCheckCallback#onResult} is still always delivered so callers
 * are never left waiting.
 */
public final class UpdateChecker {

    private static final String TAG = "UpdateChecker";

    private static final String GITHUB_RELEASES_API =
            "https://api.github.com/repos/sunzehui/Cookbook/releases/latest";
    private static final String PREF_LAST_CHECK_MS = "last_update_check_ms";
    private static final String PREF_LAST_VERSION = "last_update_check_version";
    private static final String PREF_LAST_DOWNLOAD_URL = "last_update_check_download_url";
    private static final long CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L; // 12 hours

    /** Hard cap on the API response body; a release payload is far smaller. */
    static final int MAX_RESPONSE_BYTES = 1024 * 1024; // 1 MB

    private static final String[] ALLOWED_HOSTS = {
            "github.com",
            "api.github.com",
            "objects.githubusercontent.com"
    };

    /** ABI suffixes used by the per-ABI split APKs published with a release. */
    private static final String[] ABI_SUFFIXES = {
            "-arm64-v8a.apk",
            "-armeabi-v7a.apk",
            "-x86_64.apk",
            "-x86.apk"
    };

    public interface UpdateCheckCallback {
        void onResult(boolean hasUpdate, String latestVersion, String downloadUrl);

        /**
         * Called when the check could not be completed (network error,
         * unexpected HTTP status, oversized or malformed response).
         * {@link #onResult} is still called afterwards with
         * {@code hasUpdate == false}. The default implementation only logs,
         * so existing lambda callers keep working unchanged.
         */
        default void onError(String message) {
            Log.w(TAG, "Update check failed: " + message);
        }
    }

    private UpdateChecker() {
    }

    public static void checkForUpdates(Context context, ExecutorService executor,
                                       UpdateCheckCallback callback) {
        final boolean ownsExecutor = executor == null;
        final ExecutorService exec = ownsExecutor
                ? Executors.newSingleThreadExecutor() : executor;
        final Context appContext = context == null ? null : context.getApplicationContext();

        exec.execute(() -> {
            try {
                runCheck(appContext, callback);
            } finally {
                if (ownsExecutor) {
                    exec.shutdown();
                }
            }
        });
    }

    private static void runCheck(Context context, UpdateCheckCallback callback) {
        String defaultUrl = AboutActivity.GITHUB_REPO + "/releases/latest";
        SharedPreferences prefs = context == null ? null : ThemeHelper.getPrefs(context);

        // Honour the throttle: within the interval, replay the last known
        // result instead of hitting the network again.
        if (prefs != null) {
            long lastCheckMs = prefs.getLong(PREF_LAST_CHECK_MS, 0L);
            String cachedVersion = prefs.getString(PREF_LAST_VERSION, null);
            long now = System.currentTimeMillis();
            if (cachedVersion != null && lastCheckMs > 0
                    && now - lastCheckMs < CHECK_INTERVAL_MS) {
                String cachedUrl = prefs.getString(PREF_LAST_DOWNLOAD_URL, defaultUrl);
                if (!isAllowedUrl(cachedUrl)) {
                    cachedUrl = defaultUrl;
                }
                deliver(callback, isNewerVersion(cachedVersion, BuildConfig.VERSION_NAME),
                        cachedVersion, cachedUrl);
                return;
            }
        }

        try {
            JSONObject json = fetchLatestRelease();
            String rawTag = json.optString("tag_name", "");
            if (rawTag.isEmpty()) {
                throw new IOException("Release response had no tag_name");
            }
            String cleanTag = extractVersionNumber(rawTag);

            String htmlUrl = json.optString("html_url", defaultUrl);
            String downloadUrl = isAllowedUrl(htmlUrl) ? htmlUrl : defaultUrl;

            String apkUrl = selectApkDownloadUrl(json.optJSONArray("assets"));
            if (apkUrl != null) {
                downloadUrl = apkUrl;
            }

            if (prefs != null) {
                prefs.edit()
                        .putLong(PREF_LAST_CHECK_MS, System.currentTimeMillis())
                        .putString(PREF_LAST_VERSION, cleanTag)
                        .putString(PREF_LAST_DOWNLOAD_URL, downloadUrl)
                        .apply();
            }

            deliver(callback, isNewerVersion(cleanTag, BuildConfig.VERSION_NAME),
                    cleanTag, downloadUrl);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            Log.w(TAG, "Update check failed", e);
            if (callback != null) {
                callback.onError(message);
            }
            deliver(callback, false, BuildConfig.VERSION_NAME, defaultUrl);
        }
    }

    private static void deliver(UpdateCheckCallback callback, boolean hasUpdate,
                                String latestVersion, String downloadUrl) {
        if (callback != null) {
            callback.onResult(hasUpdate, latestVersion, downloadUrl);
        }
    }

    private static JSONObject fetchLatestRelease() throws Exception {
        if (!isAllowedUrl(GITHUB_RELEASES_API)) {
            throw new IOException("Refusing to contact non-allowlisted update host");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(GITHUB_RELEASES_API).openConnection();
        try {
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "FanZongcai-Android-App");
            conn.setRequestProperty("Accept", "application/vnd.github+json");

            int status = conn.getResponseCode();
            // HttpURLConnection follows redirects automatically; make sure
            // the response we are about to trust still comes from GitHub.
            if (!isAllowedUrl(conn.getURL().toString())) {
                throw new IOException("Update check redirected to a non-allowlisted host");
            }
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("GitHub Releases API returned HTTP " + status);
            }
            return new JSONObject(readBodyCapped(conn));
        } finally {
            conn.disconnect();
        }
    }

    private static String readBodyCapped(HttpURLConnection conn) throws IOException {
        long declaredLength = conn.getContentLengthLong();
        if (declaredLength > MAX_RESPONSE_BYTES) {
            throw new IOException("Update response exceeds " + MAX_RESPONSE_BYTES + " bytes");
        }
        try (InputStream in = conn.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) {
                    throw new IOException(
                            "Update response exceeds " + MAX_RESPONSE_BYTES + " bytes");
                }
                out.write(buffer, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /**
     * Picks the APK to offer from a release's assets: the universal APK
     * (explicitly named "universal", or carrying no ABI suffix such as
     * {@code Annapurna-v1.2.3.apk}) is preferred so it installs on any
     * device; otherwise the first {@code .apk} asset wins. Assets whose
     * download URL is not on an allowlisted GitHub host are ignored.
     *
     * @return the chosen download URL, or {@code null} if no usable APK asset
     */
    static String selectApkDownloadUrl(JSONArray assets) {
        if (assets == null) {
            return null;
        }
        String firstApkUrl = null;
        String arm64Url = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) {
                continue;
            }
            String name = asset.optString("name", "");
            String url = asset.optString("browser_download_url", "");
            String lower = name.toLowerCase(Locale.US);
            if (!lower.endsWith(".apk") || !isAllowedUrl(url)) {
                continue;
            }
            if (lower.contains("debug")) {
                continue;
            }
            if (lower.contains("universal")) {
                return url;
            }
            if (arm64Url == null && lower.contains("arm64-v8a")) {
                arm64Url = url;
            }
            if (firstApkUrl == null) {
                firstApkUrl = url;
            }
        }
        return arm64Url != null ? arm64Url : firstApkUrl;
    }

    /** Extracts the first dotted numeric version, e.g. "fanzongcai-v2.15.0" -> "2.15.0". */
    static String extractVersionNumber(String tag) {
        if (tag == null) {
            return "";
        }
        Matcher matcher = Pattern.compile("(\\d+(?:\\.\\d+)+)").matcher(tag);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return tag.startsWith("v") ? tag.substring(1) : tag;
    }

    static boolean isUniversalApkName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        if (!lower.endsWith(".apk")) {
            return false;
        }
        if (lower.contains("universal")) {
            return true;
        }
        for (String suffix : ABI_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return false;
            }
        }
        return true;
    }

    /** Only HTTPS URLs on allowlisted GitHub hosts are ever trusted. */
    static boolean isAllowedUrl(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        try {
            URL parsed = new URL(url);
            if (!"https".equalsIgnoreCase(parsed.getProtocol())) {
                return false;
            }
            String host = parsed.getHost().toLowerCase(Locale.US);
            for (String allowed : ALLOWED_HOSTS) {
                if (allowed.equals(host)) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isNewerVersion(String remoteVersion, String currentVersion) {
        if (remoteVersion == null || currentVersion == null) return false;
        String[] remoteParts = remoteVersion.trim().split("\\.");
        String[] currentParts = currentVersion.trim().split("\\.");

        int length = Math.max(remoteParts.length, currentParts.length);
        for (int i = 0; i < length; i++) {
            int remotePart = i < remoteParts.length ? parsePart(remoteParts[i]) : 0;
            int currentPart = i < currentParts.length ? parsePart(currentParts[i]) : 0;

            if (remotePart > currentPart) return true;
            if (remotePart < currentPart) return false;
        }
        return false;
    }

    private static int parsePart(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
