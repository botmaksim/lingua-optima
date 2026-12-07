/**
 * @file AbstractOpenAICompatibleProvider.java
 * @brief Shared base implementation for OpenAI-compatible chat completion LLM providers.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @brief Abstract base class encapsulating shared HTTP request construction, authentication,
 * and JSON response extraction for OpenAI-compatible {@code /chat/completions} APIs.
 */
public abstract class AbstractOpenAICompatibleProvider implements AIProvider {

    private final String apiKey;
    private final String baseUrl;
    private final String modelName;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    /**
     * @brief Initializes common client configuration with fallback to provider default model.
     * @param apiKey Provider API key or token.
     * @param baseUrl Provider base API URL.
     * @param modelName Explicitly configured model identifier (nullable/blank uses defaultModel).
     * @param defaultModel Fallback model identifier when modelName is unset.
     * @param restTemplate Spring RestTemplate client.
     * @param objectMapper Jackson ObjectMapper instance.
     */
    protected AbstractOpenAICompatibleProvider(
        String apiKey,
        String baseUrl,
        String modelName,
        String defaultModel,
        RestTemplate restTemplate,
        ObjectMapper objectMapper
    ) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.modelName = (modelName != null && !modelName.isBlank()) ? modelName : defaultModel;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * @brief Checks whether this provider holds a real non-placeholder API key.
     * @return true if API key is non-blank and does not contain "mock" or "dummy".
     */
    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.contains("mock") && !apiKey.contains("dummy");
    }

    /**
     * @brief Hook allowing subclasses (e.g., OpenRouter) to attach provider-specific HTTP headers.
     * @param headers Mutable HTTP headers map.
     */
    protected void customizeHeaders(HttpHeaders headers) {
        // Default no-op
    }

    /**
     * @brief Hook specifying the system instruction message prepended to prompts.
     * @return System instruction string, or null to omit system role message.
     */
    protected String getSystemMessage() {
        return "You are an English language testing expert. Respond strictly with valid JSON.";
    }

    /**
     * @brief Hook specifying optional sampling temperature (null omits the field).
     * @return Temperature value or null.
     */
    protected Double getTemperature() {
        return null;
    }

    /**
     * @brief Hook allowing subclasses to customize extra top-level JSON fields on request payloads.
     * @param body Mutable request payload map.
     * @param effectiveModel Target model identifier for this request.
     */
    protected void customizeBody(Map<String, Object> body, String effectiveModel) {
        // Default no-op
    }

    /**
     * @brief Executes a chat completion using the provider's configured default model.
     * @param prompt Input user prompt.
     * @return Extracted assistant text content.
     * @throws Exception if API key is missing, HTTP call fails, or response JSON is invalid.
     */
    @Override
    public String complete(String prompt) throws Exception {
        return complete(prompt, null);
    }

    /**
     * @brief Executes a chat completion with an optional per-request model override.
     * @param prompt Input user prompt.
     * @param modelOverride Optional model identifier overriding configured modelName when non-blank.
     * @return Extracted assistant text content.
     * @throws Exception if API key is missing, HTTP call fails, or response JSON is invalid.
     */
    public String complete(String prompt, String modelOverride) throws Exception {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(getProviderName() + " API key is not configured");
        }

        String effectiveModel = (modelOverride != null && !modelOverride.isBlank()) ? modelOverride : modelName;
        String url = baseUrl.replaceAll("/+$", "") + "/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        customizeHeaders(headers);

        List<Map<String, String>> messages = new ArrayList<>();
        String systemMessage = getSystemMessage();
        if (systemMessage != null && !systemMessage.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemMessage));
        }
        messages.add(Map.of("role", "user", "content", prompt));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", effectiveModel);
        body.put("messages", messages);
        Double temperature = getTemperature();
        if (temperature != null) {
            body.put("temperature", temperature);
        }
        customizeBody(body, effectiveModel);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            JsonNode root = objectMapper.readTree(response.getBody());
            if (root.has("error") && !root.get("error").isNull()) {
                throw new RuntimeException(getProviderName() + " API error: " + root.get("error"));
            }
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new RuntimeException(getProviderName() + " API returned no choices");
            }
            JsonNode content = choices.get(0).path("message").path("content");
            String text = content.asText("");
            if (content.isMissingNode() || content.isNull() || text.isBlank()) {
                throw new RuntimeException(getProviderName() + " API returned empty message content");
            }
            return text;
        }

        throw new RuntimeException(getProviderName() + " API returned status: " + response.getStatusCode());
    }
}
