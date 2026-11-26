/**
 * @file OpenRouterProvider.java
 * @brief OpenRouter API provider integration supporting free models (Nvidia Nemotron, Baidu Ernie, Flint) and BYOK user keys.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @brief OpenRouter API provider integration supporting free models (Nvidia Nemotron, Baidu Ernie, Flint) and BYOK user keys.
 */
@Component
public class OpenRouterProvider implements AIProvider {

    /** @brief Default OpenRouter model identifier. */
    public static final String DEFAULT_MODEL = "nvidia/nemotron-3.5-lightning:free";

    private final String apiKey;
    private final String baseUrl;
    private final String modelName;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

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
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.modelName = (modelName != null && !modelName.isBlank()) ? modelName : DEFAULT_MODEL;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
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
        this(apiKey, "https://openrouter.ai/api/v1", DEFAULT_MODEL, restTemplate, objectMapper);
    }

    /**
     * @brief Constructs an OpenRouterProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public OpenRouterProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("mock-openrouter-key", "https://openrouter.ai/api/v1", DEFAULT_MODEL, restTemplate, objectMapper);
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
     * @brief Checks if OpenRouter API key is configured with a real key.
     * @return true if valid key is set.
     */
    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.contains("mock") && !apiKey.contains("dummy");
    }

    /**
     * @brief Sends chat completion request to OpenRouter API using the configured model.
     * @param prompt Input prompt text.
     * @return Model response text.
     * @throws Exception if HTTP exchange fails or non-2xx status code is returned.
     */
    @Override
    public String complete(String prompt) throws Exception {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OpenRouter API key is not configured");
        }
        String url = baseUrl.replaceAll("/+$", "") + "/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        headers.set("HTTP-Referer", "https://linguaoptima.mybsu.online");
        headers.set("X-Title", "Lingua Optima");

        Map<String, Object> body = Map.of(
            "model", modelName,
            "messages", List.of(
                Map.of("role", "system", "content", "You are an English language testing expert. Respond strictly with valid JSON."),
                Map.of("role", "user", "content", prompt)
            )
        );

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            JsonNode root = objectMapper.readTree(response.getBody());
            return root.path("choices").get(0).path("message").path("content").asText();
        }

        throw new RuntimeException("OpenRouter API returned status: " + response.getStatusCode());
    }
}
