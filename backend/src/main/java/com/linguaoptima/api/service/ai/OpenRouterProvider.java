/**
 * @file OpenRouterProvider.java
 * @brief OpenRouter API provider integration supporting free models and BYOK user keys.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @brief OpenRouter API provider integration supporting free models (Nvidia Nemotron, Google Gemma 4, OpenRouter Free) and BYOK user keys.
 */
@Slf4j
@Component
public class OpenRouterProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default OpenRouter model identifier. */
    public static final String DEFAULT_MODEL = "nvidia/nemotron-3.5-lightning:free";

    private static final String DEFAULT_BASE_URL = "https://openrouter.ai/api/v1";
    private static final List<String> FREE_FALLBACK_MODELS = List.of(
        "google/gemma-4-26b-a4b-it:free",
        "openrouter/free"
    );

    private final String configuredDefaultModel;
    private final ThreadLocal<Boolean> omitReasoningEffort = ThreadLocal.withInitial(() -> false);

    /**
     * @brief Constructs an OpenRouterProvider with injected API key, base URL, model name, and HTTP client components.
     * @param apiKey Configured OpenRouter API key.
     * @param baseUrl Configured OpenRouter API base URL.
     * @param modelName Configured default model name.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public OpenRouterProvider(
        @Value("${app.ai.openrouter.api-key:mock-openrouter-key}") String apiKey,
        @Value("${app.ai.openrouter.base-url:https://openrouter.ai/api/v1}") String baseUrl,
        @Value("${app.ai.openrouter.model:nvidia/nemotron-3.5-lightning:free}") String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
        this.configuredDefaultModel = (modelName != null && !modelName.isBlank()) ? modelName : DEFAULT_MODEL;
    }

    /**
     * @brief Constructs an OpenRouterProvider with default model and custom base URL.
     * @param apiKey OpenRouter API key.
     * @param baseUrl OpenRouter API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenRouterProvider(
        String apiKey,
        String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenRouterProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied OpenRouter API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenRouterProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenRouterProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenRouterProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("mock-openrouter-key", DEFAULT_BASE_URL, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "OPENROUTER".
     * @return "OPENROUTER" string.
     */
    @Override
    public String getProviderName() {
        return "OPENROUTER";
    }

    /**
     * @brief Adds OpenRouter attribution headers.
     * @param headers Mutable HTTP headers map.
     */
    @Override
    protected void customizeHeaders(HttpHeaders headers) {
        headers.set("HTTP-Referer", "https://linguaoptima.mybsu.online");
        headers.set("X-Title", "Lingua Optima");
    }

    /**
     * @brief Minimizes reasoning token latency on free OpenRouter thinking models for fast JSON responses.
     * @param body Mutable request payload map.
     * @param effectiveModel Model identifier targeted by the request.
     */
    @Override
    protected void customizeBody(Map<String, Object> body, String effectiveModel) {
        body.put("max_tokens", 4096);
        if (!Boolean.TRUE.equals(omitReasoningEffort.get())) {
            String lower = effectiveModel != null ? effectiveModel.toLowerCase() : "";
            boolean explicitReasoningModel = lower.contains("-r1") || lower.contains("reasoning") || lower.contains("reasoner") || lower.contains("/o3");
            if (!explicitReasoningModel) {
                body.put("reasoning", Map.of("effort", "none", "exclude", true));
            }
        }
    }

    /**
     * @brief Executes OpenRouter completion with automatic free-model fallback and reasoning-parameter compatibility.
     * @param prompt Input user prompt.
     * @param modelOverride Optional per-request model override.
     * @return Assistant response text.
     * @throws Exception when authentication fails or all candidate models fail.
     */
    @Override
    public String complete(String prompt, String modelOverride) throws Exception {
        String targetModel = (modelOverride != null && !modelOverride.isBlank())
            ? modelOverride.trim()
            : configuredDefaultModel;
        List<String> candidates = new ArrayList<>();
        candidates.add(targetModel);
        if (targetModel.endsWith(":free") || "openrouter/free".equals(targetModel)) {
            for (String fallback : FREE_FALLBACK_MODELS) {
                if (!candidates.contains(fallback)) {
                    candidates.add(fallback);
                }
            }
            if (candidates.size() > 2) {
                candidates = candidates.subList(0, 2);
            }
        }

        Exception lastException = null;
        for (String model : candidates) {
            try {
                omitReasoningEffort.set(false);
                return super.complete(prompt, model);
            } catch (Exception e) {
                if (e instanceof IllegalStateException) {
                    throw e;
                }
                String msg = e.getMessage() != null ? e.getMessage() : "";
                if (msg.contains("401") || msg.contains("403") || msg.contains("Unauthorized") || msg.contains("Invalid API key")) {
                    throw e;
                }
                if (msg.contains("reasoning") || msg.contains("effort")) {
                    try {
                        omitReasoningEffort.set(true);
                        return super.complete(prompt, model);
                    } catch (Exception retryEx) {
                        lastException = retryEx;
                    }
                } else {
                    lastException = e;
                }
                log.warn("OpenRouter model {} failed ({}), trying next candidate if available...", model, msg);
            } finally {
                omitReasoningEffort.remove();
            }
        }
        throw lastException;
    }
}
