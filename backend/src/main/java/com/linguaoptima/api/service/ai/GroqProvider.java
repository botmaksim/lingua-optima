/**
 * @file GroqProvider.java
 * @brief Ultra-low-latency Groq LPU inference provider using Qwen 3.8 27B, GPT-OSS 120B, and Llama 4 models.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * @brief Ultra-low-latency Groq LPU inference provider using Qwen 3.8 27B, GPT-OSS 120B, and Llama 4 models.
 */
@Component
public class GroqProvider extends AbstractOpenAICompatibleProvider {

    /** @brief Default Groq model identifier. */
    public static final String DEFAULT_MODEL = "qwen/qwen3.8-27b";

    private static final String DEFAULT_BASE_URL = "https://api.groq.com/openai/v1";

    /**
     * @brief Constructs a GroqProvider with injected API key, base URL, and HTTP client components.
     * @param apiKey Configured Groq API key.
     * @param baseUrl Configured Groq API base URL.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    @Autowired
    public GroqProvider(
        @Value("${app.ai.groq.api-key:dummy-groq-key}") String apiKey,
        @Value("${app.ai.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this(apiKey, baseUrl, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a GroqProvider with custom model name and base URL.
     * @param apiKey Groq API key.
     * @param baseUrl Groq API base URL.
     * @param modelName Selected model identifier.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public GroqProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        super(apiKey, baseUrl, modelName, DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a GroqProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied Groq API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public GroqProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, DEFAULT_BASE_URL, restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "GROQ".
     * @return "GROQ" string.
     */
    @Override
    public String getProviderName() {
        return "GROQ";
    }

    /**
     * @brief Returns Groq system instruction string.
     * @return System instruction string.
     */
    @Override
    protected String getSystemMessage() {
        return "You are an AI language learning assistant. Always return valid JSON as requested.";
    }

    /**
     * @brief Returns sampling temperature configured for Groq requests.
     * @return Temperature value 0.7.
     */
    @Override
    protected Double getTemperature() {
        return 0.7;
    }
}
