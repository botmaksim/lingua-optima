/**
 * @file AIProvider.java
 * @brief Supported AI and LLM inference providers shared across Lingua Optima clients.
 */
package com.linguaoptima.client.model.enums;

/**
 * @brief Enumeration of platform and BYOK AI providers with curated default models.
 */
public enum AIProvider {
    OPENROUTER("OpenRouter (Platform Default)", "nvidia/nemotron-3.5-lightning:free"),
    GROQ("Groq LPU", "qwen/qwen3.8-27b"),
    GEMINI("Google Gemini", "gemini-3.5-flash"),
    OPENAI("OpenAI", "gpt-6.1-sol"),
    ANTHROPIC("Anthropic Claude", "claude-sonnet-5-5"),
    DEEPSEEK("DeepSeek", "deepseek-flash"),
    QWEN("Alibaba Qwen", "qwen3.8-max"),
    KIMI("Moonshot Kimi", "kimi-k3"),
    ZAI("Z.ai GLM", "glm-5");

    private final String displayName;
    private final String defaultModel;

    AIProvider(String displayName, String defaultModel) {
        this.displayName = displayName;
        this.defaultModel = defaultModel;
    }

    /**
     * @brief Returns human-readable label for UI selectors.
     * @return Provider display title.
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * @brief Returns default model identifier for this provider.
     * @return Default model slug.
     */
    public String getDefaultModel() {
        return defaultModel;
    }
}
