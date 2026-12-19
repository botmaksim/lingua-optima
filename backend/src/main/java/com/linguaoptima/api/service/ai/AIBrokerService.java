/**
 * @file AIBrokerService.java
 * @brief Multi-provider AI broker and fallback orchestration service.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linguaoptima.api.domain.ApiKey;
import com.linguaoptima.api.domain.PendingAiTask;
import com.linguaoptima.api.domain.User;
import com.linguaoptima.api.exception.AIServiceException;
import com.linguaoptima.api.exception.PaymentException;
import com.linguaoptima.api.exception.QuotaExceededException;
import com.linguaoptima.api.repository.ApiKeyRepository;
import com.linguaoptima.api.repository.PendingAiTaskRepository;
import com.linguaoptima.api.service.EncryptionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * @brief Multi-provider AI broker and fallback orchestration service.
 *
 * Implements intelligent model routing between primary (Groq/Gemini) and fallback models,
 * custom BYOK user key routing, rate limiting via Redis, and asynchronous retry queueing.
 */
@Slf4j
@Service
public class AIBrokerService {

    private final GroqProvider groqProvider;
    private final GeminiProvider geminiProvider;
    private final OpenRouterProvider openRouterProvider;
    private final ApiKeyRepository apiKeyRepository;
    private final EncryptionService encryptionService;
    private final PendingAiTaskRepository pendingAiTaskRepository;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /** @brief Configurable base URL for Groq API or Cloudflare proxy. */
    @Value("${app.ai.groq.base-url:https://api.groq.com/openai/v1}")
    private String groqBaseUrl = "https://api.groq.com/openai/v1";

    /** @brief Configurable base URL for Gemini API or Cloudflare proxy. */
    @Value("${app.ai.gemini.base-url:https://generativelanguage.googleapis.com}")
    private String geminiBaseUrl = "https://generativelanguage.googleapis.com";

    /** @brief Configurable base URL for OpenAI API or Cloudflare proxy. */
    @Value("${app.ai.openai.base-url:https://api.openai.com/v1}")
    private String openaiBaseUrl = "https://api.openai.com/v1";

    /** @brief Configurable base URL for Anthropic API or Cloudflare proxy. */
    @Value("${app.ai.anthropic.base-url:https://api.anthropic.com/v1}")
    private String anthropicBaseUrl = "https://api.anthropic.com/v1";

    /** @brief Configurable base URL for DeepSeek API or Cloudflare proxy. */
    @Value("${app.ai.deepseek.base-url:https://api.deepseek.com}")
    private String deepseekBaseUrl = "https://api.deepseek.com";

    /** @brief Configurable base URL for Alibaba Qwen DashScope API or Cloudflare proxy. */
    @Value("${app.ai.qwen.base-url:https://dashscope-intl.aliyuncs.com/compatible-mode/v1}")
    private String qwenBaseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1";

    /** @brief Configurable base URL for Moonshot Kimi API or Cloudflare proxy. */
    @Value("${app.ai.kimi.base-url:https://api.moonshot.cn/v1}")
    private String kimiBaseUrl = "https://api.moonshot.cn/v1";

    /** @brief Configurable base URL for Z.ai (Zhipu AI GLM) API or Cloudflare proxy. */
    @Value("${app.ai.zai.base-url:https://open.bigmodel.cn/api/paas/v4}")
    private String zaiBaseUrl = "https://open.bigmodel.cn/api/paas/v4";

    /** @brief Configurable base URL for OpenRouter API. */
    @Value("${app.ai.openrouter.base-url:https://openrouter.ai/api/v1}")
    private String openrouterBaseUrl = "https://openrouter.ai/api/v1";

    /** @brief Cloudflare US edge proxy base URL used for geo-blocked providers and automatic retry fallback. */
    @Value("${app.ai.proxy-base-url:https://ai-proxy.mybsu.online}")
    private String aiProxyBaseUrl = "https://ai-proxy.mybsu.online";

    /**
     * @brief Constructs an AIBrokerService with injected AI providers and repositories.
     * @param groqProvider Default fast Groq provider.
     * @param geminiProvider Multimodal Gemini provider.
     * @param openRouterProvider OpenRouter free model provider.
     * @param apiKeyRepository BYOK key repository.
     * @param encryptionService Decryption service for BYOK credentials.
     * @param pendingAiTaskRepository Repository for queuing failed inference tasks.
     * @param restTemplate HTTP client for dynamic provider instantiation.
     * @param objectMapper Jackson JSON mapper.
     * @param stringRedisTemplate Optional Redis template for response caching.
     */
    @Autowired
    public AIBrokerService(
        GroqProvider groqProvider,
        GeminiProvider geminiProvider,
        @Autowired(required = false) OpenRouterProvider openRouterProvider,
        ApiKeyRepository apiKeyRepository,
        EncryptionService encryptionService,
        PendingAiTaskRepository pendingAiTaskRepository,
        RestTemplate restTemplate,
        ObjectMapper objectMapper,
        @Autowired(required = false) StringRedisTemplate stringRedisTemplate
    ) {
        this.groqProvider = groqProvider;
        this.geminiProvider = geminiProvider;
        this.openRouterProvider = openRouterProvider;
        this.apiKeyRepository = apiKeyRepository;
        this.encryptionService = encryptionService;
        this.pendingAiTaskRepository = pendingAiTaskRepository;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * @brief Legacy constructor for testing and backwards compatibility.
     */
    public AIBrokerService(
        GroqProvider groqProvider,
        GeminiProvider geminiProvider,
        ApiKeyRepository apiKeyRepository,
        EncryptionService encryptionService,
        PendingAiTaskRepository pendingAiTaskRepository,
        RestTemplate restTemplate,
        ObjectMapper objectMapper,
        StringRedisTemplate stringRedisTemplate
    ) {
        this(groqProvider, geminiProvider, null, apiKeyRepository, encryptionService, pendingAiTaskRepository, restTemplate, objectMapper, stringRedisTemplate);
    }

    /**
     * @brief Generates fresh task content via AI with fallback protection and rate limiting.
     * @param prompt Task generation prompt.
     * @param user User initiating the generation.
     * @return Raw JSON response containing generated questions and metadata.
     */
    public String generateTaskContent(String prompt, User user) {
        return executeAiCall(prompt, user, "TASK_GENERATION");
    }

    /**
     * @brief Evaluates and grades student essay using OpenRouter (fallback Groq/Gemini), without caching.
     * @param prompt Essay evaluation rubric prompt.
     * @param user Authenticated student.
     * @return AI evaluation JSON string.
     */
    public String scoreEssay(String prompt, User user) {
        return executeAiCall(prompt, user, "ESSAY_SCORING");
    }

    /**
     * @brief Checks and scores grammar exercises using OpenRouter (fallback Groq/Gemini).
     * @param prompt Grammar evaluation prompt.
     * @param user Authenticated student.
     * @return AI evaluation JSON string.
     */
    public String checkGrammar(String prompt, User user) {
        return executeAiCall(prompt, user, "GRAMMAR_CHECK");
    }

    /**
     * @brief Shared execution pipeline applying rate limits, BYOK routing, and OpenRouter-first platform fallback.
     * @param prompt Prompt sent to the LLM.
     * @param user Authenticated user (nullable).
     * @param taskType Logical operation tag for failure queue persistence.
     * @return Generated AI response string.
     */
    private String executeAiCall(String prompt, User user, String taskType) {
        checkUserRateLimit(user);

        Optional<ApiKey> customKey = resolveActiveUserKey(user);
        if (customKey.isPresent()) {
            return executeWithUserKey(customKey.get(), user, prompt);
        }

        AIProvider primary = resolvePrimaryProvider();
        AIProvider secondary = resolveSecondaryProvider(primary);
        return executeWithFallback(primary, secondary, prompt, user, taskType);
    }

    /**
     * @brief Resolves default primary AI provider prioritizing OpenRouter (if configured), then Groq/Gemini.
     * @return Primary AIProvider instance.
     */
    private AIProvider resolvePrimaryProvider() {
        if (openRouterProvider != null && openRouterProvider.isConfigured()) {
            return openRouterProvider;
        }
        if (groqProvider != null && groqProvider.isConfigured()) {
            return groqProvider;
        }
        return geminiProvider != null ? geminiProvider : groqProvider;
    }

    /**
     * @brief Resolves backup secondary AI provider when primary fails.
     * @param primary Active primary provider to avoid duplicate fallback.
     * @return Fallback AIProvider instance.
     */
    private AIProvider resolveSecondaryProvider(AIProvider primary) {
        if (primary != groqProvider && groqProvider != null && groqProvider.isConfigured()) {
            return groqProvider;
        }
        if (primary != geminiProvider && geminiProvider != null && geminiProvider.isConfigured()) {
            return geminiProvider;
        }
        if (primary != openRouterProvider && openRouterProvider != null && openRouterProvider.isConfigured()) {
            return openRouterProvider;
        }
        return (primary != groqProvider && groqProvider != null) ? groqProvider : geminiProvider;
    }

    private static final java.util.Map<com.linguaoptima.api.domain.enums.AIProvider, String> PROXY_PATH_SUFFIXES =
        java.util.Map.of(
            com.linguaoptima.api.domain.enums.AIProvider.GROQ, "/groq/openai/v1",
            com.linguaoptima.api.domain.enums.AIProvider.GEMINI, "/gemini",
            com.linguaoptima.api.domain.enums.AIProvider.OPENAI, "/openai/v1",
            com.linguaoptima.api.domain.enums.AIProvider.ANTHROPIC, "/anthropic/v1",
            com.linguaoptima.api.domain.enums.AIProvider.DEEPSEEK, "/deepseek",
            com.linguaoptima.api.domain.enums.AIProvider.QWEN, "/qwen/compatible-mode/v1",
            com.linguaoptima.api.domain.enums.AIProvider.KIMI, "/kimi/v1",
            com.linguaoptima.api.domain.enums.AIProvider.ZAI, "/zai/api/paas/v4",
            com.linguaoptima.api.domain.enums.AIProvider.OPENROUTER, "/openrouter/api/v1"
        );

    /**
     * @brief Executes inference using a user's decrypted custom BYOK key, retrying via the Cloudflare US edge proxy if geo-blocked.
     * @param key User's encrypted BYOK record.
     * @param user User requesting AI evaluation or generation.
     * @param prompt Prompt string.
     * @return AI response string.
     * @throws PaymentException if user's API key is rejected by the third-party provider.
     */
    private String executeWithUserKey(ApiKey key, User user, String prompt) {
        String decryptedKey = encryptionService.decrypt(key.getEncryptedKey());
        String modelName = Optional.ofNullable(user.getPreferredModel()).orElse(key.getModelName());
        com.linguaoptima.api.domain.enums.AIProvider providerType = key.getProvider();
        String configuredUrl = resolveConfiguredBaseUrl(providerType);
        AIProvider directProvider = createProviderInstance(providerType, decryptedKey, configuredUrl, modelName);

        try {
            return directProvider.complete(prompt);
        } catch (Exception e) {
            String proxyUrl = resolveProxyBaseUrl(providerType);
            if (proxyUrl != null && !configuredUrl.equals(proxyUrl) && isGeoBlockedError(e)) {
                log.warn("Direct AI call blocked by region for {}; retrying via edge proxy", providerType);
                try {
                    return createProviderInstance(providerType, decryptedKey, proxyUrl, modelName).complete(prompt);
                } catch (Exception proxyEx) {
                    log.error("Failed proxied AI call with user custom key: {}", proxyEx.getMessage());
                    throw new PaymentException("Custom API key failed: " + proxyEx.getMessage() + ". Please check your key.");
                }
            }
            log.error("Failed AI call with user custom key: {}", e.getMessage());
            throw new PaymentException("Custom API key failed: " + e.getMessage() + ". Please check your key.");
        }
    }

    /**
     * @brief Executes inference with automatic fallback between primary and secondary providers.
     * @param primary Preferred primary provider.
     * @param secondary Fallback secondary provider (nullable).
     * @param prompt Input prompt.
     * @param user User initiating the request.
     * @param taskType Task category identifier for queue tracking.
     * @return AI response string.
     * @throws AIServiceException if all providers fail, after enqueuing for background processing.
     */
    private String executeWithFallback(
        AIProvider primary,
        AIProvider secondary,
        String prompt,
        User user,
        String taskType
    ) {
        if (primary == null) {
            queueFailedTask(prompt, user, taskType);
            throw new AIServiceException("AI service temporarily unavailable. Your request has been queued.");
        }
        long attemptStartMs = currentTimeMillis();
        try {
            log.info("Attempting primary AI provider: {}", primary.getProviderName());
            return invokePlatformProvider(primary, prompt, user);
        } catch (Exception e1) {
            String secondaryName = secondary != null ? secondary.getProviderName() : "NONE";
            log.warn("Primary provider {} failed: {}. Falling back to secondary: {}",
                primary.getProviderName(), e1.getMessage(), secondaryName);
            if (secondary != null && secondary != primary) {
                try {
                    return invokePlatformProvider(secondary, prompt, user);
                } catch (Exception e2) {
                    log.warn("Secondary provider {} failed: {}. Retrying primary...", secondaryName, e2.getMessage());
                }
            }
            long elapsedMs = currentTimeMillis() - attemptStartMs;
            if (elapsedMs > 25_000L) {
                log.error("All AI providers failed after {}ms; skipping slow retry and queueing request.", elapsedMs);
                queueFailedTask(prompt, user, taskType);
                throw new AIServiceException("AI service temporarily timed out. Your request has been queued.");
            }
            try {
                return invokePlatformProvider(primary, prompt, user);
            } catch (Exception e3) {
                log.error("All AI providers failed. Queueing request.");
                queueFailedTask(prompt, user, taskType);
                throw new AIServiceException("AI service temporarily unavailable. Your request has been queued.");
            }
        }
    }

    protected long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    private String invokePlatformProvider(AIProvider provider, String prompt, User user) throws Exception {
        if (user != null && user.getPreferredModel() != null && !user.getPreferredModel().isBlank()) {
            String model = user.getPreferredModel().trim();
            com.linguaoptima.api.domain.enums.AIProvider preferred = user.getPreferredProvider();
            if (provider instanceof OpenRouterProvider openRouter
                    && (preferred == null || preferred == com.linguaoptima.api.domain.enums.AIProvider.OPENROUTER)
                    && !model.startsWith("gemini-")) {
                return openRouter.complete(prompt, model);
            }
            if (provider instanceof GeminiProvider gemini
                    && preferred == com.linguaoptima.api.domain.enums.AIProvider.GEMINI
                    && !model.contains("/")) {
                return gemini.complete(prompt, model);
            }
        }
        return provider.complete(prompt);
    }

    private void queueFailedTask(String prompt, User user, String taskType) {
        if (user != null && user.getId() != null) {
            pendingAiTaskRepository.save(PendingAiTask.builder()
                .userId(user.getId())
                .taskType(taskType)
                .prompt(prompt)
                .status("QUEUED")
                .build());
        }
    }

    /**
     * @brief Resolves the active user BYOK record matching their preferred provider or default primary custom key.
     * @param user User requesting AI generation or grading.
     * @return Optional containing ApiKey entity if BYOK applies, otherwise empty.
     */
    private Optional<ApiKey> resolveActiveUserKey(User user) {
        if (user == null || user.getId() == null) {
            return Optional.empty();
        }
        List<ApiKey> keys = apiKeyRepository.findAllByUserId(user.getId());
        if (keys.isEmpty()) {
            return Optional.empty();
        }

        com.linguaoptima.api.domain.enums.AIProvider preferred = user.getPreferredProvider();
        if (preferred != null) {
            return keys.stream()
                .filter(k -> k.getProvider() == preferred)
                .findFirst();
        }
        return Optional.of(keys.get(0));
    }

    private String resolveConfiguredBaseUrl(com.linguaoptima.api.domain.enums.AIProvider provider) {
        return switch (provider) {
            case GROQ -> groqBaseUrl;
            case GEMINI -> geminiBaseUrl;
            case OPENAI -> openaiBaseUrl;
            case ANTHROPIC -> anthropicBaseUrl;
            case DEEPSEEK -> deepseekBaseUrl;
            case QWEN -> qwenBaseUrl;
            case KIMI -> kimiBaseUrl;
            case ZAI -> zaiBaseUrl;
            case OPENROUTER -> openrouterBaseUrl;
        };
    }

    private String resolveProxyBaseUrl(com.linguaoptima.api.domain.enums.AIProvider provider) {
        String root = aiProxyBaseUrl != null ? aiProxyBaseUrl.replaceAll("/+$", "") : "";
        String suffix = PROXY_PATH_SUFFIXES.get(provider);
        return (root.isBlank() || suffix == null) ? null : root + suffix;
    }

    private boolean isGeoBlockedError(Throwable error) {
        String msg = error.getMessage();
        if (msg == null) {
            return false;
        }
        String lower = msg.toLowerCase();
        return lower.contains("unsupported_country_region_territory")
            || lower.contains("country, region, or territory not supported")
            || lower.contains("user location is not supported");
    }

    private AIProvider createProviderInstance(
        com.linguaoptima.api.domain.enums.AIProvider provider,
        String apiKey,
        String baseUrl,
        String modelName
    ) {
        return switch (provider) {
            case GROQ -> new GroqProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case GEMINI -> new GeminiProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case OPENAI -> new OpenAIProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case ANTHROPIC -> new AnthropicProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case DEEPSEEK -> new DeepSeekProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case QWEN -> new QwenProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case KIMI -> new KimiProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case ZAI -> new ZaiProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
            case OPENROUTER -> new OpenRouterProvider(apiKey, baseUrl, modelName, restTemplate, objectMapper);
        };
    }

    /**
     * @brief Checks daily burst limits on AI requests per user in Redis (max 500 requests/day).
     * @param user Authenticated user.
     * @throws QuotaExceededException if daily request ceiling is breached.
     */
    private void checkUserRateLimit(User user) {
        if (user == null || user.getId() == null || stringRedisTemplate == null) {
            return;
        }
        try {
            String rateLimitKey = "rate_limit:" + user.getId() + ":ai";
            Long count = stringRedisTemplate.opsForValue().increment(rateLimitKey);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(rateLimitKey, Duration.ofHours(24));
            }
            if (count != null && count > 500L) {
                throw new QuotaExceededException("Daily AI request limit reached. Please try again later.");
            }
        } catch (QuotaExceededException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Rate limit check failed, proceeding: {}", e.getMessage());
        }
    }
}

