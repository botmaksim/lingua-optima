/**
 * @file AIProvidersTest.java
 * @brief Unit and slice test suite for AIProviders.
 */
package com.linguaoptima.api.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @brief Unit and slice test suite for AIProviders.
 */
@ExtendWith(MockitoExtension.class)
class AIProvidersTest {

    @Mock
    private RestTemplate restTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * @brief Verifies unit test scenario: groq provider success.
     */
    @Test
    void testGroqProviderSuccess() throws Exception {
        GroqProvider provider = new GroqProvider("groq-key", restTemplate, objectMapper);
        assertEquals("GROQ", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"Groq response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Groq response", res);
    }

    /**
     * @brief Verifies unit test scenario: groq provider http error throws.
     */
    @Test
    void testGroqProviderHttpErrorThrows() {
        GroqProvider provider = new GroqProvider("groq-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(HttpStatus.TOO_MANY_REQUESTS));

        assertThrows(RuntimeException.class, () -> provider.complete("hello"));
    }

    /**
     * @brief Verifies unit test scenario: groq provider missing or blank key throws.
     */
    @Test
    void testGroqProviderMissingKeyThrows() {
        GroqProvider providerNull = new GroqProvider(null, restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> providerNull.complete("hello"));

        GroqProvider providerBlank = new GroqProvider("   ", restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> providerBlank.complete("hello"));
    }

    /**
     * @brief Verifies unit test scenario: gemini provider missing or blank key throws.
     */
    @Test
    void testGeminiProviderMissingKeyThrows() {
        GeminiProvider providerNull = new GeminiProvider(null, restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> providerNull.complete("hello"));

        GeminiProvider providerBlank = new GeminiProvider("   ", restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> providerBlank.complete("hello"));
    }

    /**
     * @brief Verifies unit test scenario: gemini provider invalid api key aborts fallback loop.
     */
    @Test
    void testGeminiProviderInvalidApiKeyAbortsFallback() {
        GeminiProvider provider = new GeminiProvider("gemini-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("API_KEY_INVALID: Key is invalid"));

        assertThrows(RuntimeException.class, () -> provider.complete("hello"));
        org.mockito.Mockito.verify(restTemplate, org.mockito.Mockito.times(1))
            .exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class));
    }

    /**
     * @brief Verifies unit test scenario: gemini provider permission denied / billing required aborts fallback loop immediately.
     */
    @Test
    void testGeminiProviderPermissionDeniedAbortsFallback() {
        GeminiProvider provider = new GeminiProvider("gemini-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("PERMISSION_DENIED: billing required to upgrade"));

        assertThrows(RuntimeException.class, () -> provider.complete("hello"));
        org.mockito.Mockito.verify(restTemplate, org.mockito.Mockito.times(1))
            .exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class));
    }

    /**
     * @brief Verifies unit test scenario: gemini provider success.
     */
    @Test
    void testGeminiProviderSuccess() throws Exception {
        GeminiProvider provider = new GeminiProvider("gemini-key", restTemplate, objectMapper);
        assertEquals("GEMINI", provider.getProviderName());

        String json = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Gemini response\"}]}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Gemini response", res);

        String overrideRes = provider.complete("hello", "gemini-3.8-flash");
        assertEquals("Gemini response", overrideRes);
        org.mockito.Mockito.verify(restTemplate).exchange(
            contains("/models/gemini-3.8-flash:generateContent"),
            eq(HttpMethod.POST),
            any(HttpEntity.class),
            eq(String.class)
        );

        GeminiProvider blankModel = new GeminiProvider("gemini-key", "https://generativelanguage.googleapis.com", "  ", restTemplate, objectMapper);
        assertEquals("Gemini response", blankModel.complete("hello", "  "));
    }

    /**
     * @brief Verifies unit test scenario: gemini provider fallback on model failure.
     */
    @Test
    void testGeminiProviderFallbackOnModelFailure() throws Exception {
        GeminiProvider provider = new GeminiProvider("gemini-key", "https://generativelanguage.googleapis.com", "gemini-3.6-flash", restTemplate, objectMapper);
        assertEquals("GEMINI", provider.getProviderName());

        String json = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Fallback response\"}]}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("First model 429 quota"))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Fallback response", res);

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException())
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));
        String resNullMsg = provider.complete("hello");
        assertEquals("Fallback response", resNullMsg);
    }

    /**
     * @brief Verifies unit test scenario: gemini provider all models exception throws.
     */
    @Test
    void testGeminiProviderAllModelsExceptionThrows() {
        GeminiProvider provider = new GeminiProvider("gemini-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("All models fail"));

        assertThrows(RuntimeException.class, () -> provider.complete("hello"));
    }

    /**
     * @brief Verifies unit test scenario: open aiprovider success.
     */
    @Test
    void testOpenAIProviderSuccess() throws Exception {
        OpenAIProvider provider = new OpenAIProvider("openai-key", restTemplate, objectMapper);
        assertEquals("OPENAI", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"OpenAI response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("OpenAI response", res);
    }

    /**
     * @brief Verifies unit test scenario: anthropic provider success.
     */
    @Test
    void testAnthropicProviderSuccess() throws Exception {
        AnthropicProvider provider = new AnthropicProvider("claude-key", restTemplate, objectMapper);
        assertEquals("ANTHROPIC", provider.getProviderName());

        String json = "{\"content\":[{\"text\":\"Claude response\"}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Claude response", res);
    }

    /**
     * @brief Verifies unit test scenario: deepseek provider success.
     */
    @Test
    void testDeepSeekProviderSuccess() throws Exception {
        DeepSeekProvider provider = new DeepSeekProvider("deepseek-key", restTemplate, objectMapper);
        assertEquals("DEEPSEEK", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"DeepSeek response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("DeepSeek response", res);
    }

    /**
     * @brief Verifies unit test scenario: qwen provider success.
     */
    @Test
    void testQwenProviderSuccess() throws Exception {
        QwenProvider provider = new QwenProvider("qwen-key", restTemplate, objectMapper);
        assertEquals("QWEN", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"Qwen response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Qwen response", res);
    }

    /**
     * @brief Verifies unit test scenario: kimi provider success.
     */
    @Test
    void testKimiProviderSuccess() throws Exception {
        KimiProvider provider = new KimiProvider("kimi-key", restTemplate, objectMapper);
        assertEquals("KIMI", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"Kimi response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Kimi response", res);
    }

    /**
     * @brief Verifies unit test scenario: zai provider success.
     */
    @Test
    void testZaiProviderSuccess() throws Exception {
        ZaiProvider provider = new ZaiProvider("zai-key", restTemplate, objectMapper);
        assertEquals("ZAI", provider.getProviderName());

        String json = "{\"choices\":[{\"message\":{\"content\":\"Zai response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("Zai response", res);
    }

    /**
     * @brief Verifies unit test scenario: openrouter provider success.
     */
    @Test
    void testOpenRouterProviderSuccess() throws Exception {
        OpenRouterProvider provider = new OpenRouterProvider("openrouter-key", "https://openrouter.ai/api/v1", "nvidia/nemotron-3.5-lightning:free", restTemplate, objectMapper);
        assertEquals("OPENROUTER", provider.getProviderName());
        assertTrue(provider.isConfigured());

        String json = "{\"choices\":[{\"message\":{\"content\":\"OpenRouter response\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(json, HttpStatus.OK));

        String res = provider.complete("hello");
        assertEquals("OpenRouter response", res);
    }

    /**
     * @brief Verifies unit test scenario: openrouter provider constructors and edge cases.
     */
    @Test
    void testOpenRouterProviderConstructors() {
        OpenRouterProvider p1 = new OpenRouterProvider("key", "https://openrouter.ai/api/v1", restTemplate, objectMapper);
        OpenRouterProvider p2 = new OpenRouterProvider("key", restTemplate, objectMapper);
        OpenRouterProvider p3 = new OpenRouterProvider(restTemplate, objectMapper);
        OpenRouterProvider p4 = new OpenRouterProvider("key", "https://openrouter.ai/api/v1", "", restTemplate, objectMapper);

        assertEquals("OPENROUTER", p1.getProviderName());
        assertEquals("OPENROUTER", p2.getProviderName());
        assertFalse(p3.isConfigured());
        assertEquals("OPENROUTER", p4.getProviderName());

        OpenRouterProvider blankKey = new OpenRouterProvider("", restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> blankKey.complete("hi"));
    }

    /**
     * @brief Verifies unit test scenario: default constructors and non-2xx HTTP error branches.
     */
    @Test
    void testProvidersDefaultConstructorsAndHttpErrors() {
        GroqProvider groq = new GroqProvider("groq-key", restTemplate, objectMapper);
        GeminiProvider gemini = new GeminiProvider("gemini-key", restTemplate, objectMapper);
        OpenAIProvider openai = new OpenAIProvider(restTemplate, objectMapper);
        AnthropicProvider anthropic = new AnthropicProvider(restTemplate, objectMapper);
        DeepSeekProvider deepseek = new DeepSeekProvider(restTemplate, objectMapper);
        QwenProvider qwen = new QwenProvider(restTemplate, objectMapper);
        KimiProvider kimi = new KimiProvider(restTemplate, objectMapper);
        ZaiProvider zai = new ZaiProvider(restTemplate, objectMapper);
        OpenRouterProvider openrouter = new OpenRouterProvider("key", restTemplate, objectMapper);
        ZaiProvider zaiExplicit = new ZaiProvider("key", "https://open.bigmodel.cn/api/paas/v4", "glm-5", restTemplate, objectMapper);
        assertEquals("ZAI", zaiExplicit.getProviderName());

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(HttpStatus.BAD_GATEWAY));

        assertThrows(RuntimeException.class, () -> gemini.complete("prompt"));
        assertThrows(RuntimeException.class, () -> openai.complete("prompt"));
        assertThrows(RuntimeException.class, () -> anthropic.complete("prompt"));
        assertThrows(RuntimeException.class, () -> deepseek.complete("prompt"));
        assertThrows(RuntimeException.class, () -> qwen.complete("prompt"));
        assertThrows(RuntimeException.class, () -> kimi.complete("prompt"));
        assertThrows(RuntimeException.class, () -> zai.complete("prompt"));
        assertThrows(RuntimeException.class, () -> openrouter.complete("prompt"));

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(null, HttpStatus.OK));

        assertThrows(RuntimeException.class, () -> groq.complete("prompt"));
        assertThrows(RuntimeException.class, () -> gemini.complete("prompt"));
        assertThrows(RuntimeException.class, () -> openai.complete("prompt"));
        assertThrows(RuntimeException.class, () -> anthropic.complete("prompt"));
        assertThrows(RuntimeException.class, () -> deepseek.complete("prompt"));
        assertThrows(RuntimeException.class, () -> qwen.complete("prompt"));
        assertThrows(RuntimeException.class, () -> kimi.complete("prompt"));
        assertThrows(RuntimeException.class, () -> zai.complete("prompt"));
        assertThrows(RuntimeException.class, () -> openrouter.complete("prompt"));
    }

    /**
     * @brief Verifies isConfigured logic for GroqProvider, GeminiProvider, and AIProvider default.
     */
    @Test
    void testProviders_isConfigured() {
        AIProvider defaultProvider = new AIProvider() {
            @Override
            public String complete(String prompt) { return "ok"; }
            @Override
            public String getProviderName() { return "TEST"; }
        };
        assertTrue(defaultProvider.isConfigured());

        GroqProvider validGroq = new GroqProvider("valid-key", restTemplate, objectMapper);
        assertTrue(validGroq.isConfigured());
        GroqProvider nullGroq = new GroqProvider(null, restTemplate, objectMapper);
        assertFalse(nullGroq.isConfigured());
        GroqProvider blankGroq = new GroqProvider("   ", restTemplate, objectMapper);
        assertFalse(blankGroq.isConfigured());
        GroqProvider mockGroq = new GroqProvider("some-mock-key", restTemplate, objectMapper);
        assertFalse(mockGroq.isConfigured());
        GroqProvider dummyGroq = new GroqProvider("dummy-key", restTemplate, objectMapper);
        assertFalse(dummyGroq.isConfigured());

        GeminiProvider validGemini = new GeminiProvider("valid-key", restTemplate, objectMapper);
        assertTrue(validGemini.isConfigured());
        GeminiProvider nullGemini = new GeminiProvider(null, restTemplate, objectMapper);
        assertFalse(nullGemini.isConfigured());
        GeminiProvider blankGemini = new GeminiProvider("   ", restTemplate, objectMapper);
        assertFalse(blankGemini.isConfigured());
        GeminiProvider mockGemini = new GeminiProvider("my-mock-key", restTemplate, objectMapper);
        assertFalse(mockGemini.isConfigured());
        GeminiProvider dummyGemini = new GeminiProvider("dummy-gemini", restTemplate, objectMapper);
        assertFalse(dummyGemini.isConfigured());

        OpenRouterProvider validOpenRouter = new OpenRouterProvider("valid-key", restTemplate, objectMapper);
        assertTrue(validOpenRouter.isConfigured());
        OpenRouterProvider nullOpenRouter = new OpenRouterProvider(null, restTemplate, objectMapper);
        assertFalse(nullOpenRouter.isConfigured());
        OpenRouterProvider blankOpenRouter = new OpenRouterProvider("   ", restTemplate, objectMapper);
        assertFalse(blankOpenRouter.isConfigured());
        OpenRouterProvider mockOpenRouter = new OpenRouterProvider("my-mock-key", restTemplate, objectMapper);
        assertFalse(mockOpenRouter.isConfigured());
        OpenRouterProvider dummyOpenRouter = new OpenRouterProvider("dummy-openrouter", restTemplate, objectMapper);
        assertFalse(dummyOpenRouter.isConfigured());

        AnthropicProvider validAnthropic = new AnthropicProvider("valid-claude-key", restTemplate, objectMapper);
        assertTrue(validAnthropic.isConfigured());
        AnthropicProvider nullAnthropic = new AnthropicProvider(null, restTemplate, objectMapper);
        assertFalse(nullAnthropic.isConfigured());
        AnthropicProvider mockAnthropic = new AnthropicProvider("mock-claude-key", restTemplate, objectMapper);
        assertFalse(mockAnthropic.isConfigured());
        AnthropicProvider dummyAnthropic = new AnthropicProvider(restTemplate, objectMapper);
        assertFalse(dummyAnthropic.isConfigured());
    }

    @Test
    void testProviderMalformedJsonAndEdgeErrorPayloads() {
        OpenRouterProvider openRouter = new OpenRouterProvider("valid-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"error\":{\"message\":\"rate limit\"}}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> openRouter.complete("prompt", "baidu/ernie-5.0:free"));

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"choices\":[]}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> openRouter.complete("prompt"));

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"choices\":[{\"message\":{}}]}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> openRouter.complete("prompt"));

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"choices\":[{\"message\":{\"content\":\"   \"}}]}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> openRouter.complete("prompt"));

        AnthropicProvider blankAnthropic = new AnthropicProvider("   ", restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> blankAnthropic.complete("prompt"));
        AnthropicProvider anthropic = new AnthropicProvider("valid-claude-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"content\":[]}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> anthropic.complete("prompt"));

        GeminiProvider gemini = new GeminiProvider("valid-gemini-key", restTemplate, objectMapper);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>("{\"candidates\":[]}", HttpStatus.OK));
        assertThrows(RuntimeException.class, () -> gemini.complete("prompt"));
    }

    /**
     * @brief Verifies OpenRouter reasoning minimization payload, free-model cascade fallback, and auth short-circuiting.
     */
    @Test
    void testOpenRouterReasoningMinimizationAndFallback() throws Exception {
        OpenRouterProvider openRouter = new OpenRouterProvider(
            "or-key",
            "https://openrouter.ai/api/v1",
            "nvidia/nemotron-3.5-lightning:free",
            restTemplate,
            objectMapper
        );

        String okJson = "{\"choices\":[{\"message\":{\"content\":\"Fast OpenRouter JSON\"}}]}";
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("503 upstream timeout"))
            .thenReturn(new ResponseEntity<>(okJson, HttpStatus.OK));

        String cascaded = openRouter.complete("prompt");
        assertEquals("Fast OpenRouter JSON", cascaded);

        ArgumentCaptor<HttpEntity> entityCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate, times(2)).exchange(anyString(), eq(HttpMethod.POST), entityCaptor.capture(), eq(String.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> firstBody = (Map<String, Object>) entityCaptor.getAllValues().get(0).getBody();
        @SuppressWarnings("unchecked")
        Map<String, Object> secondBody = (Map<String, Object>) entityCaptor.getAllValues().get(1).getBody();
        assertEquals("nvidia/nemotron-3.5-lightning:free", firstBody.get("model"));
        assertEquals(Map.of("effort", "none", "exclude", true), firstBody.get("reasoning"));
        assertEquals(4096, firstBody.get("max_tokens"));
        assertEquals("google/gemma-4-26b-a4b-it:free", secondBody.get("model"));

        reset(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("400 Unsupported reasoning effort"))
            .thenReturn(new ResponseEntity<>(okJson, HttpStatus.OK));
        assertEquals("Fast OpenRouter JSON", openRouter.complete("prompt", "openrouter/free"));

        reset(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("400 Invalid effort parameter"))
            .thenThrow(new RuntimeException("502 Bad Gateway"))
            .thenReturn(new ResponseEntity<>(okJson, HttpStatus.OK));
        assertEquals("Fast OpenRouter JSON", openRouter.complete("prompt"));

        reset(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenReturn(new ResponseEntity<>(okJson, HttpStatus.OK));
        assertEquals("Fast OpenRouter JSON", openRouter.complete("prompt", "deepseek/deepseek-r1:free"));
        ArgumentCaptor<HttpEntity> reasoningCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(anyString(), eq(HttpMethod.POST), reasoningCaptor.capture(), eq(String.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> r1Body = (Map<String, Object>) reasoningCaptor.getValue().getBody();
        assertNull(r1Body.get("reasoning"));

        reset(restTemplate);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
            .thenThrow(new RuntimeException("401 Unauthorized"));
        assertThrows(RuntimeException.class, () -> openRouter.complete("prompt", "openai/gpt-4.1"));
        verify(restTemplate, times(1)).exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class));

        OpenRouterProvider emptyKey = new OpenRouterProvider("", "https://openrouter.ai/api/v1", "openai/gpt-4.1", restTemplate, objectMapper);
        assertThrows(IllegalStateException.class, () -> emptyKey.complete("prompt"));
    }
}

