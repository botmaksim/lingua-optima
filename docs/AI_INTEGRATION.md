# Lingua Optima: AI Integration Documentation

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

This document describes the artificial intelligence and OCR integration architecture for the Lingua Optima educational platform.

## Context
The platform leverages external AI APIs. We do not use self-hosted models or fine-tuning ($0 infrastructure budget).

## AI Provider Strategy
- **Platform Default (OpenRouter Free Tier):** All platform generation and evaluation calls default to **OpenRouter** (`OpenRouterProvider`, default `nvidia/nemotron-3.5-lightning:free` with `reasoning: { effort: "none", exclude: true }`, `35s` end-to-end `JdkClientHttpRequestFactory` timeout, and fast fallback to `google/gemma-4-26b-a4b-it:free` / `openrouter/free`), honoring `user.getPreferredModel()` and falling back gracefully to **Groq** (`GroqProvider`) and **Google Gemini** (`GeminiProvider`).
- **Secondary Fallback Chain:** Groq (`qwen/qwen3.8-27b`, `llama-3.3-70b-versatile`) and Google Gemini (`gemini-3.5-flash`), routed directly or via Cloudflare Edge proxy.
- **OCR:** Tesseract via `tess4j` (local in-memory zero-retention execution inside Java container).
- **User's own key & Per-Task Provider + Model Selection (BYOK + Live Vendor Sync):** Supports **9 distinct providers** and live models synced from official vendor documentation via `https://ai-proxy.mybsu.online/models/:provider`:
  - **Aggregator & Western Providers:**
    - **OpenRouter:** `nvidia/nemotron-3.5-lightning:free` and curated OpenRouter catalog models.
    - **Google Gemini:** `gemini-3.8-flash`, `gemini-3.8-live-extended-thinking`, `gemini-3.8-live`, `gemini-3.7-flash`, `gemini-3.6-flash`, `gemini-3.5-flash`, `gemini-3.1-pro-preview`, `gemini-2.5-pro`, `gemini-2.5-flash`.
    - **OpenAI:** `gpt-6-astra`, `gpt-6.1-sol`, `gpt-6-luna`, `gpt-5.6-sol`, `gpt-5.6-luna`, `o4-mini`, `o3`.
    - **Anthropic Claude:** `claude-fable-5-1`, `claude-opus-5-5`, `claude-sonnet-5-5`, `claude-haiku-5-5`, `claude-opus-5`, `claude-sonnet-5`, `claude-sonnet-4-6`.
    - **Groq LPU Cloud:** `qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b`, `qwen/qwen3.6-27b`, `meta-llama/llama-4-maverick-17b-128e-instruct`, `meta-llama/llama-4-scout-17b-16e-instruct`, `moonshotai/kimi-k2-instruct`, `llama-3.3-70b-versatile`.
  - **Chinese Providers (No Geo-blocks for RU/BY):**
    - **Z.ai (Zhipu GLM-5):** `glm-5` flagship reasoning and language generation via OpenAI-compatible API.
    - **DeepSeek:** `deepseek-flash` (DeepSeek V4.1 Flash, 1M context), `deepseek-v4-pro` (DeepSeek V4 Pro, 1M reasoning), `deepseek-chat`, `deepseek-reasoner`.
    - **Alibaba Qwen (DashScope):** `qwen3.8-max`, `qwen3.8-flash`, `qwen3.8-omni-flash`, `qwen3.8-27b`, `qwen3.7-max`, `qwen3.7-plus`, `qwen3.6-plus`, `qwen-max`.
    - **Moonshot Kimi:** `kimi-k3` (2.8T Flagship, 1M context), `kimi-k2.7-code` (256K reasoning), `kimi-k2.7-code-highspeed` (180 tok/s), `kimi-k2.6`.

---

## 1. Cloudflare Edge Reverse-Proxy & Live Vendor Model Sync Architecture

To guarantee high availability, bypass regional geo-blocking (e.g. Cloudflare GeoIP blocks affecting Groq in certain countries or host IP restrictions on OpenAI/Anthropic), and dynamically discover newly released models from official company documentation (`ai.google.dev`, `console.groq.com`, `docs.anthropic.com`, `api-docs.deepseek.com`, etc.), Lingua Optima integrates a **dedicated Cloudflare Worker reverse-proxy** (`cloudflare-proxy/worker.js` bound to `https://ai-proxy.mybsu.online` and `https://lingua-optima-ai-proxy.maksimmon2008.workers.dev`).

### Proxy Routing Table

| Local Provider Route | Upstream Provider API / Function | .env Parameter | Default Value |
| :--- | :--- | :--- | :--- |
| `https://ai-proxy.mybsu.online/models/:provider` | Live vendor docs scraper (`ai.google.dev`, `console.groq.com`, `docs.anthropic.com`, etc.) | `AI_PROXY_MODELS_ENDPOINT` | `https://ai-proxy.mybsu.online/models` |
| `https://ai-proxy.mybsu.online/groq/*` | `https://api.groq.com/*` | `GROQ_BASE_URL` | `https://ai-proxy.mybsu.online/groq/openai/v1` |
| `https://ai-proxy.mybsu.online/gemini/*` | `https://generativelanguage.googleapis.com/*` | `GEMINI_BASE_URL` | `https://ai-proxy.mybsu.online/gemini` |
| `https://ai-proxy.mybsu.online/openai/*` | `https://api.openai.com/*` | `OPENAI_BASE_URL` | `https://ai-proxy.mybsu.online/openai/v1` |
| `https://ai-proxy.mybsu.online/anthropic/*` | `https://api.anthropic.com/*` | `ANTHROPIC_BASE_URL` | `https://ai-proxy.mybsu.online/anthropic/v1` |
| `https://ai-proxy.mybsu.online/deepseek/*` | `https://api.deepseek.com/*` | `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` |
| `https://ai-proxy.mybsu.online/qwen/*` | `https://dashscope-intl.aliyuncs.com/*` | `QWEN_BASE_URL` | `https://dashscope-intl.aliyuncs.com/compatible-mode/v1` |
| `https://ai-proxy.mybsu.online/kimi/*` | `https://api.moonshot.cn/*` | `KIMI_BASE_URL` | `https://api.moonshot.cn/v1` |
| `https://ai-proxy.mybsu.online/zai/*` | `https://open.bigmodel.cn/*` | `ZAI_BASE_URL` | Cloudflare Edge proxy for Z.ai GLM-5 |

### Proxy Topology & Security Mechanics

1. **Origin IP & Country Header Sanitization:** The Cloudflare Worker explicitly strips all `cf-*` (including `cf-ipcountry`, `cf-connecting-ip`, `cf-ray`), `x-forwarded-*`, `x-real-ip`, `true-client-ip`, `x-client-ip`, `forwarded`, `via`, `cookie`, and `host` headers before forwarding upstream.
2. **Targeted US Placement (`aws:us-east-1`):** `lingua-optima-ai-proxy` runs with Cloudflare Workers Targeted Placement pinned to `aws:us-east-1` (`cf-placement: remote-IAD`) so outbound upstream inference calls originate from a supported US region even when the backend host sits in geo-restricted regions regardless of user client VPN state.
3. **Automatic Geo-Block Retry in `AIBrokerService`:** If a direct custom BYOK call returns a `403 unsupported_country_region_territory` or region-restriction error (for example when `.env` overrides omit the proxy URL), `AIBrokerService` automatically retries that exact call through `app.ai.proxy-base-url` (`https://ai-proxy.mybsu.online`).
4. **Live Vendor Docs Scraping (`/models/:provider`):** Fetches official model documentation pages with Cloudflare Edge caching (`cacheTtl: 3600`) and merges newly released model IDs into the catalog.
5. **Zero Retention:** The proxy does not log request payloads or API keys; transactions stream ephemerally through RAM.

```mermaid
flowchart LR
    subgraph Host["Backend Server (Any Region / Localhost / VPS)"]
        Backend["Spring Boot Backend<br/>(AIBrokerService)"]
    end

    subgraph Edge["Cloudflare Edge Network"]
        Worker["Cloudflare Worker<br/>ai-proxy.mybsu.online<br/>(worker.js)"]
    end

    subgraph Upstream["Target AI Services"]
        Groq["Groq API<br/>api.groq.com"]
        Gemini["Google Gemini<br/>googleapis.com"]
        OpenAI["OpenAI<br/>api.openai.com"]
        Claude["Anthropic<br/>api.anthropic.com"]
        DeepSeek["DeepSeek API<br/>api.deepseek.com"]
        Qwen["Alibaba Qwen<br/>dashscope.aliyuncs.com"]
        Kimi["Moonshot Kimi<br/>api.moonshot.cn"]
    end

    Backend -->|"HTTPS (GROQ_BASE_URL)"| Worker
    Backend -.->|"Direct HTTPS (No Block)"| DeepSeek
    Worker -->|"US/EU Egress IP"| Groq
    Worker -->|"US/EU Egress IP"| OpenAI
    Worker -->|"US/EU Egress IP"| Claude
    Worker -->|"US/EU Egress IP"| Gemini
    Worker -->|"Optional Edge Proxy"| Qwen
    Worker -->|"Optional Edge Proxy"| Kimi
```

---

## 2. AIBrokerService Architecture

The central component for interacting with Large Language Models is `AIBrokerService`. It relies on the `AIProvider` interface exposing `complete(String prompt): String` and `isConfigured(): boolean`. All 7 OpenAI-compatible chat-completions providers (`OpenRouterProvider`, `ZaiProvider`, `GroqProvider`, `OpenAIProvider`, `DeepSeekProvider`, `QwenProvider`, and `KimiProvider`) extend a unified `AbstractOpenAICompatibleProvider` base class providing blank-key validation, header customization, safe response JSON traversal, and per-request model overrides; `GeminiProvider` and `AnthropicProvider` implement their native REST contracts (`9 providers` total).

**Provider & Model Selection Logic:**
1. Did the user select a specific provider (`preferredProvider`) with a matching stored BYOK key? → Decrypt that exact provider's key with AES-256-GCM in memory and run with `preferredModel` (or key/provider default). Selecting `OPENROUTER` (or any provider without a personal key) does **not** misroute to an unrelated BYOK key.
2. Otherwise (or in Platform mode) → Route to the system default provider (**OpenRouter** `nvidia/nemotron-3.5-lightning:free` with reasoning minimization + Gemma 4 free fallback, honoring `user.getPreferredModel()`), falling back via `executeAiCall` to **Groq** and **Google Gemini** if unavailable (with a 25s elapsed guard before skipping slow primary retries).

```mermaid
classDiagram
    class AIBrokerService {
        +generateTaskContent(String prompt, User user) String
        +scoreEssay(String essay, User user) String
        +checkGrammar(String text, User user) String
        -executeAiCall(String prompt, User user) String
        -getUserCustomProvider(User user) Optional~AIProvider~
    }
    
    class AIProvider {
        <<interface>>
        +complete(String prompt) String
        +isConfigured() boolean
        +getProviderName() String
    }

    class AbstractOpenAICompatibleProvider {
        <<abstract>>
        #complete(String prompt, String modelOverride) String
        +isConfigured() boolean
    }
    
    AIBrokerService --> AIProvider
    AbstractOpenAICompatibleProvider ..|> AIProvider
    OpenRouterProvider --|> AbstractOpenAICompatibleProvider
    ZaiProvider --|> AbstractOpenAICompatibleProvider
    GroqProvider --|> AbstractOpenAICompatibleProvider
    OpenAIProvider --|> AbstractOpenAICompatibleProvider
    DeepSeekProvider --|> AbstractOpenAICompatibleProvider
    QwenProvider --|> AbstractOpenAICompatibleProvider
    KimiProvider --|> AbstractOpenAICompatibleProvider
    GeminiProvider ..|> AIProvider
    AnthropicProvider ..|> AIProvider
```

---

## 2. Fallback Chain (Resilience Pipeline)

A multi-tiered resilience architecture guarantees high availability across free-tier API quotas and upstream traffic spikes:

### 2.1 Provider-Level Fallback Sequence
- **Platform Default Generation & Evaluation:** Primary provider (`OpenRouterProvider` / `nvidia/nemotron-3.5-lightning:free` with `reasoning.effort="none"` & `google/gemma-4-26b-a4b-it:free` fallback) → secondary fallbacks (`GroqProvider` and `GeminiProvider`) → quick retry (skipped if elapsed `> 25s` to avoid Cloudflare `100s` proxy timeouts) → database queue (`pending_ai_tasks`).
- **BYOK Calls:** Strictly invoke the user's selected provider with their decrypted key; selecting `OPENROUTER` or `GEMINI` without a saved personal key routes directly to Platform AI rather than misrouting to another saved BYOK key.
- **All Providers Exhausted:** If third-party APIs return HTTP 429 (quota exceeded) or 503 (high upstream demand), the request is persisted in PostgreSQL (`pending_ai_tasks` with status `QUEUED`) and translated by `GlobalExceptionHandler` to HTTP 503 `AI_SERVICE_UNAVAILABLE`.
- **Frontend Waiting & Queue UX:**
  - **In-Flight Banner:** During the 5–25s LLM evaluation cycle, an animated status banner informs the student of model progress (`{provider} · {modelName}`), expected latency, and automatic failover.
  - **Queue / High Demand Banner:** On HTTP 503 or quota limits, students receive an informative queue banner with one-click **Retry**, an option to instantly switch to high-availability `google/gemma-4-26b-a4b-it:free`, or configure a personal **BYOK** key in `/profile`.

### 2.2 Model-Level Fallback Chain (GeminiProvider)
When Google Gemini is called, `GeminiProvider` steps through an optimized cascade:
1. Configured / Requested model (e.g. `gemini-3.8-flash`).
2. `gemini-3.5-flash-lite` (High-availability Lite tier, generous rate limits, <1.5s latency).
3. `gemini-3.1-flash-lite` (Ultra-fast backup Lite model).
4. `gemini-3.6-flash` (Production stable).
5. `gemini-3.5-flash` (Balanced fallback).

```mermaid
sequenceDiagram
    participant Client
    participant AIBrokerService
    participant GroqAPI
    participant GeminiAPI
    participant Database
    
    Client->>AIBrokerService: Request generation (shows in-flight banner)
    AIBrokerService->>GroqAPI: complete(prompt)
    alt Groq Error (429/5xx)
        GroqAPI-->>AIBrokerService: Error
        AIBrokerService->>GeminiAPI: complete(prompt) [tries requested -> gemini-3.5-flash-lite -> gemini-3.1-flash-lite]
        alt Gemini Error
            GeminiAPI-->>AIBrokerService: Error
            AIBrokerService->>AIBrokerService: wait 60s
            AIBrokerService->>GroqAPI: retry complete(prompt)
            alt Retry Error
                GroqAPI-->>AIBrokerService: Error
                AIBrokerService->>Database: insert into pending_ai_tasks
                AIBrokerService-->>Client: 503 Service Unavailable ("Request queued, high demand")
                Client-->>Client: Renders Queue & Retry banner (Switch to Lite / BYOK)
            else Retry Success
                GroqAPI-->>AIBrokerService: Success
                AIBrokerService-->>Client: 200 OK
            end
        else Gemini Success
            GeminiAPI-->>AIBrokerService: Success
            AIBrokerService-->>Client: 200 OK
        end
    else Groq Success
        GroqAPI-->>AIBrokerService: Success
        AIBrokerService-->>Client: 200 OK
    end
```

---

## 3. Prompt Templates & Content Sanitization

Exact structured prompt templates used across AI evaluation workflows.

### Task Generation (Grammar Exercises: MCQ / Gap-Fill)
```json
{
  "system": "You are an expert English teacher creating targeted exercises.",
  "prompt": "Generate an English grammar exercise based on the following parameters:\n- CEFR Level: {cefrLevel}\n- Grammar Topic: {grammarTopic}\n- Domain/Context: {domain}\n- Task Type: {taskType}\n- Difficulty: {difficulty}\n- Number of Questions: {numberOfQuestions}\n\nReturn ONLY a valid JSON object with the following structure:\n{\n  \"content\": \"Natural reading passage or context...\",\n  \"questions\": [ { \"id\": 1, \"text\": \"...\", \"options\": [\"a\", \"b\", \"c\", \"d\"], \"correctAnswer\": \"a\" } ],\n  \"answerKey\": [ { \"questionId\": 1, \"correctOption\": \"a\", \"explanation\": \"...\" } ]\n}"
}
```

### Essay Assignment Generation (`TaskType.ESSAY`)
To avoid models mistakenly returning gap-fill grammar blanks or multiple-choice questions for writing assignments, `PromptTemplates.buildTaskGenerationPrompt` routes `ESSAY` tasks to a dedicated prompt contract:
```json
{
  "system": "You are an expert English teacher creating targeted exercises.",
  "prompt": "Generate an English essay writing assignment and prompt based on the following parameters:\n- CEFR Level: {cefrLevel}\n- Topic/Focus: {grammarTopic}\n- Domain/Context: {domain}\n- Target Difficulty: {difficulty}\n\nCRITICAL REQUIREMENTS:\n1. This is an open-ended ESSAY writing assignment, NOT a multiple-choice or gap-fill exercise.\n2. Do NOT include numbered blanks, bracketed options, or multiple-choice choices in the text.\n3. The \"content\" field must contain a rich, student-facing essay topic with background context, debate perspectives, and instructions to compose an essay of at least 250 words.\n4. The \"questions\" array must contain 2 to 4 guiding discussion prompts (options: []).\n\nReturn ONLY a valid JSON object:\n{\n  \"content\": \"A detailed background scenario and clear essay task instructions...\",\n  \"questions\": [ { \"id\": 1, \"text\": \"Guiding question...\", \"options\": [], \"correctAnswer\": \"Open-ended essay response\" } ],\n  \"answerKey\": []\n}"
}
```

#### Multi-Tiered Essay Content Sanitization
If an upstream AI model outputs exercise-like text for an essay assignment, Lingua Optima's safety layers intercept it:
1. **Backend Sanitization (`TaskService.sanitizeTaskContent`):** Inspects incoming content with `isExerciseLikeForEssay()`. If phrases like `"numbered blank"`, `"choose the correct"`, or `"fill in the blanks"` are detected, the system replaces it with clean pedagogical instructions: `"Write an essay discussing {topic} in relation to {domain}. Present clear arguments and relevant examples to support your viewpoint."`
2. **Frontend Sanitization (`textSanitizer.sanitizeTaskContent`):** Detects internal prompt leak patterns and replaces malformed text with student-friendly fallbacks.
3. **Route Auto-Redirection:** Opening `/student/task/:taskId` for an `ESSAY` task automatically redirects to `/student/essay/:taskId` (the full-featured Essay Studio with word count trackers and 4-pillar rubrics).

### Reading Comprehension Assignment Generation (`TaskType.READING`)

To support thematic reading exercises with multi-category questions, `PromptTemplates.buildReadingGenerationPrompt` constructs a structured contract specifying length presets, narrative guidelines, CEFR lexical levels, target keywords, and point allocations:

```json
{
  "system": "You are an expert English teacher creating targeted exercises.",
  "prompt": "Generate a cohesive English Reading Comprehension assignment based on the following parameters:\n- CEFR Level: {cefrLevel}\n- Topic/Theme: {topic}\n- Domain: {domain}\n- Passage Length Preset: {lengthPreset}\n- Paragraph Guidance: {paragraphGuidance}\n- Target Vocabulary: {targetVocab}\n- Desired Question Distribution:\n  * Multiple Choice (MCQ): {mcqCount} questions, {mcqPoints} points each\n  * True / False / Not Given: {tfCount} questions, {tfPoints} points each\n  * Sentence Completion / Open-Ended: {openCount} questions, {openPoints} points each\n\nReturn ONLY a valid JSON object matching this schema:\n{\n  \"passage\": \"Full readable thematic reading text passage...\",\n  \"content\": \"Full readable thematic reading text passage...\",\n  \"questions\": [\n    {\n      \"id\": 1,\n      \"type\": \"MCQ\",\n      \"text\": \"Question text?\",\n      \"options\": [\"Option A\", \"Option B\", \"Option C\", \"Option D\"],\n      \"correctAnswer\": \"Option B\",\n      \"points\": 2,\n      \"citation\": \"Quoted evidence sentence from passage...\",\n      \"explanation\": \"Pedagogical explanation...\"\n    },\n    {\n      \"id\": 2,\n      \"type\": \"TRUE_FALSE\",\n      \"text\": \"Statement to verify.\",\n      \"options\": [\"True\", \"False\", \"Not Given\"],\n      \"correctAnswer\": \"True\",\n      \"points\": 1,\n      \"citation\": \"Evidence from passage...\",\n      \"explanation\": \"Pedagogical explanation...\"\n    },\n    {\n      \"id\": 3,\n      \"type\": \"OPEN\",\n      \"text\": \"Open-ended sentence completion question?\",\n      \"options\": [],\n      \"correctAnswer\": \"Expected core fact / formulation\",\n      \"points\": 3,\n      \"citation\": \"Evidence sentence...\",\n      \"explanation\": \"Key points required for full credit...\"\n    }\n  ],\n  \"answerKey\": [\n    { \"questionNumber\": 1, \"correctAnswer\": \"Option B\" }\n  ]\n}"
}
```

### Semantic AI Evaluation of Open-Ended Questions

In reading comprehension and open question exercises, student formulations frequently differ in wording from the exact reference answer key while remaining semantically accurate.
`SubmissionService` implements semantic evaluation:
1. When evaluating open answers, the system does not enforce strict string equality.
2. The student's submitted phrasing is compared against the core factual requirements and passage citations.
3. If the meaning aligns with the reference answer, full points are awarded (`isCorrect: true`).
4. Educators maintain complete diagnostic authority to review, toggle correctness, and refine explanations during submission review.

### Essay Scoring with Granular Error Spans (Cambridge / IELTS Rubric)
`PromptTemplates.buildEssayScoringPrompt` instructs the evaluation model to return character offsets and lengths for each detected error, enabling interactive inline `<mark>` highlighting in the frontend:
```json
{
  "system": "You are a strict Cambridge/IELTS English examiner.",
  "prompt": "Evaluate the following English essay for a student at the {cefrLevel} level.\n\nEssay:\n{essayText}\n\nEvaluate based on the standard rubric (0-10 scale). Return ONLY a valid JSON object with this structure:\n{\n  \"taskAchievement\": 8.0,\n  \"coherence\": 7.5,\n  \"lexicalResource\": 7.0,\n  \"grammarRange\": 8.5,\n  \"overallScore\": 7.75,\n  \"feedback\": \"Detailed general feedback here...\",\n  \"corrections\": [\n    {\n      \"original\": \"exact bad text span\",\n      \"corrected\": \"suggested revision\",\n      \"explanation\": \"pedagogical explanation of the error\",\n      \"grammarRule\": \"associated grammar rule\",\n      \"offset\": 42,\n      \"length\": 14\n    }\n  ]\n}"
}
```

### Grammar Checking & True/False Justification Evaluation (Text & OCR Submissions)
```json
{
  "system": "You are an automated grading assistant.",
  "prompt": "Compare the student's text against the official answer key and score it.\n\nStudent Text: {studentText}\nAnswer Key: {answerKey}\n\nCRITICAL FOR TRUE / FALSE QUESTIONS WITH CORRECTIONS:\nWhen evaluating True/False questions where the student selected 'False' and provided an explanation or correction (e.g. format: 'False | Correction: <student explanation or rewrite>'):\n1. Evaluate both the boolean choice ('False') AND the factual/grammatical accuracy of the student's correction against the text or grammar rule.\n2. If the statement is indeed False:\n   - If the student provided an accurate correction or justification, award full points for this question (isCorrect: true).\n   - If the student selected False but provided an inaccurate, vague, or missing correction, award partial credit (50% score for this item, isCorrect: false or partial) and clearly explain in 'explanation' what the correct fact from the text is.\n3. If the statement was actually True, but the student answered False, mark it incorrect (isCorrect: false) and explain why the statement is True.\n4. In the 'explanation' field, always explicitly address both the truth value and the student's proposed correction.\n\nIdentify mistakes, provide corrections, and calculate a score from 0 to 100. Return ONLY a valid JSON object:\n{\n  \"score\": 85,\n  \"feedback\": \"Detailed feedback\",\n  \"items\": [ { \"questionNumber\": 1, \"sentence\": \"...\", \"studentAnswer\": \"...\", \"correctAnswer\": \"...\", \"isCorrect\": true, \"explanation\": \"...\", \"grammarRule\": \"...\" } ],\n  \"weaknesses\": [ \"...\" ],\n  \"strengths\": [ \"...\" ],\n  \"recommendations\": \"...\"\n}"
}
```

---

## 4. Stateless Direct Inference (No Redis Prompt Cache)

To avoid returning repetitive or stale exercises on repeated topic requests, `AIBrokerService` executes fresh prompt completions directly without Redis `ai_cache:*` response caching:

- Every `generateTaskContent`, `scoreEssay`, and `checkGrammar` invocation builds a contextual prompt via `PromptTemplates` and dispatches directly through `executeAiCall(...)`.
- Rate limiting and generation locks (`GenerationProtectionService` 90s exclusive lease, `rate_limit:{userId}:ai` daily counter, and weekly PostgreSQL `usage_counters`) remain active in Redis/PostgreSQL to prevent concurrent duplicate requests or quota abuse.

---

## 5. Rate Limiting

Rate limiting and quota enforcement operate across multiple tiers:

- **Per-user limit (Redis):** Stored under the key `rate_limit:{userId}:ai` as an atomic counter with `TTL = 24h`.
- **Free-tier weekly limits (PostgreSQL):** Users on the `FREE` tier receive 10 AI evaluations and 3 OCR uploads per week. Tracked persistently via the `usage_counters` table in PostgreSQL rather than volatile Redis keys.
- **System-level limits:** Global quotas for Groq and Gemini are monitored to prevent upstream rate-limit bans.
- **Quota Exceeded Behavior:** When a user's quota is exhausted, `QuotaExceededException` is thrown, translated into HTTP `429 Too Many Requests`, and triggers the `UpgradeWall` modal on the frontend.

---

## 6. OCR Pipeline (Tesseract)

Optical Character Recognition pipeline for grading handwritten homework photos.

- **Library:** `tess4j` (Java JNA wrapper for native Tesseract OCR).
- **Architecture:** NOT a separate Python microservice. The OCR engine is integrated directly inside the single Java backend container.
- **Image Preprocessing:** Grayscale conversion and contrast enhancement prior to recognition.
- **Zero-Retention Policy:** Uploaded image bytes are held strictly as a `byte[]` buffer in RAM → processed → explicitly overwritten with zeros (`Arrays.fill(bytes, (byte) 0)`) inside a `finally` block → reclaimed by the Garbage Collector (GC).
- **Error Handling:** Throws `OcrException` with clear, user-facing diagnostics (e.g., `"Image is blurry"`, `"Image is too dark"`, `"Unsupported image format"`).
- **Supported Formats:** JPEG, PNG.
- **Maximum File Size:** 10MB.

```mermaid
sequenceDiagram
    participant User
    participant OCRService
    participant ImageProcessor
    participant Tesseract
    
    User->>OCRService: Upload Image (JPEG/PNG, <10MB)
    OCRService->>ImageProcessor: preprocess(byte[] image)
    Note over ImageProcessor: Grayscale conversion<br/>Contrast enhancement
    ImageProcessor-->>OCRService: Processed byte[]
    OCRService->>Tesseract: doOCR(byte[])
    Tesseract-->>OCRService: Extracted Text
    Note over OCRService: Zero-fill byte[] in RAM<br/>Zero-Retention / GC
    OCRService-->>User: Text Result
```

---

## 7. Adaptive Algorithm (CAT)

Computerized Adaptive Testing (CAT) dynamically adjusts question difficulty in real time to match the learner's proficiency level.

- **Initial difficulty:** MEDIUM (2)
- **Correct answer:** `difficulty += 1` (capped at maximum 4 = EXPERT)
- **Wrong answer:** `difficulty -= 1` (floored at minimum 1 = EASY), and an error is recorded for the corresponding grammar topic.
- **Non-repeating closest-tier selection:** If all items at exact target difficulty are already answered, the next unanswered item minimizing `|question.difficulty - targetDifficulty|` is chosen; objective tasks (`>= 4` questions) calibrate across tiers `1–4` automatically during generation.
- **Session completion:** Concludes after `min(10, poolSize)` questions (`10` for dedicated CAT diagnostic banks) or upon early manual completion/abandonment (`POST /api/sessions/{id}/abandon`).
- **Mastery score formula:** `(sum of correctly_answered_difficulty_levels) / (sum of all_difficulty_levels)`

```mermaid
flowchart TD
    A["Start Session"] --> B["Set Difficulty = MEDIUM (2)"]
    B --> C["Ask Question"]
    C --> D{"Is Answer Correct?"}
    D -- Yes --> E["Difficulty = min(Difficulty + 1, 4)"]
    D -- No --> F["Difficulty = max(Difficulty - 1, 1)"]
    F --> G["Record Error for Topic"]
    E --> H{"Questions Answered == 10?"}
    G --> H
    H -- No --> C
    H -- Yes --> I["Calculate Mastery Score"]
    I --> J["End Session"]
```

---

## 8. CEFR Ladder & Auto-Leveling

Lingua Optima implements the full 6-tier Common European Framework of Reference for Languages (CEFR) scale:

```
[A1: Beginner] -> [A2: Elementary] -> [B1: Intermediate] -> [B2: Upper-Intermediate] -> [C1: Advanced] -> [C2: Mastery]
```

### Why Start at A1 vs B1?
Earlier iterations focused primarily on advanced Cambridge/IELTS test preparation (B1–C1 baseline). The system now supports complete language acquisition starting from absolute fundamentals (**A1 Beginner**):
- **A1 Beginner:** Present simple, basic articles, demonstratives, everyday prepositions of time/place, basic imperatives.
- **A2 Elementary:** Past simple regular/irregular verbs, going to vs will, comparative/superlative, countability rules.
- **B1 Intermediate:** Present perfect vs past simple, first/second conditionals, defining relative clauses, used to & would.
- **B2 Upper-Intermediate:** Third & mixed conditionals, passive causative, reported speech, wish clauses, modal deduction.
- **C1 Advanced:** Negative inversion, fronting, cleft sentences, subjunctive mood, nuanced discourse markers.
- **C2 Mastery:** Rhetorical fronting, stylistic inversion, idiomatic register shifts, subtle modal stances, complex cohesive ties.

### Progression Mechanism:
- **Trigger:** Evaluated automatically after each completed submission via `ProgressService.checkCefrLevelUp(student)`.
- **Condition:** Triggered when the student achieves `>= 85%` mastery score across at least `80%` of the canonical syllabus topics for their current level.
- **Action:** Sends a contextual `"Ready to level up to [Next Level]?"` notification and displays the `LevelUpModal`. Upon confirmation, advances user's CEFR level (`A1->A2`, `A2->B1`, `B1->B2`, `B2->C1`, `C1->C2`).
- **Cooldown:** If dismissed, suppressed for 7 days.
- **Manual Adjustment:** Students and teachers can also manually adjust their active CEFR level at any time in the Profile page.

---

## 9. Essay Rubric Details

Essay evaluation is modeled after official IELTS and Cambridge English assessment standards. Each criterion is scored on a 0–10 scale:

- **Task Achievement (0–10):** How thoroughly and accurately does the essay address the prompt?
- **Coherence & Cohesion (0–10):** Logical progression of ideas, paragraphing, and effective use of cohesive devices (linking words).
- **Lexical Resource (0–10):** Breadth, precision, and register appropriateness of vocabulary relative to the target CEFR level.
- **Grammatical Range & Accuracy (0–10):** Variety of complex syntactic structures and error-free sentence production.
- **Overall Score:** Weighted average across all four rubric criteria.

---

## 10. Speaking Passage Generation & Pronunciation Assessment Architecture

### 10.1 Speaking Prompt Engineering (`PromptTemplates.buildSpeakingGenerationPrompt`)
- **Dual Mode Support**:
  - **`TEXT` Mode (Oral Reading & Phonetic Drills)**: Directs the LLM to construct a coherent narrative passage calibrated to the target CEFR level while maximizing occurrences of target sounds and contrastive minimal pairs (such as `/θ/` and `/ð/`, `/r/` and `/l/`, `/v/` and `/w/`, `/iː/` and `/ɪ/`).
  - **`SITUATION` Mode (Communicative Role-Play Simulation)**: Prompts the LLM to design an authentic conversational simulation with a defined `Role`, `Setting`, `Goal`, numbered `Talking Points`, clickable `Useful Expressions` for pronunciation audition, and an exemplar `Sample Response`.
- **Passage Length Presets**:
  - `SHORT` (30–50 words): 2–3 sentences (or 20–40s situational response). Ideal for focused drills and quick tests.
  - `MEDIUM` (60–90 words): 1 rich paragraph (or 30–60s conversational response). Balanced fluency and prosody.
  - `LONG` (120–180 words): 2–3 paragraphs (or 60–90s extended discourse).
  - `CUSTOM`: Custom word counts and educator-specified stylistic parameters.
- **Strict JSON Contract**: Enforces valid JSON conforming to the backend `TaskService` parser schema:
  ```json
  {
    "title": "Hotel Check-In Dispute Resolution",
    "speakingMode": "SITUATION",
    "content": "Role: Hotel Guest\nSetting: London Boutique Hotel\nGoal: Resolve room discrepancy calmly\n\nTalking Points:\n• Mention reservation confirmation number\n• Explain difference in booked room category\n• Request complimentary upgrade or breakfast voucher\n\nUseful Expressions:\n• I'd appreciate if you could look into this\n• There seems to be a misunderstanding regarding\n• Could you check if another suite is available?",
    "targetSounds": "/θ/, /ð/",
    "situation": {
      "role": "Hotel Guest",
      "setting": "London Boutique Hotel",
      "goal": "Resolve room discrepancy calmly and politely",
      "talkingPoints": ["Mention booking ref", "Explain discrepancy", "Request resolution"],
      "usefulPhrases": ["I'd appreciate if...", "There seems to be...", "Could you check..."],
      "sampleResponse": "Good evening. I have a reservation under Smith, number 4821..."
    },
    "questions": [{ "id": 1, "type": "SPEAKING", "points": 100 }],
    "answerKey": [{ "questionId": 1, "correctAnswer": "Model sample response..." }]
  }
  ```

### 10.2 Zero-Cost Acoustic Assessment Strategy & Modular Architecture
- **In-Browser Free-Tier Execution ($0 Operational Cost)**:
  - Uses the browser's native `SpeechRecognition` / `webkitSpeechRecognition` API for real-time speech capture.
  - Phonetic alignment engine computes Levenshtein distance between recognized tokens and reference tokens.
  - Classifies word articulation into `CORRECT` (exact or near acoustic match), `MISPRONOUNCED` (phoneme substitution or slurring), and `OMITTED` (skipped).
  - Generates actionable articulation tips on tongue placement, lip rounding, and vowel length.
  - Provides native TTS speech playback (`window.speechSynthesis`) with accent toggling (`en-US` and `en-GB`).
- **Seamless Future Upgrade Path**:
  - The client architecture isolates acoustic assessment behind a standard interface (`PronunciationResult`).
  - While the default zero-cost engine requires zero API credentials and zero infrastructure spending, it can be seamlessly upgraded to enterprise-grade cloud acoustic engines (e.g. Azure AI Speech Pronunciation Assessment, SpeechSuper, or Whisper API) by swapping the audio ingestion provider without modifying any teacher review views, grading workflows, or database schemas.

### 10.3 Speech Rate (WPM) & Pacing Cadence Calibration
- **Words Per Minute (WPM) Computation**:
  Calculated in real-time from spoken word count and recording duration:
  $$\text{WPM} = \text{round}\left(\frac{\text{Spoken Word Count}}{\max(0.01, \text{Elapsed Minutes})}\right)$$
- **Pacing Score Calibration**:
  - 100 to 160 WPM: 100% (Optimal natural conversational tempo).
  - 80 to 99 WPM or 161 to 180 WPM: 90% (Acceptable, slightly deliberate or slightly rapid).
  - 60 to 79 WPM or 181 to 200 WPM: 75% (Slow hesitation or rushed articulation).
  - Under 60 WPM or over 200 WPM: 60% (Excessive pausing or hurried delivery).
- **Composite Pedagogical Scoring**:
  - Fluency Score = 0.60 * Pacing Score + 0.40 * Completeness Score
  - Overall Score = 0.55 * Accuracy Score + 0.30 * Fluency Score + 0.15 * Completeness Score

---

## License and Copyright

Copyright (c) 2026 **Maksim Manastyrski**. All rights reserved.  
Licensed under the **[MIT License](../LICENSE)**.
