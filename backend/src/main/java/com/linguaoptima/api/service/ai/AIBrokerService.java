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
        return executeAiCall(prompt, user, false, "TASK_GENERATION");
    }

    /**
     * @brief Evaluates and grades student essay using primary (fallback secondary), without caching.
     * @param prompt Essay evaluation rubric prompt.
     * @param user Authenticated student.
     * @return AI evaluation JSON string.
     */
    public String scoreEssay(String prompt, User user) {
        return executeAiCall(prompt, user, true, "ESSAY_SCORING");
    }

    /**
     * @brief Checks and scores grammar exercises using primary (fallback secondary).
     * @param prompt Grammar evaluation prompt.
     * @param user Authenticated student.
     * @return AI evaluation JSON string.
     */
    public String checkGrammar(String prompt, User user) {
        return executeAiCall(prompt, user, false, "GRAMMAR_CHECK");
    }

    /**
     * @brief Shared execution pipeline applying rate limits, BYOK routing, and platform fallback.
     * @param prompt Prompt sent to the LLM.
     * @param user Authenticated user (nullable).
     * @param preferGeminiWhenNoOpenRouter Prefer Gemini over Groq when OpenRouter is unconfigured.
     * @param taskType Logical operation tag for failure queue persistence.
     * @return Generated AI response string.
     */
    private String executeAiCall(String prompt, User user, boolean preferGeminiWhenNoOpenRouter, String taskType) {
        checkUserRateLimit(user);

        AIProvider customProvider = getUserCustomProvider(user).orElse(null);
        if (customProvider != null) {
            return executeWithUserKey(customProvider, prompt);
        }

        String preferredPlatformModel = resolvePlatformModelOverride(user);
        AIProvider primary = resolvePrimaryProvider(preferGeminiWhenNoOpenRouter);
        AIProvider secondary = resolveSecondaryProvider(primary, preferGeminiWhenNoOpenRouter);
        return executeWithFallback(primary, secondary, prompt, preferredPlatformModel, user, taskType);
    }

    /**
     * @brief Resolves optional model override when routing through platform OpenRouter.
     * @param user Authenticated user (nullable).
     * @return Model identifier override or null if default should be used.
     */
    private String resolvePlatformModelOverride(User user) {
        if (user == null || user.getPreferredModel() == null || user.getPreferredModel().isBlank()) {
            return null;
        }
        com.linguaoptima.api.domain.enums.AIProvider preferred = user.getPreferredProvider();
        if (preferred == null || preferred == com.linguaoptima.api.domain.enums.AIProvider.OPENROUTER) {
            return user.getPreferredModel().trim();
        }
        return null;
    }

    /**
     * @brief Resolves default primary AI provider prioritizing OpenRouter (if configured), then Groq/Gemini.
     * @param preferGeminiWhenNoOpenRouter Flag indicating preference for Gemini when OpenRouter is unconfigured.
     * @return Primary AIProvider instance.
     */
    private AIProvider resolvePrimaryProvider(boolean preferGeminiWhenNoOpenRouter) {
        if (openRouterProvider != null && openRouterProvider.isConfigured()) {
            return openRouterProvider;
        }
        if (preferGeminiWhenNoOpenRouter && geminiProvider != null && geminiProvider.isConfigured()) {
            return geminiProvider;
        }
        if (groqProvider != null && groqProvider.isConfigured()) {
            return groqProvider;
        }
        return geminiProvider;
    }

    /**
     * @brief Resolves backup secondary AI provider when primary fails.
     * @param primary Active primary provider to avoid duplicate fallback.
     * @param preferGeminiWhenNoOpenRouter Flag indicating preference for Gemini when OpenRouter is unconfigured.
     * @return Fallback AIProvider instance.
     */
    private AIProvider resolveSecondaryProvider(AIProvider primary, boolean preferGeminiWhenNoOpenRouter) {
        if (preferGeminiWhenNoOpenRouter) {
            if (primary != geminiProvider && geminiProvider != null && geminiProvider.isConfigured()) {
                return geminiProvider;
            }
            if (primary != groqProvider && groqProvider != null && groqProvider.isConfigured()) {
                return groqProvider;
            }
        } else {
            if (primary != groqProvider && groqProvider != null && groqProvider.isConfigured()) {
                return groqProvider;
            }
            if (primary != geminiProvider && geminiProvider != null && geminiProvider.isConfigured()) {
                return geminiProvider;
            }
        }
        return (primary == groqProvider) ? geminiProvider : groqProvider;
    }

    /**
     * @brief Executes inference using a user's decrypted custom BYOK key.
     * @param provider Configured AI provider instance.
     * @param prompt Prompt string.
     * @return AI response string.
     * @throws PaymentException if user's API key is rejected by the third-party provider.
     */
    private String executeWithUserKey(AIProvider provider, String prompt) {
        try {
            return provider.complete(prompt);
        } catch (Exception e) {
            log.error("Failed AI call with user custom key: {}", e.getMessage());
            throw new PaymentException("Custom API key failed: " + e.getMessage() + ". Please check your key.");
        }
    }

    /**
     * @brief Executes inference with automatic fallback between primary and secondary providers.
     * @param primary Preferred primary provider.
     * @param secondary Fallback secondary provider (nullable).
     * @param prompt Input prompt.
     * @param preferredPlatformModel Optional OpenRouter model override (nullable).
     * @param user User initiating the request.
     * @param taskType Task category identifier for queue tracking.
     * @return AI response string.
     * @throws AIServiceException if all providers fail, after enqueuing for background processing.
     */
    private String executeWithFallback(
        AIProvider primary,
        AIProvider secondary,
        String prompt,
        String preferredPlatformModel,
        User user,
        String taskType
    ) {
        if (primary == null) {
            queueFailedTask(prompt, user, taskType);
            throw new AIServiceException("AI service temporarily unavailable. Your request has been queued.");
        }
        try {
            log.info("Attempting primary AI provider: {}", primary.getProviderName());
            return invokePlatformProvider(primary, prompt, preferredPlatformModel);
        } catch (Exception e1) {
            String secondaryName = secondary != null ? secondary.getProviderName() : "NONE";
            log.warn("Primary provider {} failed: {}. Falling back to secondary: {}",
                primary.getProviderName(), e1.getMessage(), secondaryName);
            if (secondary != null && secondary != primary) {
                try {
                    return invokePlatformProvider(secondary, prompt, preferredPlatformModel);
                } catch (Exception e2) {
                    log.warn("Secondary provider {} failed: {}. Retrying primary...", secondaryName, e2.getMessage());
                }
            }
            try {
                return invokePlatformProvider(primary, prompt, preferredPlatformModel);
            } catch (Exception e3) {
                log.error("All AI providers failed. Queueing request.");
                queueFailedTask(prompt, user, taskType);
                throw new AIServiceException("AI service temporarily unavailable. Your request has been queued.");
            }
        }
    }

    private String invokePlatformProvider(AIProvider provider, String prompt, String preferredPlatformModel) throws Exception {
        if (preferredPlatformModel != null && provider instanceof OpenRouterProvider openRouter) {
            return openRouter.complete(prompt, preferredPlatformModel);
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
     * @brief Resolves custom BYOK provider configured for the user if available.
     * @param user User requesting AI generation.
     * @return Optional containing AIProvider, or empty if standard system keys are to be used.
     */
    private Optional<AIProvider> getUserCustomProvider(User user) {
        if (user == null || user.getId() == null) {
            return Optional.empty();
        }
        List<ApiKey> keys = apiKeyRepository.findAllByUserId(user.getId());
        if (keys.isEmpty()) {
            return Optional.empty();
        }

        com.linguaoptima.api.domain.enums.AIProvider preferred = user.getPreferredProvider();
        ApiKey key;
        if (preferred != null) {
            key = keys.stream()
                .filter(k -> k.getProvider() == preferred)
                .findFirst()
                .orElse(null);
            if (key == null) {
                return Optional.empty();
            }
        } else {
            key = keys.get(0);
        }
        String decryptedKey = encryptionService.decrypt(key.getEncryptedKey());
        String modelName = Optional.ofNullable(user.getPreferredModel()).orElse(key.getModelName());

        return switch (key.getProvider()) {
            case GROQ -> Optional.of((AIProvider) new GroqProvider(decryptedKey, groqBaseUrl, modelName, restTemplate, objectMapper));
            case GEMINI -> Optional.of((AIProvider) new GeminiProvider(decryptedKey, geminiBaseUrl, modelName, restTemplate, objectMapper));
            case OPENAI -> Optional.of((AIProvider) new OpenAIProvider(decryptedKey, openaiBaseUrl, modelName, restTemplate, objectMapper));
            case ANTHROPIC -> Optional.of((AIProvider) new AnthropicProvider(decryptedKey, anthropicBaseUrl, modelName, restTemplate, objectMapper));
            case DEEPSEEK -> Optional.of((AIProvider) new DeepSeekProvider(decryptedKey, deepseekBaseUrl, modelName, restTemplate, objectMapper));
            case QWEN -> Optional.of((AIProvider) new QwenProvider(decryptedKey, qwenBaseUrl, modelName, restTemplate, objectMapper));
            case KIMI -> Optional.of((AIProvider) new KimiProvider(decryptedKey, kimiBaseUrl, modelName, restTemplate, objectMapper));
            case ZAI -> Optional.of((AIProvider) new ZaiProvider(decryptedKey, zaiBaseUrl, modelName, restTemplate, objectMapper));
            case OPENROUTER -> Optional.of((AIProvider) new OpenRouterProvider(decryptedKey, openrouterBaseUrl, modelName, restTemplate, objectMapper));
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

