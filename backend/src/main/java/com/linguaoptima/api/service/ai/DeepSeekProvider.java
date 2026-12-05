/**
 * @file DeepSeekProvider.java
 * @brief DeepSeek API provider integration supporting BYOK user keys and DeepSeek V4.1 Flash / V4 Pro inference.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief DeepSeek API provider integration supporting BYOK user keys and DeepSeek V4.1 Flash / V4 Pro inference.
 */
@Component
public class DeepSeekProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default DeepSeek model identifier. */
    public static final String DEFAULT_MODEL = "deepseek-flash";

    private static final String DEFAULT_BASE_URL = "https://api.deepseek.com";

    /**
     * @brief Constructs a DeepSeekProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured DeepSeek API key.
     * @param baseUrl Configured DeepSeek API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public DeepSeekProvider(
        @Value("${app.ai.deepseek.api-key:dummy-deepseek-key}") String apiKey,
        @Value("${app.ai.deepseek.base-url:https://api.deepseek.com}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a DeepSeekProvider with custom model name and base URL.
     * @param apiKey DeepSeek API key.
     * @param baseUrl DeepSeek API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public DeepSeekProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a DeepSeekProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied DeepSeek API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public DeepSeekProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a DeepSeekProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public DeepSeekProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-deepseek-key", DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "DEEPSEEK".
     * @return "DEEPSEEK" string.
     */
    @Override
    public String getProviderName() {
        return "DEEPSEEK";
    }
}
