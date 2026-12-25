// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses the AI-friendly pantry bulk-import payload.
 *
 * <p>Documented format (only {@code name} is required):
 * <pre>
 * {"items":[
 *   {"name":"鸡蛋","quantity":"12 个","expiryDate":"2027-01-20","available":true},
 *   {"name":"生抽"}
 * ]}
 * </pre>
 * A top-level array ({@code [{...},{...}]}) or a single object with a
 * {@code name} field are accepted too. Quantity defaults to "In Stock" when
 * omitted; {@code expiryDate} accepts {@code YYYY-MM-DD} (also {@code /} or
 * {@code .} separators) or epoch millis in {@code expiryDateMillis}.
 * Markdown code fences and surrounding prose from an AI reply are ignored.
 */
public final class PantryImportParser {

    public static final int MAX_ITEMS = 500;

    public static final class Result {
        public final List<PantryItemEntity> items = new ArrayList<>();
        /** Entries dropped because they had no name, were duplicates, or were beyond the item cap. */
        public int skipped;
    }

    private PantryImportParser() {
    }

    public static Result parse(String raw) throws JSONException {
        Result result = new Result();
        String json = extractJson(raw);
        if (json.isEmpty()) {
            throw new JSONException("no JSON found");
        }

        JSONArray array;
        if (json.charAt(0) == '[') {
            array = new JSONArray(json);
        } else {
            JSONObject root = new JSONObject(json);
            JSONArray items = root.optJSONArray("items");
            if (items == null) items = root.optJSONArray("pantryItems");
            if (items == null) {
                if (root.has("name")) {
                    items = new JSONArray();
                    items.put(root);
                } else {
                    throw new JSONException("missing items array");
                }
            }
            array = items;
        }

        Set<String> seenNames = new HashSet<>();
        for (int i = 0; i < array.length(); i++) {
            if (result.items.size() >= MAX_ITEMS) {
                result.skipped++;
                continue;
            }
            JSONObject entry = array.optJSONObject(i);
            if (entry == null) {
                result.skipped++;
                continue;
            }
            String name = optText(entry, "name");
            if (name.isEmpty()) {
                result.skipped++;
                continue;
            }
            if (!seenNames.add(name.toLowerCase(Locale.ROOT))) {
                result.skipped++;
                continue;
            }

            PantryItemEntity item = new PantryItemEntity();
            item.setName(name);
            String quantity = optText(entry, "quantity");
            if (quantity.isEmpty()) quantity = optText(entry, "qty");
            item.setQuantity(quantity.isEmpty() ? GroceryGroupingHelper.PANTRY_IN_STOCK : quantity);
            item.setExpiryDateMillis(parseExpiry(entry));
            boolean available = true;
            if (entry.has("available") && !entry.isNull("available")) {
                available = entry.optBoolean("available", true);
            } else if (entry.has("inStock") && !entry.isNull("inStock")) {
                available = entry.optBoolean("inStock", true);
            }
            item.setAvailable(available);
            result.items.add(item);
        }
        return result;
    }

    /** Extracts the first JSON object/array from an AI reply, tolerating prose and ``` fences. */
    static String extractJson(String raw) {
        if (raw == null) return "";
        String text = raw.replace("\uFEFF", "").trim();
        if (text.isEmpty()) return "";
        int fence = text.indexOf("```");
        if (fence >= 0) {
            int lineStart = text.indexOf('\n', fence);
            if (lineStart >= 0) {
                int lineEnd = text.indexOf("```", lineStart + 1);
                if (lineEnd > lineStart) {
                    String fenced = text.substring(lineStart + 1, lineEnd).trim();
                    if (!fenced.isEmpty()) text = fenced;
                }
            }
        }
        int objStart = text.indexOf('{');
        int arrStart = text.indexOf('[');
        int start;
        if (objStart >= 0 && arrStart >= 0) start = Math.min(objStart, arrStart);
        else if (objStart >= 0) start = objStart;
        else start = arrStart;
        if (start < 0) return "";
        char open = text.charAt(start);
        char close = open == '{' ? '}' : ']';
        int end = text.lastIndexOf(close);
        if (end <= start) return "";
        return text.substring(start, end + 1).trim();
    }

    private static String optText(JSONObject object, String key) {
        Object value = object.opt(key);
        if (value == null || value == JSONObject.NULL) return "";
        return String.valueOf(value).trim();
    }

    private static Long parseExpiry(JSONObject entry) {
        Object value = entry.opt("expiryDate");
        if (value == null || value == JSONObject.NULL) value = entry.opt("expiry_date");
        if (value == null || value == JSONObject.NULL) value = entry.opt("expiryDateMillis");
        if (value == null || value == JSONObject.NULL) return null;
        if (value instanceof Number) {
            long millis = ((Number) value).longValue();
            return millis > 0L ? millis : null;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) return null;
        String[] patterns = {"yyyy-MM-dd", "yyyy/MM/dd", "yyyy.MM.dd", "yyyy年MM月dd日"};
        for (String pattern : patterns) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                format.setLenient(false);
                Date parsed = format.parse(text);
                if (parsed != null) {
                    Calendar calendar = Calendar.getInstance();
                    calendar.setTime(parsed);
                    calendar.set(Calendar.HOUR_OF_DAY, 0);
                    calendar.set(Calendar.MINUTE, 0);
                    calendar.set(Calendar.SECOND, 0);
                    calendar.set(Calendar.MILLISECOND, 0);
                    return calendar.getTimeInMillis();
                }
            } catch (ParseException ignored) {
                // try next pattern
            }
        }
        return null;
    }
}