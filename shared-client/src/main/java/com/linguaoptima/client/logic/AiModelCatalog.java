/**
 * @file AiModelCatalog.java
 * @brief Shared AI provider catalog with curated defaults and live Cloudflare Edge proxy synchronization.
 */
package com.linguaoptima.client.logic;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.net.HttpTransport;
import com.linguaoptima.client.net.HttpTransport.HttpResponseData;
import com.linguaoptima.client.net.JsonCodec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * @brief Catalog of AI models per provider synchronized with https://ai-proxy.mybsu.online/models.
 */
public final class AiModelCatalog {
    /** @brief Cloudflare Edge live model scraping endpoint. */
    public static final String PROXY_MODELS_ENDPOINT = "https://ai-proxy.mybsu.online/models";

    private AiModelCatalog() {
    }

    /** @brief Selectable model metadata record. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ModelOption {
        public String id;
        public String label;
        public String badge;

        /** @brief Default constructor for Jackson. */
        public ModelOption() {
        }

        /**
         * @brief Constructs an immutable-style ModelOption record.
         * @param id Provider model API identifier.
         * @param label Display label.
         * @param badge Capability badge.
         */
        public ModelOption(String id, String label, String badge) {
            this.id = id;
            this.label = label;
            this.badge = badge;
        }

        @Override
        public String toString() {
            return label != null ? label : id;
        }
    }

    /** @brief Response shape returned by /models/{provider}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LiveCatalogResponse {
        public String provider;
        public String defaultModel;
        public List<ModelOption> models = new ArrayList<>();
    }

    private static final Map<AIProvider, List<ModelOption>> CURATED = buildCurated();

    private static Map<AIProvider, List<ModelOption>> buildCurated() {
        EnumMap<AIProvider, List<ModelOption>> map = new EnumMap<>(AIProvider.class);
        map.put(AIProvider.OPENROUTER, List.of(
            new ModelOption("nvidia/nemotron-3.5-lightning:free", "Nvidia Nemotron 3.5 Lightning (Free)", "Platform Default"),
            new ModelOption("google/gemma-4-26b-a4b-it:free", "Google Gemma 4 26B A4B (Free)", "Fast MoE"),
            new ModelOption("google/gemma-4-31b-it:free", "Google Gemma 4 31B (Free)", "Open Weights"),
            new ModelOption("openrouter/free", "OpenRouter Free Auto-Router", "Auto Fallback"),
            new ModelOption("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (Free)", "Free Tier")
        ));
        map.put(AIProvider.GROQ, List.of(
            new ModelOption("qwen/qwen3.8-27b", "Qwen 3.8 27B (Groq LPU)", "Default"),
            new ModelOption("openai/gpt-oss-120b", "OpenAI GPT-OSS 120B (Groq)", "Flagship"),
            new ModelOption("llama-3.3-70b-versatile", "Llama 3.3 70B Versatile", "Stable")
        ));
        map.put(AIProvider.GEMINI, List.of(
            new ModelOption("gemini-3.5-flash", "Gemini 3.5 Flash", "Default"),
            new ModelOption("gemini-flash-latest", "Gemini Flash Latest", "Evergreen"),
            new ModelOption("gemini-2.5-flash", "Gemini 2.5 Flash", "Stable")
        ));
        map.put(AIProvider.OPENAI, List.of(
            new ModelOption("gpt-6.1-sol", "GPT-6.1 Sol", "Balanced"),
            new ModelOption("gpt-6-luna", "GPT-6 Luna", "Fast"),
            new ModelOption("o4-mini", "o4-mini", "Reasoning")
        ));
        map.put(AIProvider.ANTHROPIC, List.of(
            new ModelOption("claude-sonnet-5-5", "Claude Sonnet 5.5", "Balanced"),
            new ModelOption("claude-haiku-5-5", "Claude Haiku 5.5", "Fast")
        ));
        map.put(AIProvider.DEEPSEEK, List.of(
            new ModelOption("deepseek-flash", "DeepSeek V4.1 Flash", "Flagship"),
            new ModelOption("deepseek-chat", "DeepSeek Chat", "Compatible"),
            new ModelOption("deepseek-reasoner", "DeepSeek Reasoner", "Reasoning")
        ));
        map.put(AIProvider.QWEN, List.of(
            new ModelOption("qwen3.8-max", "Qwen 3.8 Max", "Flagship"),
            new ModelOption("qwen3.8-flash", "Qwen 3.8 Flash", "Fast")
        ));
        map.put(AIProvider.KIMI, List.of(
            new ModelOption("kimi-k3", "Kimi K3", "Flagship"),
            new ModelOption("kimi-k2.7-code-highspeed", "Kimi K2.7 Highspeed", "Fast")
        ));
        map.put(AIProvider.ZAI, List.of(
            new ModelOption("glm-5", "GLM-5 Flagship", "Latest"),
            new ModelOption("glm-5.3-flash", "GLM-5.3 Flash", "Fast")
        ));
        return Collections.unmodifiableMap(map);
    }

    /**
     * @brief Returns curated offline fallback models for a provider.
     * @param provider Target AIProvider.
     * @return Immutable list of curated ModelOption entries.
     */
    public static List<ModelOption> curatedModels(AIProvider provider) {
        if (provider == null) {
            return CURATED.get(AIProvider.OPENROUTER);
        }
        return CURATED.getOrDefault(provider, Collections.emptyList());
    }

    /**
     * @brief Queries the Cloudflare Edge proxy for live models and merges with curated defaults cleanly.
     * @param transport HTTP transport implementation.
     * @param provider Target AIProvider.
     * @return Populated list of models (falling back cleanly to curated models on network failure).
     */
    public static List<ModelOption> fetchLiveModels(HttpTransport transport, AIProvider provider) {
        AIProvider resolved = provider != null ? provider : AIProvider.OPENROUTER;
        List<ModelOption> base = curatedModels(resolved);
        if (transport == null) {
            return base;
        }
        try {
            HttpResponseData res = transport.execute(
                "GET",
                PROXY_MODELS_ENDPOINT + "/" + resolved.name().toLowerCase(),
                Collections.emptyMap(),
                null,
                null
            );
            if (res.statusCode >= 200 && res.statusCode < 300) {
                LiveCatalogResponse live = JsonCodec.fromJson(res.bodyText(), LiveCatalogResponse.class);
                if (live != null && live.models != null && !live.models.isEmpty()) {
                    return Collections.unmodifiableList(live.models);
                }
            }
        } catch (Exception ignored) {
            // Gracefully return curated catalog when proxy is unreachable offline
        }
        return base;
    }
}
