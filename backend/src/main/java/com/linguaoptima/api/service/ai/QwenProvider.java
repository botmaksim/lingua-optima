/**
 * @file QwenProvider.java
 * @brief Alibaba Cloud Qwen (DashScope) API provider integration supporting BYOK user keys and Qwen 3.8 Max / Flash inference.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief Alibaba Cloud Qwen (DashScope) API provider integration supporting BYOK user keys and Qwen 3.8 Max / Flash inference.
 */
@Component
public class QwenProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default Qwen model identifier. */
    public static final String DEFAULT_MODEL = "qwen3.8-max";

    private static final String DEFAULT_BASE_URL = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1";

    /**
     * @brief Constructs a QwenProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured Qwen API key.
     * @param baseUrl Configured Qwen API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public QwenProvider(
        @Value("${app.ai.qwen.api-key:dummy-qwen-key}") String apiKey,
        @Value("${app.ai.qwen.base-url:https://dashscope-intl.aliyuncs.com/compatible-mode/v1}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a QwenProvider with custom model name and base URL.
     * @param apiKey Qwen API key.
     * @param baseUrl Qwen API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public QwenProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a QwenProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied Qwen API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public QwenProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a QwenProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public QwenProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-qwen-key", DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "QWEN".
     * @return "QWEN" string.
     */
    @Override
    public String getProviderName() {
        return "QWEN";
    }
}
