// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.example.annapurna.databinding.ActivityAiRecipeBinding;

/**
 * UI for describing a recipe in natural language and importing the generated
 * app-format recipe through the AI agent tool pipeline.
 */
public class AiRecipeActivity extends BaseActivity {

    private ActivityAiRecipeBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAiRecipeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AiAgentConfig config = AiAgentConfig.load(this);
        binding.etAiBaseUrl.setText(config.getBaseUrl());
        binding.etAiApiKey.setText(config.getApiKey());
        binding.etAiModel.setText(config.getModel());

        binding.btnAiBack.setOnClickListener(v -> finish());
        binding.btnAiGenerate.setOnClickListener(v -> generateRecipe());
        binding.chipGroupAiPresets.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int checkedId = checkedIds.get(0);
            if (checkedId == R.id.chipAiPresetDeepSeek) {
                applyAiPreset("https://api.deepseek.com/v1", "deepseek-chat");
            } else if (checkedId == R.id.chipAiPresetQwen) {
                applyAiPreset("https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus");
            } else if (checkedId == R.id.chipAiPresetKimi) {
                applyAiPreset("https://api.moonshot.cn/v1", "moonshot-v1-8k");
            } else if (checkedId == R.id.chipAiPresetGlm) {
                applyAiPreset("https://open.bigmodel.cn/api/paas/v4", "glm-4-flash");
            } else if (checkedId == R.id.chipAiPresetSiliconFlow) {
                applyAiPreset("https://api.siliconflow.cn/v1", "deepseek-ai/DeepSeek-V3");
            }
        });
    }

    private void applyAiPreset(String baseUrl, String model) {
        binding.etAiBaseUrl.setText(baseUrl);
        binding.etAiModel.setText(model);
    }

    private void generateRecipe() {
        String baseUrl = textOf(binding.etAiBaseUrl.getText());
        String apiKey = textOf(binding.etAiApiKey.getText());
        String model = textOf(binding.etAiModel.getText());
        String description = textOf(binding.etAiDescription.getText());
        AiAgentConfig config = new AiAgentConfig(baseUrl, apiKey, model);
        AiAgentConfig.save(this, baseUrl, apiKey, model);

        if (!config.isConfigured()) {
            Toast.makeText(this, R.string.ai_error_not_configured, Toast.LENGTH_SHORT).show();
            return;
        }
        if (description.isEmpty()) {
            Toast.makeText(this, R.string.ai_error_empty_description, Toast.LENGTH_SHORT).show();
            return;
        }

        binding.btnAiGenerate.setEnabled(false);
        binding.pbAiLoading.setVisibility(View.VISIBLE);
        binding.tvAiResult.setText(R.string.ai_status_working);

        AiAgentClient.run(this, config, description, new AiAgentClient.Callback() {
            @Override
            public void onSuccess(AiAgentClient.Result result) {
                binding.btnAiGenerate.setEnabled(true);
                binding.pbAiLoading.setVisibility(View.GONE);
                if (result.importedCount > 0) {
                    binding.tvAiResult.setText(getString(R.string.ai_result_summary,
                            result.importedCount, result.message));
                } else {
                    binding.tvAiResult.setText(result.message);
                }
            }

            @Override
            public void onError(String message) {
                binding.btnAiGenerate.setEnabled(true);
                binding.pbAiLoading.setVisibility(View.GONE);
                binding.tvAiResult.setText(message);
                Toast.makeText(AiRecipeActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static String textOf(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
