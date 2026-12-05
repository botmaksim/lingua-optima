/**
 * @file KimiProvider.java
 * @brief Moonshot AI Kimi API provider integration supporting BYOK user keys and Kimi K3 / K2.7 inference.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief Moonshot AI Kimi API provider integration supporting BYOK user keys and Kimi K3 / K2.7 inference.
 */
@Component
public class KimiProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default Kimi model identifier. */
    public static final String DEFAULT_MODEL = "kimi-k3";

    private static final String DEFAULT_BASE_URL = "https://api.moonshot.cn/v1";

    /**
     * @brief Constructs a KimiProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured Kimi API key.
     * @param baseUrl Configured Kimi API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public KimiProvider(
        @Value("${app.ai.kimi.api-key:dummy-kimi-key}") String apiKey,
        @Value("${app.ai.kimi.base-url:https://api.moonshot.cn/v1}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a KimiProvider with custom model name and base URL.
     * @param apiKey Kimi API key.
     * @param baseUrl Kimi API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public KimiProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a KimiProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied Kimi API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public KimiProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a KimiProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public KimiProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-kimi-key", DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "KIMI".
     * @return "KIMI" string.
     */
    @Override
    public String getProviderName() {
        return "KIMI";
    }
}
