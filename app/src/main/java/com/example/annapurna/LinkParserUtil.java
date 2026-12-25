// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LinkParserUtil {

    public static final String SOURCE_LOCAL = "LOCAL";
    public static final String SOURCE_YOUTUBE = "YOUTUBE";
    public static final String SOURCE_INSTAGRAM = "INSTAGRAM";
    public static final String SOURCE_TIKTOK = "TIKTOK";
    public static final String SOURCE_FACEBOOK = "FACEBOOK";
    public static final String SOURCE_X = "X";
    public static final String SOURCE_PINTEREST = "PINTEREST";
    public static final String EMBED_APP_ORIGIN = "https://com.example.annapurna";

    private static final Pattern URL_PATTERN = Pattern.compile("(https?://\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_SOCIAL_URL_PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9._/-])((?:www\\.|m\\.|music\\.|vm\\.|vt\\.|mobile\\.)?"
                    + "(?:youtube\\.com|youtu\\.be|instagram\\.com|tiktok\\.com|facebook\\.com|fb\\.watch"
                    + "|x\\.com|twitter\\.com|t\\.co|pinterest\\.[a-z.]+|pin\\.it"
                    + "|xiaohongshu\\.com|xhslink\\.com|douyin\\.com|iesdouyin\\.com|bilibili\\.com|b23\\.tv"
                    + "|xiachufang\\.com|meishij\\.net|douguo\\.com|weibo\\.com|weibo\\.cn)"
                    + "(?![A-Za-z0-9-]|\\.[A-Za-z0-9])(?:/\\S*)?)",
            Pattern.CASE_INSENSITIVE
    );
    // Real YouTube video IDs are exactly 11 characters.
    private static final Pattern SAFE_YOUTUBE_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final Pattern INSTAGRAM_CODE = Pattern.compile("^[A-Za-z0-9_-]{5,64}$");
    private static final Pattern INSTAGRAM_USERNAME = Pattern.compile("^[A-Za-z0-9._]{1,30}$");
    private static final Pattern NUMERIC_ID = Pattern.compile("^[0-9]{5,30}$");
    private static final Pattern SHORT_CODE = Pattern.compile("^[A-Za-z0-9_-]{4,64}$");
    private static final Pattern SOCIAL_USERNAME = Pattern.compile("^@?[A-Za-z0-9._-]{1,50}$");
    private static final Pattern PINTEREST_HOST = Pattern.compile(
            "^(?:www\\.)?pinterest\\.(?:com|co\\.uk|ca|com\\.au|de|fr|es|it|nl|se|dk|no|fi|ch|at|be|ie|nz|jp|kr|mx|br|cl|co|pe|ph)$");

    private static final Set<String> YOUTUBE_HOSTS = new HashSet<>(Arrays.asList(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtube-nocookie.com",
            "www.youtube-nocookie.com"
    ));
    private static final Set<String> YOUTU_BE_HOSTS = new HashSet<>(Arrays.asList(
            "youtu.be",
            "www.youtu.be"
    ));
    private static final Set<String> INSTAGRAM_HOSTS = new HashSet<>(Arrays.asList(
            "instagram.com",
            "www.instagram.com",
            "m.instagram.com"
    ));
    private static final Set<String> TIKTOK_HOSTS = new HashSet<>(Arrays.asList(
            "tiktok.com", "www.tiktok.com", "m.tiktok.com", "vm.tiktok.com", "vt.tiktok.com"
    ));
    private static final Set<String> FACEBOOK_HOSTS = new HashSet<>(Arrays.asList(
            "facebook.com", "www.facebook.com", "m.facebook.com", "mbasic.facebook.com",
            "web.facebook.com", "fb.watch", "www.fb.watch"
    ));
    private static final Set<String> X_HOSTS = new HashSet<>(Arrays.asList(
            "x.com", "www.x.com", "mobile.x.com", "twitter.com", "www.twitter.com",
            "mobile.twitter.com", "t.co", "www.t.co"
    ));
    private static final Set<String> ALLOWED_EMBED_HOSTS = new HashSet<>(Arrays.asList(
            "youtube-nocookie.com",
            "www.youtube-nocookie.com",
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "consent.youtube.com",
            "youtu.be",
            "instagram.com",
            "www.instagram.com"
    ));
    private static final Set<String> TRACKING_PARAMS = new HashSet<>(Arrays.asList(
            "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid",
            "mc_cid", "mc_eid", "igsh", "igshid", "si", "feature", "ref", "ref_src",
            "ref_url", "_ga", "_gl", "li_fat_id", "vero_id", "rb_clickid", "s_cid",
            "mkt_tok", "pk_campaign", "pk_kwd", "piwik_campaign", "spm", "share_id",
            "trk", "trkcampaign", "hmb_campaign", "hmb_medium", "hmb_source"
    ));

    // Extract raw HTTP/HTTPS URL (or bare YouTube/Instagram link) from text shared by external apps
    public static String extractUrl(String text) {
        if (text == null) return "";
        Matcher matcher = URL_PATTERN.matcher(text);
        if (matcher.find()) {
            return trimTrailingPunctuation(matcher.group(1));
        }
        Matcher bareMatcher = BARE_SOCIAL_URL_PATTERN.matcher(text);
        if (bareMatcher.find()) {
            return "https://" + trimTrailingPunctuation(bareMatcher.group(1));
        }
        return text.trim();
    }

    /**
     * First real web link found in share-sheet candidates (EXTRA_TEXT,
     * EXTRA_SUBJECT, clip data), in order. Unlike {@link #extractUrl}, plain
     * text with no link returns "" instead of the text itself, so a share that
     * carries no link is never mistaken for a recipe URL.
     */
    public static String extractSharedUrl(String... candidates) {
        if (candidates == null) return "";
        for (String candidate : candidates) {
            if (candidate == null || candidate.trim().isEmpty()) continue;
            Matcher matcher = URL_PATTERN.matcher(candidate);
            if (matcher.find()) {
                return trimTrailingPunctuation(matcher.group(1));
            }
            Matcher bareMatcher = BARE_SOCIAL_URL_PATTERN.matcher(candidate);
            if (bareMatcher.find()) {
                return "https://" + trimTrailingPunctuation(bareMatcher.group(1));
            }
        }
        return "";
    }

    /**
     * Strip punctuation that belongs to the surrounding share text, not the URL.
     * Closing brackets are only stripped when unbalanced, so a URL that legitimately
     * ends in a balanced ")" (e.g. a wiki title) keeps it.
     */
    private static String trimTrailingPunctuation(String raw) {
        if (raw == null) return "";
        int end = raw.length();
        while (end > 0) {
            char c = raw.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                    || c == '"' || c == '\'' || c == '…' || c == '’' || c == '”'
                    || c == '»' || c == '*' || c == '`' || c == '|') {
                end--;
            } else if (c == ')' && countChar(raw, end, ')') > countChar(raw, end, '(')) {
                end--;
            } else if (c == ']' && countChar(raw, end, ']') > countChar(raw, end, '[')) {
                end--;
            } else if (c == '}' && countChar(raw, end, '}') > countChar(raw, end, '{')) {
                end--;
            } else if (c == '>' && countChar(raw, end, '>') > countChar(raw, end, '<')) {
                end--;
            } else {
                break;
            }
        }
        return raw.substring(0, end);
    }

    private static int countChar(String text, int end, char target) {
        int count = 0;
        for (int i = 0; i < end; i++) {
            if (text.charAt(i) == target) count++;
        }
        return count;
    }

    /**
     * Canonical form to store for a pasted/shared link:
     * <ul>
     *   <li>YouTube video (watch, youtu.be, shorts, live, mobile, music, embed)
     *       -&gt; {@code https://www.youtube.com/watch?v=<id>}</li>
     *   <li>Instagram post/reel/TV -&gt; {@code https://www.instagram.com/<type>/<code>/}
     *       ({@code reels} is canonicalised to {@code reel})</li>
     *   <li>Other web links keep their path and meaningful query parameters, with
     *       tracking parameters (utm_*, fbclid, igsh, si, ...) removed.</li>
     *   <li>YouTube/Instagram links that do not point at a specific video or post
     *       (channel, profile, search, playlist, explore, ...) return "" so they are
     *       never stored as a recipe video; see {@link #isUnsupportedSocialUrl}.</li>
     *   <li>Local {@code content://}/{@code file://} paths and plain text pass through.</li>
     * </ul>
     */
    public static String normalizeWebUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return "";
        String extracted = extractUrl(rawUrl);
        if (extracted.isEmpty()) return "";
        String lower = extracted.toLowerCase(Locale.ROOT);
        if (lower.startsWith("content://") || lower.startsWith("file://")) {
            return extracted;
        }
        URI uri = parseWebUri(extracted);
        if (uri == null) {
            return extracted;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            String videoId = extractYouTubeIdFromUri(uri, host);
            return videoId != null ? getCanonicalYouTubeUrl(videoId) : "";
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            String canonical = canonicalInstagramUrlFromUri(uri);
            return canonical != null ? canonical : "";
        }
        String social = canonicalSocialUrlFromUri(uri, host);
        if (social != null) {
            return social;
        }
        if (isNewSocialHost(host)) {
            return "";
        }
        return rebuildWithoutTrackingParams(uri, host);
    }

    /**
     * Importable recipe link found in copied text, or "" when there is none.
     * Accepts a specific YouTube video, Instagram post/reel, or recipe web page
     * link, including one buried in share text, and returns its canonical form.
     * Plain text, local file paths, and social links that do not point at one
     * video or post (channel, profile, search, ...) return "" so the clipboard
     * prompt never offers a link the import would only reject.
     */
    public static String extractImportableClipboardUrl(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        String extracted = extractUrl(text);
        String lower = extracted.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return "";
        }
        if (isUnsupportedSocialUrl(extracted)) {
            return "";
        }
        String normalized = normalizeWebUrl(text);
        String normalizedLower = normalized.toLowerCase(Locale.ROOT);
        if (!normalizedLower.startsWith("https://") && !normalizedLower.startsWith("http://")) {
            return "";
        }
        return normalized;
    }

    /**
     * Identity key used to spot a link that was already imported. YouTube and
     * Instagram variants collapse through {@link #normalizeWebUrl}; other web
     * links additionally ignore scheme, a leading {@code www.}, the fragment,
     * a trailing slash and query parameter order, so the same recipe page
     * shared in slightly different forms still matches. Local paths, plain
     * text and unsupported social links return "" and never count as duplicates.
     */
    public static String duplicateImportKey(String rawUrl) {
        String normalized = normalizeWebUrl(rawUrl);
        if (normalized.isEmpty()
                || (!normalized.startsWith("https://") && !normalized.startsWith("http://"))) {
            return "";
        }
        URI uri = parseWebUri(normalized);
        if (uri == null) return "";
        String host = hostOf(uri);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        String path = uri.getRawPath() != null ? uri.getRawPath() : "";
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        StringBuilder key = new StringBuilder(host).append(path);
        String query = filterTrackingParams(uri.getRawQuery());
        if (!query.isEmpty()) {
            String[] pairs = query.split("&");
            Arrays.sort(pairs);
            key.append('?').append(String.join("&", pairs));
        }
        return key.toString();
    }

    /** True when two links point at the same importable video, post or page. */
    public static boolean isSameImportUrl(String first, String second) {
        String firstKey = duplicateImportKey(first);
        return !firstKey.isEmpty() && firstKey.equals(duplicateImportKey(second));
    }

    // Determine platform source type from the exact host, never a substring of the URL
    public static String detectSource(String url) {
        URI uri = parseWebUri(url);
        if (uri == null) {
            return SOURCE_LOCAL;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            return SOURCE_YOUTUBE;
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            return SOURCE_INSTAGRAM;
        }
        String social = socialSourceForHost(host);
        return social != null ? social : SOURCE_LOCAL;
    }

    public static boolean isSocialSource(String source) {
        return SOURCE_YOUTUBE.equals(source) || SOURCE_INSTAGRAM.equals(source)
                || SOURCE_TIKTOK.equals(source) || SOURCE_FACEBOOK.equals(source)
                || SOURCE_X.equals(source) || SOURCE_PINTEREST.equals(source);
    }

    /** True when the link points at one specific TikTok/Facebook/X/Pinterest post. */
    public static boolean isValidSocialPostUrl(String url) {
        URI uri = parseWebUri(url);
        if (uri == null) return false;
        String host = hostOf(uri);
        if (isYouTubeHost(host)) return extractYouTubeIdFromUri(uri, host) != null;
        if (INSTAGRAM_HOSTS.contains(host)) return canonicalInstagramUrlFromUri(uri) != null;
        return canonicalSocialUrlFromUri(uri, host) != null;
    }

    /**
     * Public oEmbed endpoint for platforms that offer one without a token
     * (TikTok, X, Pinterest), or null when there is none (Facebook needs a
     * token, so its links go through the OpenGraph page fetch instead).
     */
    public static String getSocialOEmbedUrl(String cleanUrl, String source) {
        if (cleanUrl == null || cleanUrl.isEmpty()) return null;
        String endpoint;
        if (SOURCE_TIKTOK.equals(source)) {
            endpoint = "https://www.tiktok.com/oembed?url=";
        } else if (SOURCE_X.equals(source)) {
            endpoint = "https://publish.twitter.com/oembed?url=";
        } else if (SOURCE_PINTEREST.equals(source)) {
            endpoint = "https://www.pinterest.com/oembed.json?url=";
        } else {
            return null;
        }
        try {
            return endpoint + URLEncoder.encode(cleanUrl, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return null;
        }
    }

    public static boolean isValidYouTubeVideoUrl(String url) {
        URI uri = parseWebUri(url);
        return uri != null && isYouTubeHost(hostOf(uri))
                && extractYouTubeIdFromUri(uri, hostOf(uri)) != null;
    }

    public static boolean isValidInstagramPostUrl(String url) {
        URI uri = parseWebUri(url);
        return uri != null && INSTAGRAM_HOSTS.contains(hostOf(uri))
                && canonicalInstagramUrlFromUri(uri) != null;
    }

    /**
     * True for a YouTube/Instagram link that does not point at one specific video or
     * post (channel, profile, search results, playlist, explore, stories, a malformed
     * video ID, ...). Callers should reject these with a clear message instead of
     * storing or trying to import them.
     */
    public static boolean isUnsupportedSocialUrl(String url) {
        URI uri = parseWebUri(url);
        if (uri == null) {
            return false;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            return extractYouTubeIdFromUri(uri, host) == null;
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            return canonicalInstagramUrlFromUri(uri) == null;
        }
        if (isNewSocialHost(host)) {
            return canonicalSocialUrlFromUri(uri, host) == null;
        }
        return false;
    }

    /**
     * Allowlist check for WebView top-level/frame navigation URLs inside embedded players.
     */
    public static boolean isAllowedEmbedUri(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            if (!"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            return ALLOWED_EMBED_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // Extract YouTube video ID from watch, youtu.be, Shorts, live, mobile, music, or embed URLs
    public static String extractYouTubeId(String url) {
        URI uri = parseWebUri(url);
        if (uri == null || !isYouTubeHost(hostOf(uri))) {
            return null;
        }
        return extractYouTubeIdFromUri(uri, hostOf(uri));
    }

    private static String extractYouTubeIdFromUri(URI uri, String host) {
        List<String> segments = pathSegments(uri);
        if (YOUTU_BE_HOSTS.contains(host)) {
            return segments.size() == 1 ? validYouTubeIdOrNull(segments.get(0)) : null;
        }
        if (segments.size() == 1 && "watch".equalsIgnoreCase(segments.get(0))) {
            return validYouTubeIdOrNull(queryParam(uri, "v"));
        }
        if (segments.size() == 2) {
            String type = segments.get(0).toLowerCase(Locale.ROOT);
            if (type.equals("shorts") || type.equals("live") || type.equals("embed")
                    || type.equals("v") || type.equals("videos")) {
                return validYouTubeIdOrNull(segments.get(1));
            }
        }
        return null;
    }

    private static String validYouTubeIdOrNull(String candidate) {
        return candidate != null && SAFE_YOUTUBE_ID.matcher(candidate).matches() ? candidate : null;
    }

    public static String getCanonicalYouTubeUrl(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return null;
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    public static String getYouTubeOEmbedUrl(String rawUrl) {
        String videoId = extractYouTubeId(rawUrl);
        if (videoId == null) return null;
        try {
            return "https://www.youtube.com/oembed?url="
                    + URLEncoder.encode(getCanonicalYouTubeUrl(videoId), StandardCharsets.UTF_8.name())
                    + "&format=json";
        } catch (UnsupportedEncodingException e) {
            return null;
        }
    }

    // Build HQ YouTube thumbnail image URL
    public static String getYouTubeThumbnailUrl(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return null;
        return "https://img.youtube.com/vi/" + videoId + "/hqdefault.jpg";
    }

    /**
     * Canonical Instagram post/reel/TV URL, "" for an Instagram link that is not a
     * specific post (profile, explore, stories, ...), or the cleaned URL unchanged
     * for non-Instagram links.
     */
    public static String buildCleanInstagramPostUrl(String url) {
        URI uri = parseWebUri(url);
        if (uri != null && INSTAGRAM_HOSTS.contains(hostOf(uri))) {
            String canonical = canonicalInstagramUrlFromUri(uri);
            return canonical != null ? canonical : "";
        }
        return normalizeWebUrl(url);
    }

    private static String canonicalInstagramUrlFromUri(URI uri) {
        List<String> segments = pathSegments(uri);
        // Allow a trailing embed path on a stored/copied embed URL.
        if (segments.size() >= 3 && "embed".equalsIgnoreCase(segments.get(segments.size() - 1))) {
            segments = segments.subList(0, segments.size() - 1);
        } else if (segments.size() >= 4
                && "embed".equalsIgnoreCase(segments.get(segments.size() - 2))
                && "captioned".equalsIgnoreCase(segments.get(segments.size() - 1))) {
            segments = segments.subList(0, segments.size() - 2);
        }

        String type = null;
        String code = null;
        if (segments.size() == 2) {
            // /p/<code>, /reel/<code>, /reels/<code>, /tv/<code>
            type = segments.get(0);
            code = segments.get(1);
        } else if (segments.size() == 3 && "share".equalsIgnoreCase(segments.get(0))) {
            // Share-sheet links: /share/reel/<code>, /share/p/<code>
            type = segments.get(1);
            code = segments.get(2);
        } else if (segments.size() == 3
                && INSTAGRAM_USERNAME.matcher(segments.get(0)).matches()) {
            // Username-prefixed links: /<username>/reel/<code>, /<username>/p/<code>
            type = segments.get(1);
            code = segments.get(2);
        }
        if (type == null || code == null || !INSTAGRAM_CODE.matcher(code).matches()) {
            return null;
        }
        String canonicalType;
        switch (type.toLowerCase(Locale.ROOT)) {
            case "p":
                canonicalType = "p";
                break;
            case "reel":
            case "reels":
                canonicalType = "reel";
                break;
            case "tv":
                canonicalType = "tv";
                break;
            default:
                return null;
        }
        return "https://www.instagram.com/" + canonicalType + "/" + code + "/";
    }

    public static String getInstagramEmbedCaptionedUrl(String url) {
        String cleanUrl = buildCleanInstagramPostUrl(url);
        if (!cleanUrl.startsWith("https://www.instagram.com/")) return "";
        return cleanUrl + "embed/captioned/";
    }

    // Format responsive HTML for embedding YouTube in WebView with valid app Referer/origin (avoids Error 153)
    public static String getYouTubeEmbedHtml(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return "";
        String encodedOrigin;
        try {
            encodedOrigin = URLEncoder.encode(EMBED_APP_ORIGIN, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            encodedOrigin = "https%3A%2F%2Fcom.example.annapurna";
        }
        return "<!DOCTYPE html><html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">" +
                "<style>html,body{margin:0;padding:0;width:100%;height:100%;background-color:#000000;overflow:hidden;}" +
                "iframe{width:100%;height:100%;border:0;display:block;}</style>" +
                "</head><body>" +
                "<iframe src=\"https://www.youtube.com/embed/" + videoId +
                "?playsinline=1&enablejsapi=1&rel=0&fs=1&autoplay=1&origin=" + encodedOrigin + "\" " +
                "referrerpolicy=\"strict-origin-when-cross-origin\" " +
                "allow=\"accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen\" " +
                "allowfullscreen></iframe>" +
                "</body></html>";
    }

    // Format HTML for embedding Instagram Reels/Posts in WebView
    public static String getInstagramEmbedHtml(String url) {
        if (url == null) return "";
        String cleanUrl = buildCleanInstagramPostUrl(url);
        if (!cleanUrl.startsWith("https://www.instagram.com/")) return "";
        return "<!DOCTYPE html><html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">" +
                "<style>html,body{margin:0;padding:0;width:100%;height:100%;background-color:#000000;overflow:hidden;}" +
                "iframe{width:100%;height:100%;border:0;display:block;}</style>" +
                "</head><body>" +
                "<iframe src=\"" + cleanUrl + "embed\" frameborder=\"0\" scrolling=\"yes\" allowtransparency=\"true\" allowfullscreen></iframe>" +
                "</body></html>";
    }


    private static String socialSourceForHost(String host) {
        if (TIKTOK_HOSTS.contains(host)) return SOURCE_TIKTOK;
        if (FACEBOOK_HOSTS.contains(host)) return SOURCE_FACEBOOK;
        if (X_HOSTS.contains(host)) return SOURCE_X;
        if (isPinterestHost(host)) return SOURCE_PINTEREST;
        return null;
    }

    private static boolean isPinterestHost(String host) {
        return "pin.it".equals(host) || "www.pin.it".equals(host)
                || PINTEREST_HOST.matcher(host).matches();
    }

    private static boolean isNewSocialHost(String host) {
        return socialSourceForHost(host) != null;
    }

    /**
     * Canonical TikTok/Facebook/X/Pinterest post URL, or null when the link is
     * not one specific post (profile, search, home, board, ...). Short links
     * (vm.tiktok.com, fb.watch, t.co, pin.it, facebook share codes) keep their
     * code; the fetch follows the redirect to the real post.
     */
    private static String canonicalSocialUrlFromUri(URI uri, String host) {
        String source = socialSourceForHost(host);
        if (source == null) return null;
        List<String> seg = pathSegments(uri);
        switch (source) {
            case SOURCE_TIKTOK:
                return canonicalTikTokUrl(uri, host, seg);
            case SOURCE_FACEBOOK:
                return canonicalFacebookUrl(uri, host, seg);
            case SOURCE_X:
                return canonicalXUrl(host, seg);
            case SOURCE_PINTEREST:
                return canonicalPinterestUrl(host, seg);
            default:
                return null;
        }
    }

    private static String canonicalTikTokUrl(URI uri, String host, List<String> seg) {
        if (host.startsWith("vm.") || host.startsWith("vt.")) {
            return seg.size() == 1 && SHORT_CODE.matcher(seg.get(0)).matches()
                    ? "https://" + host + "/" + seg.get(0) + "/" : null;
        }
        if (seg.size() == 2 && "t".equalsIgnoreCase(seg.get(0))
                && SHORT_CODE.matcher(seg.get(1)).matches()) {
            return "https://www.tiktok.com/t/" + seg.get(1) + "/";
        }
        if (seg.size() == 2 && "v".equalsIgnoreCase(seg.get(0))) {
            String id = seg.get(1).replaceAll("(?i)\\.html$", "");
            return NUMERIC_ID.matcher(id).matches()
                    ? "https://m.tiktok.com/v/" + id + ".html" : null;
        }
        if (seg.size() == 3 && seg.get(0).startsWith("@")
                && SOCIAL_USERNAME.matcher(seg.get(0)).matches()
                && ("video".equalsIgnoreCase(seg.get(1)) || "photo".equalsIgnoreCase(seg.get(1)))
                && NUMERIC_ID.matcher(seg.get(2)).matches()) {
            return "https://www.tiktok.com/" + seg.get(0) + "/"
                    + seg.get(1).toLowerCase(Locale.ROOT) + "/" + seg.get(2);
        }
        return null;
    }

    private static String canonicalFacebookUrl(URI uri, String host, List<String> seg) {
        if (host.endsWith("fb.watch")) {
            return seg.size() == 1 && SHORT_CODE.matcher(seg.get(0)).matches()
                    ? "https://fb.watch/" + seg.get(0) + "/" : null;
        }
        String base = "https://www.facebook.com";
        if (seg.size() == 1 && "watch".equalsIgnoreCase(seg.get(0))) {
            String v = queryParam(uri, "v");
            return v != null && NUMERIC_ID.matcher(v).matches() ? base + "/watch/?v=" + v : null;
        }
        if (seg.size() == 1 && ("photo".equalsIgnoreCase(seg.get(0))
                || "photo.php".equalsIgnoreCase(seg.get(0)))) {
            String fbid = queryParam(uri, "fbid");
            return fbid != null && NUMERIC_ID.matcher(fbid).matches()
                    ? base + "/photo/?fbid=" + fbid : null;
        }
        if (seg.size() == 1 && "permalink.php".equalsIgnoreCase(seg.get(0))) {
            String story = queryParam(uri, "story_fbid");
            String id = queryParam(uri, "id");
            return story != null && NUMERIC_ID.matcher(story).matches()
                    && id != null && NUMERIC_ID.matcher(id).matches()
                    ? base + "/permalink.php?story_fbid=" + story + "&id=" + id : null;
        }
        if (seg.size() == 2 && "reel".equalsIgnoreCase(seg.get(0))
                && NUMERIC_ID.matcher(seg.get(1)).matches()) {
            return base + "/reel/" + seg.get(1);
        }
        if (seg.size() == 3 && "share".equalsIgnoreCase(seg.get(0))
                && ("r".equalsIgnoreCase(seg.get(1)) || "v".equalsIgnoreCase(seg.get(1))
                    || "p".equalsIgnoreCase(seg.get(1)))
                && SHORT_CODE.matcher(seg.get(2)).matches()) {
            return base + "/share/" + seg.get(1).toLowerCase(Locale.ROOT) + "/" + seg.get(2) + "/";
        }
        if (seg.size() == 3 && SOCIAL_USERNAME.matcher(seg.get(0)).matches()
                && ("videos".equalsIgnoreCase(seg.get(1)) || "posts".equalsIgnoreCase(seg.get(1))
                    || "reel".equalsIgnoreCase(seg.get(1)))
                && NUMERIC_ID.matcher(seg.get(2)).matches()) {
            return base + "/" + seg.get(0) + "/"
                    + seg.get(1).toLowerCase(Locale.ROOT) + "/" + seg.get(2);
        }
        return null;
    }

    private static String canonicalXUrl(String host, List<String> seg) {
        if (host.endsWith("t.co")) {
            return seg.size() == 1 && SHORT_CODE.matcher(seg.get(0)).matches()
                    ? "https://t.co/" + seg.get(0) : null;
        }
        if (seg.size() == 3 && "status".equalsIgnoreCase(seg.get(1))
                && SOCIAL_USERNAME.matcher(seg.get(0)).matches()
                && NUMERIC_ID.matcher(seg.get(2)).matches()) {
            return "https://x.com/" + seg.get(0) + "/status/" + seg.get(2);
        }
        if (seg.size() == 3 && "i".equalsIgnoreCase(seg.get(0))
                && "status".equalsIgnoreCase(seg.get(1))
                && NUMERIC_ID.matcher(seg.get(2)).matches()) {
            return "https://x.com/i/status/" + seg.get(2);
        }
        if (seg.size() == 4 && "i".equalsIgnoreCase(seg.get(0))
                && "web".equalsIgnoreCase(seg.get(1))
                && "status".equalsIgnoreCase(seg.get(2))
                && NUMERIC_ID.matcher(seg.get(3)).matches()) {
            return "https://x.com/i/status/" + seg.get(3);
        }
        return null;
    }

    private static String canonicalPinterestUrl(String host, List<String> seg) {
        if (host.endsWith("pin.it")) {
            return seg.size() == 1 && SHORT_CODE.matcher(seg.get(0)).matches()
                    ? "https://pin.it/" + seg.get(0) : null;
        }
        if (seg.size() == 2 && "pin".equalsIgnoreCase(seg.get(0))) {
            String slug = seg.get(1);
            String id = slug.contains("--") ? slug.substring(slug.lastIndexOf("--") + 2) : slug;
            return NUMERIC_ID.matcher(id).matches()
                    ? "https://www.pinterest.com/pin/" + id + "/" : null;
        }
        return null;
    }

    private static boolean isYouTubeHost(String host) {
        return YOUTUBE_HOSTS.contains(host) || YOUTU_BE_HOSTS.contains(host);
    }

    /**
     * Parse the first web URL in {@code raw} (share text and bare social links included).
     * Returns null for local paths, plain text, non-http(s) schemes, URLs without a
     * host, and URLs carrying userinfo or a non-standard port, which are never treated
     * as a trusted social host.
     */
    private static URI parseWebUri(String raw) {
        if (raw == null) return null;
        String extracted = extractUrl(raw);
        if (extracted.startsWith("//")) {
            extracted = "https:" + extracted;
        }
        URI uri;
        try {
            uri = URI.create(extracted);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            return null;
        }
        if (uri.getHost() == null || uri.getUserInfo() != null) {
            return null;
        }
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443) {
            return null;
        }
        return uri;
    }

    private static String hostOf(URI uri) {
        if (uri == null || uri.getHost() == null) return "";
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    }

    private static List<String> pathSegments(URI uri) {
        List<String> segments = new ArrayList<>();
        String rawPath = uri.getRawPath();
        if (rawPath == null) return segments;
        for (String segment : rawPath.split("/")) {
            if (!segment.isEmpty()) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String queryParam(URI uri, String name) {
        String rawQuery = uri.getRawQuery();
        if (rawQuery == null) return null;
        for (String pair : rawQuery.split("&")) {
            int equals = pair.indexOf('=');
            String key = equals >= 0 ? pair.substring(0, equals) : pair;
            if (name.equals(key)) {
                return equals >= 0 ? pair.substring(equals + 1) : "";
            }
        }
        return null;
    }

    private static String rebuildWithoutTrackingParams(URI uri, String host) {
        if (uri == null || uri.getScheme() == null || host == null || host.isEmpty()) return "";
        StringBuilder rebuilt = new StringBuilder();
        rebuilt.append(uri.getScheme().toLowerCase(Locale.ROOT)).append("://");
        if (host.contains(":")) {
            rebuilt.append('[').append(host).append(']');
        } else {
            rebuilt.append(host);
        }
        int port = uri.getPort();
        boolean defaultPort = ("http".equalsIgnoreCase(uri.getScheme()) && port == 80)
                || ("https".equalsIgnoreCase(uri.getScheme()) && port == 443);
        if (port != -1 && !defaultPort) {
            rebuilt.append(':').append(port);
        }
        if (uri.getRawPath() != null) {
            rebuilt.append(uri.getRawPath());
        }
        String query = filterTrackingParams(uri.getRawQuery());
        if (!query.isEmpty()) {
            rebuilt.append('?').append(query);
        }
        if (uri.getRawFragment() != null && !uri.getRawFragment().isEmpty()) {
            rebuilt.append('#').append(uri.getRawFragment());
        }
        return rebuilt.toString();
    }

    private static String filterTrackingParams(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) return "";
        List<String> kept = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) continue;
            int equals = pair.indexOf('=');
            String key = (equals >= 0 ? pair.substring(0, equals) : pair).toLowerCase(Locale.ROOT);
            if (!key.startsWith("utm_") && !TRACKING_PARAMS.contains(key)) {
                kept.add(pair);
            }
        }
        return String.join("&", kept);
    }
}
