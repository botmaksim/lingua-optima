/**
 * @file OpenRouterProvider.java
 * @brief OpenRouter API provider integration supporting free models and BYOK user keys.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief OpenRouter API provider integration supporting free models (Nvidia Nemotron, Baidu Ernie, Flint) and BYOK user keys.
 */
@Component
public class OpenRouterProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default OpenRouter model identifier. */
    public static final String DEFAULT_MODEL = "nvidia/nemotron-3.5-lightning:free";

    private static final String DEFAULT_BASE_URL = "https://openrouter.ai/api/v1";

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
}
