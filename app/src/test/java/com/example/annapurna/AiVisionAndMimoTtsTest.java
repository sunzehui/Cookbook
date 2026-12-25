// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class AiVisionAndMimoTtsTest {

    @Test
    public void parseRecognition_readsJsonObjectsAndFencedJson() {
        String json = "```json\n[{\"name\":\"Milk\",\"quantity\":\"1 L\"},"
                + "{\"name\":\"Rice\",\"quantity\":\"2 kg\"},\"Salt\"]\n```";
        List<AiVisionClient.RecognizedItem> items = AiVisionClient.parseRecognition(json);
        assertEquals(3, items.size());
        assertEquals("Milk", items.get(0).name);
        assertEquals("1 L", items.get(0).quantity);
        assertEquals("Rice", items.get(1).name);
        assertEquals("Salt", items.get(2).name);
        assertEquals("", items.get(2).quantity);
    }

    @Test
    public void parseRecognition_fallsBackToBulletLinesAndDeduplicates() {
        List<AiVisionClient.RecognizedItem> items = AiVisionClient.parseRecognition(
                "• Eggs - 6\n2. Milk\n- eggs");
        assertEquals(2, items.size());
        assertEquals("Eggs", items.get(0).name);
        assertEquals("6", items.get(0).quantity);
        assertEquals("Milk", items.get(1).name);
    }

    @Test
    public void parseIngredientLines_splitsAndCleansRecipeIngredients() {
        List<String> lines = GroceryListFragment.parseIngredientLines(
                "• 2 cups Rice\n1 tsp Salt, 1 tbsp Oil\n  \n- 2 cups rice");
        assertEquals(Arrays.asList("2 cups Rice", "1 tsp Salt", "1 tbsp Oil"), lines);
    }

    @Test
    public void mimoTtsPayload_putsSpokenTextInAssistantMessage() throws Exception {
        JSONObject payload = MimoTtsClient.buildPayload("mimo_default", "Step 1: Boil water");
        assertEquals("mimo-v2.5-tts", payload.getString("model"));
        assertEquals("wav", payload.getJSONObject("audio").getString("format"));
        assertEquals("mimo_default", payload.getJSONObject("audio").getString("voice"));
        JSONObject assistant = payload.getJSONArray("messages").getJSONObject(1);
        assertEquals("assistant", assistant.getString("role"));
        assertEquals("Step 1: Boil water", assistant.getString("content"));
        assertTrue(payload.getJSONArray("messages").getJSONObject(0).getString("role").equals("user"));
    }
}
