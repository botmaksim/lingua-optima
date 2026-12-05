/**
 * @file OpenAIProvider.java
 * @brief OpenAI API provider integration supporting BYOK user keys and GPT-6 Astra / GPT-6.1 Sol / GPT-6 Luna inference.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief OpenAI API provider integration supporting BYOK user keys and GPT-6 Astra / GPT-6.1 Sol / GPT-6 Luna inference.
 */
@Component
public class OpenAIProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default OpenAI model identifier. */
    public static final String DEFAULT_MODEL = "gpt-6.1-sol";

    private static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    /**
     * @brief Constructs an OpenAIProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured OpenAI API key.
     * @param baseUrl Configured OpenAI API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public OpenAIProvider(
        @Value("${app.ai.openai.api-key:dummy-openai-key}") String apiKey,
        @Value("${app.ai.openai.base-url:https://api.openai.com/v1}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenAIProvider with custom model name and base URL.
     * @param apiKey OpenAI API key.
     * @param baseUrl OpenAI API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenAIProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenAIProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied OpenAI API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenAIProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenAIProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenAIProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-openai-key", DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "OPENAI".
     * @return "OPENAI" string.
     */
    @Override
    public String getProviderName() {
        return "OPENAI";
    }
}
