// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.SequenceInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fetches and merges structured recipe metadata from YouTube, Instagram, and recipe web pages.
 *
 * <p>Fallback chain when a source is private, age/region blocked, or behind a
 * login/consent wall: oEmbed, then watch/post-page OpenGraph tags, then the
 * embed page, then a thumbnail-only result flagged for manual entry. Blocked
 * or empty responses never surface as a recipe name; the caller shows a
 * message and keeps the original link for manual entry.
 */
public final class AddRecipeImportHelper {

    private static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";

    /** How much of a response is inspected for a BOM / meta charset declaration. */
    static final int CHARSET_SNIFF_BYTES = 8192;

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    /**
     * Attributes of a single {@code <meta>} tag that can carry a charset. The tag text fed to
     * this pattern is length-bounded by the caller, so it cannot run away on hostile HTML.
     */
    private static final Pattern META_ATTRIBUTE_PATTERN = Pattern.compile(
            "\\b(charset|http-equiv|content)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
            Pattern.CASE_INSENSITIVE);

    private AddRecipeImportHelper() {
    }

    /** One HTTP fetch: status is -1 when the request itself failed. */
    static final class FetchResult {
        final int status;
        final String body;

        FetchResult(int status, String body) {
            this.status = status;
            this.body = body == null ? "" : body;
        }

        boolean isHttpError() {
            return status < 0 || status >= 400;
        }

        boolean looksBlocked() {
            return status == 401 || status == 403 || status == 404 || status == 429
                    || WebRecipeParserUtil.isBlockedOrLoginWallHtml(
                            body.toLowerCase(java.util.Locale.ROOT));
        }
    }

    /**
     * Downloads and parses recipe details for a normalized HTTP/HTTPS URL on a background thread.
     * Never throws for a blocked/failed fetch: the result is flagged
     * {@code importBlocked}/{@code needsManualEntry} with {@code sourceUrl}
     * preserved and, for YouTube, the thumbnail filled in from the video ID.
     */
    public static WebRecipeParserUtil.ParsedWebRecipe fetchAndParseRecipe(String cleanUrl, String source)
            throws Exception {
        return fetchAndParseRecipe(cleanUrl, source, false, null);
    }

    /**
     * As {@link #fetchAndParseRecipe(String, String)}, then best-effort translates
     * non-English name/notes/ingredients/instructions to English on-device when
     * {@code translateToEnglish} is on. Translation failure (offline, language pack
     * not downloaded yet, unsupported language) keeps the original metadata and
     * never fails the import. {@code originalHeaderTemplate} labels the preserved
     * original text appended to the notes and may contain one {@code %1$s} for the
     * detected language tag.
     */
    public static WebRecipeParserUtil.ParsedWebRecipe fetchAndParseRecipe(
            String cleanUrl, String source, boolean translateToEnglish, String originalHeaderTemplate)
            throws Exception {
        return fetchAndParseRecipe(cleanUrl, source, translateToEnglish,
                originalHeaderTemplate, "en");
    }

    /** As above, translating into {@code targetLanguage} ("hi" when Hindi is selected). */
    public static WebRecipeParserUtil.ParsedWebRecipe fetchAndParseRecipe(
            String cleanUrl, String source, boolean translateEnabled,
            String originalHeaderTemplate, String targetLanguage)
            throws Exception {
        return fetchAndParseRecipe(cleanUrl, source, translateEnabled,
                originalHeaderTemplate, targetLanguage, null);
    }

    /**
     * As above, but translates with the configured AI model when {@code aiConfig}
     * is set (works without Google services); otherwise falls back to on-device ML Kit.
     */
    public static WebRecipeParserUtil.ParsedWebRecipe fetchAndParseRecipe(
            String cleanUrl, String source, boolean translateEnabled,
            String originalHeaderTemplate, String targetLanguage, AiAgentConfig aiConfig)
            throws Exception {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        if (cleanUrl == null || cleanUrl.isEmpty()) {
            parsed.needsManualEntry = true;
            return parsed;
        }
        parsed.sourceUrl = cleanUrl;
        boolean sawBlocked = false;
        boolean sawFailure = false;

        if (LinkParserUtil.SOURCE_YOUTUBE.equals(source)) {
            String ytId = LinkParserUtil.extractYouTubeId(cleanUrl);
            // Thumbnail-only fallback up front, so it survives every fetch failing.
            if (ytId != null) {
                String thumb = LinkParserUtil.getYouTubeThumbnailUrl(ytId);
                if (thumb != null) parsed.thumbnailUrl = thumb;
            }
            String oEmbedUrl = LinkParserUtil.getYouTubeOEmbedUrl(cleanUrl);
            if (oEmbedUrl != null) {
                FetchResult oEmbed = fetchUrl(oEmbedUrl, 50_000, null);
                sawBlocked |= oEmbed.looksBlocked();
                sawFailure |= oEmbed.isHttpError();
                if (!oEmbed.body.isEmpty()) {
                    mergeParsedRecipe(parsed,
                            WebRecipeParserUtil.parseYouTubeOEmbedJson(oEmbed.body, ytId));
                }
            }
            if (parsed.name.isEmpty()) {
                String watchUrl = ytId != null
                        ? LinkParserUtil.getCanonicalYouTubeUrl(ytId) + "&hl=en" : cleanUrl;
                FetchResult watch = fetchUrl(watchUrl, 1_200_000, null);
                sawBlocked |= watch.looksBlocked();
                sawFailure |= watch.isHttpError();
                if (!watch.body.isEmpty()) {
                    mergeParsedRecipe(parsed,
                            WebRecipeParserUtil.parseYouTubeHtml(watch.body, ytId));
                }
            }
            if (parsed.name.isEmpty() && ytId != null) {
                FetchResult embed = fetchUrl(
                        "https://www.youtube.com/embed/" + ytId, 500_000, null);
                sawBlocked |= embed.looksBlocked();
                sawFailure |= embed.isHttpError();
                if (!embed.body.isEmpty()) {
                    mergeParsedRecipe(parsed,
                            WebRecipeParserUtil.parseYouTubeHtml(embed.body, ytId));
                }
            }
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equals(source)) {
            String igUrl = LinkParserUtil.buildCleanInstagramPostUrl(cleanUrl);
            FetchResult page = fetchUrl(
                    igUrl,
                    500_000,
                    "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
            );
            sawBlocked |= page.looksBlocked();
            sawFailure |= page.isHttpError();
            if (!page.body.isEmpty()) {
                mergeParsedRecipe(parsed, WebRecipeParserUtil.parseInstagramHtml(page.body));
            }
            if (parsed.chef.isEmpty() || parsed.name.isEmpty()
                    || (!parsed.hasRichDetails && parsed.notes.isEmpty())) {
                String embedUrl = LinkParserUtil.getInstagramEmbedCaptionedUrl(cleanUrl);
                if (!embedUrl.isEmpty()) {
                    FetchResult embed = fetchUrl(embedUrl, 500_000, null);
                    sawBlocked |= embed.looksBlocked();
                    sawFailure |= embed.isHttpError();
                    if (!embed.body.isEmpty()) {
                        mergeParsedRecipe(parsed,
                                WebRecipeParserUtil.parseInstagramHtml(embed.body));
                    }
                }
            }
        } else if (LinkParserUtil.isSocialSource(source)) {
            // TikTok, Facebook, X, Pinterest: public oEmbed first where one
            // exists, then the post page OpenGraph tags. Facebook has no
            // token-free oEmbed, so it relies on the page fetch; login walls
            // fall through to manual entry with the link preserved.
            String oEmbedUrl = LinkParserUtil.getSocialOEmbedUrl(cleanUrl, source);
            if (oEmbedUrl != null) {
                FetchResult oEmbed = fetchUrl(oEmbedUrl, 100_000, null);
                sawBlocked |= oEmbed.looksBlocked();
                sawFailure |= oEmbed.isHttpError();
                if (!oEmbed.body.isEmpty()) {
                    mergeParsedRecipe(parsed,
                            WebRecipeParserUtil.parseSocialOEmbedJson(oEmbed.body));
                }
            }
            if (parsed.name.isEmpty() || !parsed.hasRichDetails) {
                String ua = LinkParserUtil.SOURCE_FACEBOOK.equals(source)
                        ? "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
                        : null;
                FetchResult page = fetchUrl(cleanUrl, 600_000, ua);
                sawBlocked |= page.looksBlocked();
                sawFailure |= page.isHttpError();
                if (!page.body.isEmpty()) {
                    mergeParsedRecipe(parsed, WebRecipeParserUtil.parseHtml(page.body));
                }
            }
        } else {
            FetchResult page = fetchUrl(cleanUrl, 450_000, null);
            sawBlocked |= page.looksBlocked();
            sawFailure |= page.isHttpError();
            if (!page.body.isEmpty()) {
                mergeParsedRecipe(parsed, WebRecipeParserUtil.parseHtml(page.body));
            }
        }

        WebRecipeParserUtil.sanitizeNoiseFields(parsed);
        parsed.sourceUrl = cleanUrl;
        if (parsed.name.isEmpty()) {
            // Nothing usable fetched: manual entry with the link (and any
            // thumbnail/chef that did come through) instead of an empty import.
            parsed.needsManualEntry = true;
            parsed.importBlocked = sawBlocked || sawFailure;
        } else {
            parsed.needsManualEntry = false;
            parsed.importBlocked = false;
        }
        if (translateEnabled) {
            boolean translatedByAi = false;
            if (aiConfig != null && aiConfig.isConfigured()) {
                translatedByAi = AiImportTranslationUtil.translateIfNeeded(
                        aiConfig, parsed, targetLanguage, originalHeaderTemplate);
            }
            if (!translatedByAi) {
                try (MlKitMetadataTranslator translator = new MlKitMetadataTranslator()) {
                    ImportTranslationUtil.translateIfNeeded(
                            parsed, true, translator, originalHeaderTemplate, targetLanguage);
                } catch (Exception ignored) {
                    // Keep the original metadata; translation must never block import.
                }
            }
        }
        return parsed;
    }

    public static void mergeParsedRecipe(
            WebRecipeParserUtil.ParsedWebRecipe target,
            WebRecipeParserUtil.ParsedWebRecipe source
    ) {
        if (target == null || source == null) return;
        WebRecipeParserUtil.sanitizeNoiseFields(source);
        if (target.name.isEmpty()) target.name = source.name;
        if (target.chef.isEmpty()) target.chef = source.chef;
        if (target.thumbnailUrl.isEmpty()) target.thumbnailUrl = source.thumbnailUrl;
        if (target.ingredients.isEmpty()) target.ingredients = source.ingredients;
        if (target.instructions.isEmpty()) target.instructions = source.instructions;
        if (target.notes.isEmpty()) target.notes = source.notes;
        if (target.servings == 0) target.servings = source.servings;
        if (target.prepTimeMinutes == 0) target.prepTimeMinutes = source.prepTimeMinutes;
        if (target.cookTimeMinutes == 0) target.cookTimeMinutes = source.cookTimeMinutes;
        if (target.category.isEmpty()) target.category = source.category;
        if (target.sourceUrl.isEmpty()) target.sourceUrl = source.sourceUrl;
        target.importBlocked = target.importBlocked || source.importBlocked;
        target.hasRichDetails = !target.ingredients.isEmpty()
                || !target.instructions.isEmpty()
                || target.prepTimeMinutes > 0
                || target.cookTimeMinutes > 0
                || !target.notes.isEmpty();
    }

    /**
     * Fetches a URL without swallowing the outcome: HTTP errors keep their
     * status (and error body, which often carries the login-wall markers) so
     * callers can tell "blocked" apart from "empty metadata".
     */
    static FetchResult fetchUrl(String targetUrl, int maxChars, String customUserAgent) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(targetUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setInstanceFollowRedirects(true);
            String ua = (customUserAgent != null && !customUserAgent.isEmpty())
                    ? customUserAgent
                    : DEFAULT_USER_AGENT;
            conn.setRequestProperty("User-Agent", ua);
            // Accept-Language is intentionally fixed to English: it only asks the server
            // which language variant to serve (e.g. YouTube/Instagram chrome and captions),
            // it does not declare an encoding. Recipe text itself is returned in whatever
            // language the page uses, and its bytes are decoded with the charset resolved
            // below, so Hindi/Marathi/Spanish titles are not affected by this header.
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (stream == null) {
                return new FetchResult(status, "");
            }
            DecodedStream decoded = openDecodedStream(conn);
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(decoded.stream, decoded.charset))) {
                String line;
                while ((line = reader.readLine()) != null && body.length() < maxChars) {
                    body.append(line).append("\n");
                }
            }
            return new FetchResult(status, repairMojibake(body.toString()));
        } catch (Exception e) {
            return new FetchResult(-1, "");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    // The stream and its charset must be resolved together: when the Content-Type header
    // carries no usable charset, the first bytes are read up front to sniff a BOM or meta
    // declaration and then replayed into the decoder, so no content is lost.
    private static final class DecodedStream {
        final InputStream stream;
        final Charset charset;

        DecodedStream(InputStream stream, Charset charset) {
            this.stream = stream;
            this.charset = charset;
        }
    }

    private static DecodedStream openDecodedStream(HttpURLConnection conn) throws Exception {
        InputStream raw = conn.getInputStream();
        Charset headerCharset = charsetFromContentType(conn.getContentType());
        if (headerCharset != null) {
            return new DecodedStream(raw, headerCharset);
        }
        byte[] prefix = new byte[CHARSET_SNIFF_BYTES];
        int length = 0;
        while (length < prefix.length) {
            int read = raw.read(prefix, length, prefix.length - length);
            if (read < 0) break;
            length += read;
        }
        Charset charset = charsetFromPrefix(prefix, length);
        InputStream replayed = new SequenceInputStream(new ByteArrayInputStream(prefix, 0, length), raw);
        return new DecodedStream(replayed, charset);
    }

    /**
     * Decodes a response body using, in order: the Content-Type charset, a BOM, a meta
     * charset / http-equiv declaration in the first {@link #CHARSET_SNIFF_BYTES} bytes, and
     * finally UTF-8. Unknown or malformed charset names fall through to the next source
     * instead of failing the import.
     */
    static String decodeResponseBody(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        Charset charset = resolveCharset(contentType, bytes, Math.min(bytes.length, CHARSET_SNIFF_BYTES));
        return repairMojibake(new String(bytes, charset));
    }

    static Charset resolveCharset(String contentType, byte[] prefix, int prefixLength) {
        Charset headerCharset = charsetFromContentType(contentType);
        if (headerCharset != null) {
            return headerCharset;
        }
        return charsetFromPrefix(prefix, prefixLength);
    }

    /** Parses {@code charset=...} out of a Content-Type header value, or returns null. */
    static Charset charsetFromContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        for (String parameter : contentType.split(";")) {
            int equals = parameter.indexOf('=');
            if (equals < 0) continue;
            if (!"charset".equalsIgnoreCase(parameter.substring(0, equals).trim())) continue;
            return charsetForName(parameter.substring(equals + 1));
        }
        return null;
    }

    /** BOM first, then meta declaration, then UTF-8. */
    static Charset charsetFromPrefix(byte[] prefix, int length) {
        if (prefix == null || length <= 0) {
            return StandardCharsets.UTF_8;
        }
        int available = Math.min(length, prefix.length);
        if (available >= 3
                && (prefix[0] & 0xFF) == 0xEF
                && (prefix[1] & 0xFF) == 0xBB
                && (prefix[2] & 0xFF) == 0xBF) {
            return StandardCharsets.UTF_8;
        }
        if (available >= 2 && (prefix[0] & 0xFF) == 0xFF && (prefix[1] & 0xFF) == 0xFE) {
            return StandardCharsets.UTF_16LE;
        }
        if (available >= 2 && (prefix[0] & 0xFF) == 0xFE && (prefix[1] & 0xFF) == 0xFF) {
            return StandardCharsets.UTF_16BE;
        }
        Charset metaCharset = charsetFromMeta(prefix, available);
        return metaCharset != null ? metaCharset : StandardCharsets.UTF_8;
    }

    /**
     * Finds {@code <meta charset="...">} or
     * {@code <meta http-equiv="Content-Type" content="text/html; charset=...">} in the
     * sniffed prefix. The prefix is viewed through ISO-8859-1, which maps bytes 1:1, so
     * ASCII markup stays readable whatever the page encoding is.
     */
    static Charset charsetFromMeta(byte[] prefix, int length) {
        String head = new String(prefix, 0, length, StandardCharsets.ISO_8859_1);
        String lowerHead = head.toLowerCase(Locale.ROOT);
        int searchFrom = 0;
        while (true) {
            int tagStart = lowerHead.indexOf("<meta", searchFrom);
            if (tagStart < 0) {
                return null;
            }
            int afterName = tagStart + "<meta".length();
            if (afterName < head.length()
                    && !Character.isWhitespace(head.charAt(afterName))
                    && head.charAt(afterName) != '/'
                    && head.charAt(afterName) != '>') {
                searchFrom = afterName;
                continue;
            }
            int tagEnd = head.indexOf('>', afterName);
            if (tagEnd < 0) {
                return null;
            }
            // Bound the attribute scan so a single huge tag cannot stall the import.
            int scanEnd = Math.min(tagEnd, afterName + 2048);
            Charset charset = charsetFromMetaTag(head.substring(afterName, scanEnd));
            if (charset != null) {
                return charset;
            }
            searchFrom = tagEnd + 1;
        }
    }

    private static Charset charsetFromMetaTag(String tagAttributes) {
        String charsetValue = null;
        String httpEquiv = null;
        String content = null;
        Matcher matcher = META_ATTRIBUTE_PATTERN.matcher(tagAttributes);
        while (matcher.find()) {
            String name = matcher.group(1).toLowerCase(Locale.ROOT);
            String value = matcher.group(2) != null ? matcher.group(2)
                    : matcher.group(3) != null ? matcher.group(3)
                    : matcher.group(4);
            if ("charset".equals(name) && charsetValue == null) {
                charsetValue = value;
            } else if ("http-equiv".equals(name) && httpEquiv == null) {
                httpEquiv = value;
            } else if ("content".equals(name) && content == null) {
                content = value;
            }
        }
        Charset declared = null;
        if (charsetValue != null) {
            declared = charsetForName(charsetValue);
        } else if (httpEquiv != null
                && "content-type".equalsIgnoreCase(httpEquiv.trim())
                && content != null) {
            declared = charsetFromContentType(content);
        }
        // A meta tag readable as ASCII cannot itself be UTF-16; per the HTML standard a
        // UTF-16 label in a meta declaration is treated as UTF-8. (A real UTF-16 body is
        // still caught earlier by its BOM, and a UTF-16 Content-Type header is honoured.)
        if (declared != null && declared.name().startsWith("UTF-16")) {
            return StandardCharsets.UTF_8;
        }
        return declared;
    }

    /**
     * Resolves a declared charset name, or returns null when it is missing, malformed, or
     * unsupported so the caller can fall back. Per the HTML standard, pages labelled
     * ISO-8859-1 / US-ASCII are decoded as windows-1252: the printable characters agree,
     * and bytes 0x80-0x9F then yield the smart quotes/dashes servers actually send instead
     * of C1 control characters.
     */
    static Charset charsetForName(String name) {
        if (name == null) {
            return null;
        }
        String cleaned = name.trim();
        if (cleaned.length() >= 2
                && ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                || (cleaned.startsWith("'") && cleaned.endsWith("'")))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
        }
        // Drop anything after the token itself, e.g. a stray parameter in a meta value.
        int end = 0;
        while (end < cleaned.length()) {
            char c = cleaned.charAt(end);
            if (Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' || c == ':') {
                end++;
            } else {
                break;
            }
        }
        cleaned = cleaned.substring(0, end);
        if (cleaned.isEmpty()) {
            return null;
        }
        String normalized = cleaned.toLowerCase(Locale.ROOT);
        if ("iso-8859-1".equals(normalized)
                || "iso8859-1".equals(normalized)
                || "iso_8859-1".equals(normalized)
                || "latin1".equals(normalized)
                || "us-ascii".equals(normalized)
                || "ascii".equals(normalized)) {
            return WINDOWS_1252;
        }
        try {
            return Charset.forName(cleaned);
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            return null;
        }
    }

    /**
     * Repairs common double-encoded UTF-8 mojibake (UTF-8 bytes once decoded as
     * windows-1252, then re-encoded as UTF-8: "café" arriving as "cafÃ©") and strips any
     * U+FFFD replacement characters left over from undecodable bytes. Repair is attempted
     * only when mojibake markers are present and the whole text strictly round-trips
     * through windows-1252 into valid UTF-8 with fewer markers, so correctly decoded
     * Hindi/Marathi/Spanish text is never altered.
     */
    static String repairMojibake(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        String result = text;
        if (result.startsWith("\uFEFF")) {
            result = result.substring(1);
        }
        for (int attempt = 0; attempt < 2 && mojibakeScore(result) > 0; attempt++) {
            String repaired = tryRepairDoubleEncodedUtf8(result);
            if (repaired == null || mojibakeScore(repaired) >= mojibakeScore(result)) {
                break;
            }
            result = repaired;
        }
        if (result.indexOf('\uFFFD') >= 0) {
            result = result.replace("\uFFFD", "");
        }
        return result;
    }

    private static String tryRepairDoubleEncodedUtf8(String text) {
        try {
            ByteBuffer bytes = WINDOWS_1252.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(text));
            CharBuffer decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(bytes);
            return decoded.toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /**
     * Counts lead characters typical of UTF-8 misread as windows-1252 (Ã/Â for Latin
     * scripts, à for Devanagari, â/ð for punctuation and emoji) when followed by another
     * non-ASCII character, which is how the continuation bytes show up.
     */
    private static int mojibakeScore(String text) {
        int score = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '\u00C3' || c == '\u00C2' || c == '\u00E0' || c == '\u00E2' || c == '\u00F0')
                    && text.charAt(i + 1) > 0x7F) {
                score++;
            }
        }
        return score;
    }
}
