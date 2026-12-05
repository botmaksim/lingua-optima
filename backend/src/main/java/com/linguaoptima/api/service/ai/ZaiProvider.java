/**
 * @file ZaiProvider.java
 * @brief Z.ai (Zhipu AI GLM) API provider integration supporting BYOK user keys and GLM-5 / GLM-4 inference.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief Z.ai (Zhipu AI GLM) API provider integration supporting BYOK user keys and GLM-5 / GLM-4 inference.
 */
@Component
public class ZaiProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default Z.ai model identifier. */
    public static final String DEFAULT_MODEL = "glm-5";

    private static final String DEFAULT_BASE_URL = "https://open.bigmodel.cn/api/paas/v4";

    /**
     * @brief Constructs a ZaiProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured Z.ai API key.
     * @param baseUrl Configured Z.ai API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public ZaiProvider(
        @Value("${app.ai.zai.api-key:dummy-zai-key}") String apiKey,
        @Value("${app.ai.zai.base-url:https://open.bigmodel.cn/api/paas/v4}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a ZaiProvider with custom model name and base URL.
     * @param apiKey Z.ai API key.
     * @param baseUrl Z.ai API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public ZaiProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a ZaiProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied Z.ai API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public ZaiProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a ZaiProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public ZaiProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-zai-key", DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "ZAI".
     * @return "ZAI" string.
     */
    @Override
    public String getProviderName() {
        return "ZAI";
    }
}
