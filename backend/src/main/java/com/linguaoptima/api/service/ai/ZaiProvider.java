/**
 * @file ZaiProvider.java
 * @brief Z.ai (Zhipu AI GLM) API provider integration supporting BYOK user keys and GLM-5 / GLM-4 inference.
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
 * @brief Z.ai (Zhipu AI GLM) API provider integration supporting BYOK user keys and GLM-5 / GLM-4 inference.
 */
@Component
public class ZaiProvider implements AIProvider {

    /** @brief Default Z.ai model identifier. */
    public static final String DEFAULT_MODEL = "glm-5";

    private final String apiKey;
    private final String baseUrl;
    private final String modelName;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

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
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.modelName = Objects.requireNonNullElse(modelName, DEFAULT_MODEL);
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * @brief Constructs a ZaiProvider for BYOK user keys with default API base URL.
     * @param apiKey User-supplied Z.ai API key.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public ZaiProvider(String apiKey, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this(apiKey, "https://open.bigmodel.cn/api/paas/v4", restTemplate, objectMapper);
    }

    /**
     * @brief Constructs a ZaiProvider with default dummy credentials.
     * @param restTemplate RestTemplate HTTP client.
     * @param objectMapper Jackson JSON mapper.
     */
    public ZaiProvider(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this("dummy-zai-key", "https://open.bigmodel.cn/api/paas/v4", restTemplate, objectMapper);
    }

    /**
     * @brief Returns provider identifier name "ZAI".
     * @return "ZAI" string.
     */
    @Override
    public String getProviderName() {
        return "ZAI";
    }

    /**
     * @brief Sends chat completion request to Z.ai (Zhipu GLM) API using the configured model.
     * @param prompt Input prompt text.
     * @return Model response text.
     * @throws Exception if HTTP exchange fails or non-2xx status code is returned.
     */
    @Override
    public String complete(String prompt) throws Exception {
        String url = baseUrl.replaceAll("/+$", "") + "/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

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

        throw new RuntimeException("Z.ai API returned status: " + response.getStatusCode());
    }
}
