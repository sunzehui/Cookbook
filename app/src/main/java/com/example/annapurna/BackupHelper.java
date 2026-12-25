// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class BackupHelper {

    public static final int BACKUP_VERSION = 3;
    public static final String ZIP_BACKUP_JSON_ENTRY = "backup.json";
    public static final String ZIP_PHOTOS_DIR_PREFIX = "recipe_photos/";
    public static final String ZIP_VIDEOS_DIR_PREFIX = "recipe_videos/";

    private static final int MAX_ZIP_ENTRIES = 500;
    private static final long MAX_ZIP_JSON_BYTES = 16L * 1024L * 1024L;
    private static final long MAX_ZIP_PHOTO_BYTES = 25L * 1024L * 1024L;
    private static final long MAX_ZIP_VIDEO_BYTES = 250L * 1024L * 1024L;
    // Whole-archive guards, on top of the per-entry caps above: a backup
    // must not decompress to more than this in total, and once it is
    // non-trivial in size it must not expand at an extreme ratio
    // (zip-bomb shape). Real backups are JSON plus JPEG/MP4 media, which
    // compress at well under 10:1, so 100:1 leaves ample headroom.
    private static final long MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L;
    private static final int MAX_ZIP_COMPRESSION_RATIO = 100;
    private static final long ZIP_RATIO_GUARD_MIN_UNCOMPRESSED_BYTES = 10L * 1024L * 1024L;

    public static class BackupBundle {
        public final List<RecipeEntity> recipes = new ArrayList<>();
        public final List<MealPlanEntity> mealPlans = new ArrayList<>();
        public final List<GroceryItemEntity> groceryItems = new ArrayList<>();
        public final List<PantryItemEntity> pantryItems = new ArrayList<>();
        public final List<RecipeLabelEntity> labels = new ArrayList<>();
    }

    public static boolean exportRecipesToJson(Context context, Uri destinationUri, List<RecipeEntity> recipes) {
        BackupBundle bundle = new BackupBundle();
        if (recipes != null) bundle.recipes.addAll(recipes);
        return exportFullBackupToJson(context, destinationUri, bundle);
    }

    public static boolean exportFullBackupToJson(Context context, Uri destinationUri, BackupBundle bundle) {
        try {
            String json = serializeBackupBundleToJsonString(bundle);
            try (OutputStream outputStream = context.getContentResolver().openOutputStream(destinationUri)) {
                if (outputStream != null) {
                    outputStream.write(json.getBytes(StandardCharsets.UTF_8));
                    return true;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    public static boolean exportFullBackupToZip(Context context, Uri destinationUri, BackupBundle bundle) {
        return exportFullBackupToZip(context, destinationUri, bundle, false);
    }

    public static boolean exportFullBackupToZip(
            Context context,
            Uri destinationUri,
            BackupBundle bundle,
            boolean includeVideos
    ) {
        try (OutputStream outputStream = context.getContentResolver().openOutputStream(destinationUri)) {
            if (outputStream == null) return false;
            File photosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
            File videosDir = includeVideos
                    ? new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS)
                    : null;
            return writeBackupZipToStream(outputStream, bundle, photosDir, videosDir);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Exports a single recipe and any locally stored photo/video into a shareable ZIP bundle in app cache.
     */
    public static File exportSingleRecipeBundleToCache(
            Context context,
            RecipeEntity recipe,
            boolean includeVideos
    ) {
        if (context == null || recipe == null) return null;
        File shareDir = new File(context.getCacheDir(), "shared_bundles");
        if (!shareDir.exists() && !shareDir.mkdirs()) {
            return null;
        }
        File[] oldFiles = shareDir.listFiles();
        if (oldFiles != null) {
            for (File old : oldFiles) {
                if (old != null && old.isFile()) {
                    //noinspection ResultOfMethodCallIgnored
                    old.delete();
                }
            }
        }

        String safeName = RecipeScalerUtil.suggestSafeExportFilename(recipe.getName(), "zip");
        File outFile = new File(shareDir, safeName);
        BackupBundle singleBundle = new BackupBundle();
        singleBundle.recipes.add(recipe);

        File photosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
        File videosDir = includeVideos
                ? new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS)
                : null;
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (writeBackupZipToStream(fos, singleBundle, photosDir, videosDir)) {
                return outFile;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (outFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
        }
        return null;
    }

    public static boolean writeBackupZipToStream(OutputStream outputStream, BackupBundle bundle, File photosDir) {
        return writeBackupZipToStream(outputStream, bundle, photosDir, null);
    }

    public static boolean writeBackupZipToStream(
            OutputStream outputStream,
            BackupBundle bundle,
            File photosDir,
            File videosDir
    ) {
        if (outputStream == null) return false;
        try (ZipOutputStream zos = new ZipOutputStream(outputStream)) {
            Map<String, File> zipMediaEntries = new LinkedHashMap<>();
            Map<Integer, String> recipeThumbOverrides = new HashMap<>();
            Map<Integer, String> recipeVideoOverrides = new HashMap<>();

            if (bundle != null) {
                collectOwnedMediaEntries(bundle, photosDir, MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS,
                        ZIP_PHOTOS_DIR_PREFIX, true, zipMediaEntries, recipeThumbOverrides);
                collectOwnedMediaEntries(bundle, videosDir, MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS,
                        ZIP_VIDEOS_DIR_PREFIX, false, zipMediaEntries, recipeVideoOverrides);
            }

            String json = serializeBackupBundleToJsonString(bundle, recipeThumbOverrides, recipeVideoOverrides);
            zos.putNextEntry(new ZipEntry(ZIP_BACKUP_JSON_ENTRY));
            zos.write(json.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            byte[] buffer = new byte[16 * 1024];
            for (Map.Entry<String, File> entry : zipMediaEntries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                try (InputStream fis = new FileInputStream(entry.getValue())) {
                    int read;
                    while ((read = fis.read(buffer)) != -1) {
                        zos.write(buffer, 0, read);
                    }
                }
                zos.closeEntry();
            }
            zos.finish();
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void collectOwnedMediaEntries(
            BackupBundle bundle,
            File mediaDir,
            String folderName,
            String zipPrefix,
            boolean isThumbnail,
            Map<String, File> outEntries,
            Map<Integer, String> outOverrides
    ) {
        if (mediaDir == null || !mediaDir.isDirectory()) return;
        for (int i = 0; i < bundle.recipes.size(); i++) {
            RecipeEntity recipe = bundle.recipes.get(i);
            String rawPath = isThumbnail ? recipe.getThumbnailUrl() : recipe.getVideoPath();
            String filename = MediaStorageCleanupUtil.extractOwnedFilename(rawPath, folderName);
            if (filename != null) {
                File mediaFile = new File(mediaDir, filename);
                if (mediaFile.exists() && mediaFile.isFile()) {
                    String entryName = zipPrefix + filename;
                    outEntries.put(entryName, mediaFile);
                    outOverrides.put(i, entryName);
                }
            }
        }
    }

    public static List<RecipeEntity> importRecipesFromJson(Context context, Uri sourceUri) {
        return importFullBackupFromJson(context, sourceUri).recipes;
    }

    public static class BackupSummary {
        public final int recipeCount;
        public final int mealPlanCount;
        public final int pantryItemCount;
        public final int photoCount;

        public BackupSummary(int recipeCount, int mealPlanCount, int pantryItemCount, int photoCount) {
            this.recipeCount = recipeCount;
            this.mealPlanCount = mealPlanCount;
            this.pantryItemCount = pantryItemCount;
            this.photoCount = photoCount;
        }
    }

    public static BackupSummary inspectBackupSummary(BackupBundle bundle) {
        if (bundle == null) return new BackupSummary(0, 0, 0, 0);
        int photos = 0;
        for (RecipeEntity r : bundle.recipes) {
            if (r != null && r.getThumbnailUrl() != null && !r.getThumbnailUrl().isEmpty()) {
                photos++;
            }
        }
        return new BackupSummary(
            bundle.recipes.size(),
            bundle.mealPlans.size(),
            bundle.pantryItems.size(),
            photos
        );
    }

    public static BackupBundle importFullBackupFromJson(Context context, Uri sourceUri) {
        return importFullBackup(context, sourceUri);
    }

    /**
     * Imports either a portable .zip backup (with recipe_photos/ and optional recipe_videos/) or a plain .json backup.
     */
    public static BackupBundle importFullBackup(Context context, Uri sourceUri) {
        try (InputStream rawStream = context.getContentResolver().openInputStream(sourceUri)) {
            if (rawStream == null) return new BackupBundle();
            BufferedInputStream bis = new BufferedInputStream(rawStream);
            bis.mark(4);
            byte[] magic = new byte[2];
            int n = bis.read(magic);
            bis.reset();

            if (n == 2 && magic[0] == 'P' && magic[1] == 'K') {
                File targetPhotosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
                File targetVideosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS);
                return readBackupZipFromStream(bis, targetPhotosDir, targetVideosDir);
            }

            return parseBackupBundleFromJsonString(readPlainJsonBounded(bis));
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new BackupBundle();
    }

    public static BackupBundle readBackupZipFromStream(InputStream inputStream, File targetPhotosDir) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, null);
    }

    public static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir
    ) {
        return readBackupZipFromStream(inputStream, targetPhotosDir, targetVideosDir,
                MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES, MAX_ZIP_COMPRESSION_RATIO);
    }

    // Package-private so tests can exercise the whole-archive limits
    // without building a 512 MB fixture.
    static BackupBundle readBackupZipFromStream(
            InputStream inputStream,
            File targetPhotosDir,
            File targetVideosDir,
            long maxTotalUncompressedBytes,
            int maxCompressionRatio
    ) {
        if (inputStream == null) return new BackupBundle();
        String jsonContent = null;
        Map<String, String> restoredPhotoUris = new HashMap<>();
        Map<String, String> restoredVideoUris = new HashMap<>();
        List<File> extractedFiles = new ArrayList<>();

        CountingInputStream compressedCounter = new CountingInputStream(inputStream);
        try (ZipInputStream zis = new ZipInputStream(compressedCounter)) {
            // Every entry's bytes are consumed through this stream, so the
            // total-size and compression-ratio guards see the whole
            // archive, including entries that are skipped or rejected.
            InputStream entryStream = new BoundedEntryInputStream(
                    zis, compressedCounter, maxTotalUncompressedBytes, maxCompressionRatio);
            String canonicalPhotosRoot = prepareCanonicalMediaRoot(targetPhotosDir);
            String canonicalVideosRoot = prepareCanonicalMediaRoot(targetVideosDir);

            ZipEntry entry;
            int entryCount = 0;
            while (true) {
                try {
                    entry = zis.getNextEntry();
                } catch (ZipException e) {
                    // For apps targeting Android 14+ (this app targets SDK 37),
                    // ZipInputStream.getNextEntry() itself throws ZipException
                    // for entry names containing ".." or starting with "/",
                    // and the stream cannot be advanced past that entry.
                    // Reject the whole backup rather than restoring from an
                    // archive that contains a path traversal entry.
                    deleteExtractedFiles(extractedFiles);
                    return new BackupBundle();
                }
                if (entry == null) {
                    break;
                }
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("ZIP backup exceeds maximum entry limit");
                }
                String entryName = entry.getName() != null ? entry.getName().replace('\\', '/') : "";
                if (isTraversalOrAbsoluteEntryName(entryName)) {
                    // On older Android versions (e.g. API 26) the zip
                    // reader does not throw for such names, and the entry
                    // would otherwise merely be skipped while the rest of
                    // the backup restored. Reject the whole backup, as on
                    // Android 14+, rather than restoring from an archive
                    // that contains a path traversal or absolute entry.
                    deleteExtractedFiles(extractedFiles);
                    return new BackupBundle();
                }
                if (!entry.isDirectory()) {
                    if (ZIP_BACKUP_JSON_ENTRY.equals(entryName)) {
                        jsonContent = readUtf8Bounded(entryStream);
                    } else if (entryName.startsWith(ZIP_PHOTOS_DIR_PREFIX) && canonicalPhotosRoot != null) {
                        extractBoundedMediaEntry(entryStream, entryName, ZIP_PHOTOS_DIR_PREFIX,
                                targetPhotosDir, canonicalPhotosRoot, MAX_ZIP_PHOTO_BYTES,
                                restoredPhotoUris, extractedFiles);
                    } else if (entryName.startsWith(ZIP_VIDEOS_DIR_PREFIX) && canonicalVideosRoot != null) {
                        extractBoundedMediaEntry(entryStream, entryName, ZIP_VIDEOS_DIR_PREFIX,
                                targetVideosDir, canonicalVideosRoot, MAX_ZIP_VIDEO_BYTES,
                                restoredVideoUris, extractedFiles);
                    }
                }
                // Drain whatever was not consumed above (unknown or
                // rejected entries, and the tail of an entry that hit its
                // per-entry cap) through the bounded stream instead of
                // letting closeEntry() decompress it uncounted.
                drainEntry(entryStream);
                zis.closeEntry();
            }

            if (jsonContent == null || jsonContent.trim().isEmpty()) {
                deleteExtractedFiles(extractedFiles);
                return new BackupBundle();
            }

            BackupBundle bundle = parseBackupBundleFromJsonString(jsonContent);
            for (RecipeEntity recipe : bundle.recipes) {
                String thumb = recipe.getThumbnailUrl();
                if (thumb != null) {
                    String restoredUri = restoredPhotoUris.get(thumb.replace('\\', '/'));
                    if (restoredUri != null) {
                        recipe.setThumbnailUrl(restoredUri);
                    }
                }
                String videoPath = recipe.getVideoPath();
                if (videoPath != null) {
                    String restoredVideoUri = restoredVideoUris.get(videoPath.replace('\\', '/'));
                    if (restoredVideoUri != null) {
                        recipe.setVideoPath(restoredVideoUri);
                        recipe.setVideoSource(LinkParserUtil.SOURCE_LOCAL);
                    }
                }
            }
            return bundle;
        } catch (Exception e) {
            // A rejected backup (entry/size/ratio limit, corrupt archive)
            // must not leave partially extracted media behind.
            deleteExtractedFiles(extractedFiles);
            e.printStackTrace();
            return new BackupBundle();
        }
    }

    private static void deleteExtractedFiles(List<File> extractedFiles) {
        for (File file : extractedFiles) {
            if (file != null && file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
        extractedFiles.clear();
    }

    private static void drainEntry(InputStream entryStream) throws IOException {
        byte[] buffer = new byte[16 * 1024];
        while (entryStream.read(buffer) != -1) {
            // Discard; the bounded stream enforces the archive limits.
        }
    }

    /** Counts compressed bytes pulled from the underlying archive stream. */
    private static class CountingInputStream extends FilterInputStream {
        private long count;

        CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) count++;
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) count += read;
            return read;
        }
    }

    /**
     * Counts uncompressed bytes across all entries of one archive and
     * rejects the archive once it exceeds the total-size cap or expands
     * at more than the allowed ratio to the compressed bytes read so far.
     * The compressed count may run ahead of the current entry (the zip
     * reader buffers), which only makes the ratio check more lenient.
     */
    private static class BoundedEntryInputStream extends FilterInputStream {
        private final CountingInputStream compressedCounter;
        private final long maxTotalUncompressedBytes;
        private final int maxCompressionRatio;
        private long totalUncompressedBytes;

        BoundedEntryInputStream(ZipInputStream in, CountingInputStream compressedCounter,
                                long maxTotalUncompressedBytes, int maxCompressionRatio) {
            super(in);
            this.compressedCounter = compressedCounter;
            this.maxTotalUncompressedBytes = maxTotalUncompressedBytes;
            this.maxCompressionRatio = maxCompressionRatio;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) accountFor(1);
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) accountFor(read);
            return read;
        }

        private void accountFor(int read) throws IOException {
            totalUncompressedBytes += read;
            if (totalUncompressedBytes > maxTotalUncompressedBytes) {
                throw new IOException("ZIP backup exceeds maximum total uncompressed size");
            }
            if (totalUncompressedBytes > ZIP_RATIO_GUARD_MIN_UNCOMPRESSED_BYTES
                    && totalUncompressedBytes
                            > (long) maxCompressionRatio * Math.max(1L, compressedCounter.count)) {
                throw new IOException("ZIP backup exceeds maximum compression ratio");
            }
        }
    }

    // Plain (non-zip) JSON backups get the same size cap as the zip
    // backup.json entry instead of being read into memory unbounded.
    static String readPlainJsonBounded(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        char[] buffer = new char[8192];
        long totalChars = 0L;
        int read;
        while ((read = reader.read(buffer)) != -1) {
            totalChars += read;
            if (totalChars > MAX_ZIP_JSON_BYTES) {
                throw new IOException("JSON backup exceeds maximum allowed size");
            }
            sb.append(buffer, 0, read);
        }
        return sb.toString();
    }

    private static String prepareCanonicalMediaRoot(File dir) throws IOException {
        if (dir == null) return null;
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir.getCanonicalPath() + File.separator;
    }

    private static void extractBoundedMediaEntry(
            InputStream entryStream,
            String entryName,
            String prefix,
            File targetDir,
            String canonicalRoot,
            long maxBytes,
            Map<String, String> outUris,
            List<File> extractedFiles
    ) throws IOException {
        String relativeName = entryName.substring(prefix.length());
        if (!isSafeSingleFilename(relativeName)) return;
        String uniqueName = "restored_" + System.currentTimeMillis() + "_" + relativeName;
        File outFile = new File(targetDir, uniqueName);
        if (outFile.getCanonicalPath().startsWith(canonicalRoot)) {
            // Track before writing so a partially written file is also
            // removed if the archive is rejected partway through.
            extractedFiles.add(outFile);
            if (writeStreamBounded(entryStream, outFile, maxBytes)) {
                outUris.put(entryName, toFileUriString(outFile));
            }
        }
    }

    /**
     * Whether a normalized ('\' already converted to '/') zip entry name
     * is absolute or contains a ".." path segment. Such entries reject
     * the whole backup (see readBackupZipFromStream) on every API level.
     * A ".." that is only part of a longer file name, and nested paths
     * such as recipe_photos/sub/photo.jpg, are not traversal and keep
     * their existing handling (skipped via isSafeSingleFilename).
     */
    static boolean isTraversalOrAbsoluteEntryName(String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        if (entryName.startsWith("/")) return true;
        // Windows absolute path, e.g. C:/evil after backslash normalization.
        if (entryName.length() >= 3
                && Character.isLetter(entryName.charAt(0))
                && entryName.charAt(1) == ':'
                && entryName.charAt(2) == '/') {
            return true;
        }
        for (String segment : entryName.split("/")) {
            if ("..".equals(segment)) return true;
        }
        return false;
    }

    static boolean isSafeSingleFilename(String name) {
        return name != null
                && !name.isEmpty()
                && !name.contains("/")
                && !name.contains("\\")
                && !name.contains("..")
                && !".".equals(name);
    }

    private static String readUtf8Bounded(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0L;
        int read;
        while ((read = in.read(buf)) != -1) {
            total += read;
            if (total > MAX_ZIP_JSON_BYTES) {
                throw new IOException("ZIP JSON entry exceeds maximum allowed size");
            }
            out.write(buf, 0, read);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static boolean writeStreamBounded(InputStream in, File destFile, long maxBytes) throws IOException {
        long total = 0L;
        boolean exceeded = false;
        try (FileOutputStream fos = new FileOutputStream(destFile)) {
            byte[] buf = new byte[16 * 1024];
            int read;
            while ((read = in.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    exceeded = true;
                    break;
                }
                fos.write(buf, 0, read);
            }
            fos.flush();
        }
        if (exceeded || total == 0L) {
            if (destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return false;
        }
        return true;
    }

    private static String toFileUriString(File file) {
        String abs = file.getAbsolutePath().replace('\\', '/');
        if (abs.startsWith("/")) {
            return "file://" + abs;
        }
        return "file:///" + abs;
    }

    public static String serializeRecipesToJsonString(List<RecipeEntity> recipes) throws JSONException {
        BackupBundle bundle = new BackupBundle();
        if (recipes != null) bundle.recipes.addAll(recipes);
        return serializeBackupBundleToJsonString(bundle);
    }

    public static String serializeBackupBundleToJsonString(BackupBundle bundle) throws JSONException {
        return serializeBackupBundleToJsonString(bundle, null, null);
    }

    private static String serializeBackupBundleToJsonString(
            BackupBundle bundle,
            Map<Integer, String> thumbnailOverrides,
            Map<Integer, String> videoPathOverrides
    ) throws JSONException {
        JSONArray recipesArray = new JSONArray();
        if (bundle != null) {
            for (int i = 0; i < bundle.recipes.size(); i++) {
                RecipeEntity recipe = bundle.recipes.get(i);
                JSONObject obj = new JSONObject();
                obj.put("name", nonNull(recipe.getName()));
                obj.put("chef", nonNull(recipe.getChef()));
                obj.put("category", nonNull(recipe.getCategory()));
                obj.put("secretTip", nonNull(recipe.getSecretTip()));
                obj.put("occasion", nonNull(recipe.getOccasion()));
                obj.put("cookingNotes", nonNull(recipe.getCookingNotes()));
                obj.put("ingredients", nonNull(recipe.getIngredients()));
                obj.put("instructions", nonNull(recipe.getInstructions()));
                obj.put("calories", nonNull(recipe.getCalories()));
                obj.put("protein", nonNull(recipe.getProtein()));
                obj.put("carbs", nonNull(recipe.getCarbs()));
                obj.put("fats", nonNull(recipe.getFats()));
                obj.put("prepTimeMinutes", recipe.getPrepTimeMinutes());
                obj.put("cookTimeMinutes", recipe.getCookTimeMinutes());
                obj.put("difficulty", nonNull(recipe.getDifficulty()));
                obj.put("servings", recipe.getServings());
                obj.put("isFavorite", recipe.isFavorite());
                String videoPath = (videoPathOverrides != null && videoPathOverrides.containsKey(i))
                        ? videoPathOverrides.get(i)
                        : recipe.getVideoPath();
                obj.put("videoPath", nonNull(videoPath));
                obj.put("videoSource", nonNull(recipe.getVideoSource()));
                String thumb = (thumbnailOverrides != null && thumbnailOverrides.containsKey(i))
                        ? thumbnailOverrides.get(i)
                        : recipe.getThumbnailUrl();
                obj.put("thumbnailUrl", nonNull(thumb));
                obj.put("videoPlaybackPosition", recipe.getVideoPlaybackPosition());
                JSONArray labelArray = new JSONArray();
                for (String labelName : RecipeLabelUtil.normalizeNames(recipe.getLabelNames())) {
                    labelArray.put(labelName);
                }
                obj.put("labels", labelArray);
                recipesArray.put(obj);
            }
        }

        JSONArray mealPlansArray = new JSONArray();
        if (bundle != null) {
            for (MealPlanEntity plan : bundle.mealPlans) {
                JSONObject obj = new JSONObject();
                obj.put("dayOfWeek", nonNull(plan.getDayOfWeek()));
                obj.put("mealType", nonNull(plan.getMealType()));
                obj.put("recipeId", plan.getRecipeId());
                obj.put("recipeName", nonNull(plan.getRecipeName()));
                mealPlansArray.put(obj);
            }
        }

        JSONArray groceryArray = new JSONArray();
        if (bundle != null) {
            for (GroceryItemEntity item : bundle.groceryItems) {
                JSONObject obj = new JSONObject();
                obj.put("name", nonNull(item.getName()));
                obj.put("source", nonNull(item.getSource()));
                obj.put("isPurchased", item.isPurchased());
                groceryArray.put(obj);
            }
        }

        JSONArray pantryArray = new JSONArray();
        if (bundle != null) {
            for (PantryItemEntity item : bundle.pantryItems) {
                JSONObject obj = new JSONObject();
                obj.put("name", nonNull(item.getName()));
                obj.put("quantity", nonNull(item.getQuantity()));
                obj.put("isAvailable", item.isAvailable());
                if (item.getExpiryDateMillis() != null) {
                    obj.put("expiryDateMillis", item.getExpiryDateMillis());
                }
                pantryArray.put(obj);
            }
        }

        JSONObject root = new JSONObject();
        root.put("version", BACKUP_VERSION);
        root.put("appName", "饭总裁");
        root.put("recipes", recipesArray);
        root.put("mealPlans", mealPlansArray);
        root.put("groceryItems", groceryArray);
        root.put("pantryItems", pantryArray);
        JSONArray labelsArray = new JSONArray();
        java.util.LinkedHashSet<String> allLabelNames = new java.util.LinkedHashSet<>();
        if (bundle != null) {
            for (RecipeLabelEntity label : bundle.labels) {
                String n = RecipeLabelUtil.normalizeName(label != null ? label.getName() : null);
                if (!n.isEmpty()) allLabelNames.add(n);
            }
            for (RecipeEntity recipe : bundle.recipes) {
                allLabelNames.addAll(RecipeLabelUtil.normalizeNames(recipe.getLabelNames()));
            }
        }
        for (String n : allLabelNames) labelsArray.put(n);
        root.put("labels", labelsArray);
        return root.toString(2);
    }

    public static List<RecipeEntity> parseRecipesFromJsonString(String rawJson) throws JSONException {
        return parseBackupBundleFromJsonString(rawJson).recipes;
    }

    public static BackupBundle parseBackupBundleFromJsonString(String rawJson) throws JSONException {
        BackupBundle bundle = new BackupBundle();
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return bundle;
        }

        String trimmed = rawJson.trim();
        JSONArray recipesArray;
        JSONObject root = null;
        if (trimmed.startsWith("[")) {
            recipesArray = new JSONArray(trimmed);
        } else {
            root = new JSONObject(trimmed);
            recipesArray = root.optJSONArray("recipes");
            if (recipesArray == null) {
                recipesArray = new JSONArray();
            }
        }

        for (int i = 0; i < recipesArray.length(); i++) {
            JSONObject obj = recipesArray.getJSONObject(i);
            String name = obj.optString("name", "").trim();
            String chef = obj.optString("chef", "").trim();
            if (chef.isEmpty()) {
                chef = obj.optString("chefName", "").trim();
            }
            String category = obj.optString("category", "Main Course").trim();
            if (category.isEmpty()) {
                category = "Main Course";
            }

            if (!name.isEmpty() && !chef.isEmpty()) {
                String rawVideoPath = obj.optString("videoPath", "");
                String canonicalVideoPath = LinkParserUtil.normalizeWebUrl(rawVideoPath);
                // Store the canonical form; keep the original if it is not a recognised
                // web link so a restore never silently drops a saved path.
                RecipeEntity recipe = new RecipeEntity(name, chef, category,
                        canonicalVideoPath.isEmpty() ? rawVideoPath : canonicalVideoPath);
                recipe.setSecretTip(obj.optString("secretTip", ""));
                recipe.setOccasion(obj.optString("occasion", ""));
                recipe.setCookingNotes(obj.optString("cookingNotes", ""));
                recipe.setIngredients(obj.optString("ingredients", ""));
                recipe.setInstructions(obj.optString("instructions", ""));
                recipe.setCalories(obj.optString("calories", ""));
                recipe.setProtein(obj.optString("protein", ""));
                recipe.setCarbs(obj.optString("carbs", ""));
                recipe.setFats(obj.optString("fats", ""));
                recipe.setPrepTimeMinutes(obj.optInt("prepTimeMinutes", 0));
                recipe.setCookTimeMinutes(obj.optInt("cookTimeMinutes", 0));
                recipe.setDifficulty(obj.optString("difficulty", ""));
                recipe.setServings(obj.optInt("servings", RecipeScalerUtil.DEFAULT_BASE_SERVINGS));
                recipe.setFavorite(obj.optBoolean("isFavorite", false));
                String source = obj.optString("videoSource", "");
                recipe.setVideoSource(source.isEmpty() ? LinkParserUtil.detectSource(recipe.getVideoPath()) : source);
                recipe.setThumbnailUrl(obj.optString("thumbnailUrl", ""));
                recipe.setVideoPlaybackPosition(obj.optLong("videoPlaybackPosition", 0L));
                recipe.setLabelNames(parseLabelNames(obj.optJSONArray("labels")));
                bundle.recipes.add(recipe);
            }
        }

        if (root != null) {
            JSONArray mealPlansArray = root.optJSONArray("mealPlans");
            if (mealPlansArray != null) {
                for (int i = 0; i < mealPlansArray.length(); i++) {
                    JSONObject obj = mealPlansArray.getJSONObject(i);
                    String day = obj.optString("dayOfWeek", "").trim();
                    String mealType = obj.optString("mealType", "").trim();
                    String recipeName = obj.optString("recipeName", "").trim();
                    int recipeId = obj.optInt("recipeId", 0);
                    if (!day.isEmpty() && !mealType.isEmpty() && !recipeName.isEmpty()) {
                        bundle.mealPlans.add(new MealPlanEntity(day, mealType, recipeId, recipeName));
                    }
                }
            }

            JSONArray groceryArray = root.optJSONArray("groceryItems");
            if (groceryArray != null) {
                for (int i = 0; i < groceryArray.length(); i++) {
                    JSONObject obj = groceryArray.getJSONObject(i);
                    String name = obj.optString("name", "").trim();
                    String source = obj.optString("source", "").trim();
                    if (!name.isEmpty()) {
                        GroceryItemEntity item = new GroceryItemEntity(name, source);
                        item.setPurchased(obj.optBoolean("isPurchased", false));
                        bundle.groceryItems.add(item);
                    }
                }
            }

            for (String labelName : parseLabelNames(root.optJSONArray("labels"))) {
                bundle.labels.add(new RecipeLabelEntity(labelName));
            }

            JSONArray pantryArray = root.optJSONArray("pantryItems");
            if (pantryArray != null) {
                for (int i = 0; i < pantryArray.length(); i++) {
                    JSONObject obj = pantryArray.getJSONObject(i);
                    String name = obj.optString("name", "").trim();
                    String quantity = obj.optString("quantity", "In Stock").trim();
                    if (!name.isEmpty()) {
                        PantryItemEntity item = new PantryItemEntity(name, quantity);
                        item.setAvailable(obj.optBoolean("isAvailable", true));
                        long expiryDateMillis = obj.optLong("expiryDateMillis", 0L);
                        if (expiryDateMillis > 0L) {
                            item.setExpiryDateMillis(expiryDateMillis);
                        }
                        bundle.pantryItems.add(item);
                    }
                }
            }
        }

        return bundle;
    }

    /** Accepts label entries as plain strings or {"name": "..."} objects; old backups have none. */
    static List<String> parseLabelNames(JSONArray array) {
        List<String> names = new ArrayList<>();
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                if (item instanceof JSONObject) {
                    names.add(((JSONObject) item).optString("name", ""));
                } else if (item != null) {
                    names.add(String.valueOf(item));
                }
            }
        }
        return RecipeLabelUtil.normalizeNames(names);
    }

    public static List<RecipeEntity> deduplicateNewRecipes(List<RecipeEntity> existing, List<RecipeEntity> incoming) {
        Set<String> seenKeys = new HashSet<>();
        if (existing != null) {
            for (RecipeEntity r : existing) {
                seenKeys.add(recipeDedupKey(r));
            }
        }
        List<RecipeEntity> unique = new ArrayList<>();
        if (incoming != null) {
            for (RecipeEntity r : incoming) {
                String key = recipeDedupKey(r);
                if (seenKeys.add(key)) {
                    unique.add(r);
                }
            }
        }
        return unique;
    }

    static String recipeDedupKeyForRestore(RecipeEntity r) { return recipeDedupKey(r); }

    private static String recipeDedupKey(RecipeEntity r) {
        String name = r.getName() != null ? r.getName().trim().toLowerCase(Locale.ROOT) : "";
        String chef = r.getChef() != null ? r.getChef().trim().toLowerCase(Locale.ROOT) : "";
        return name + "|" + chef;
    }

    private static String nonNull(String value) {
        return value != null ? value : "";
    }
}
