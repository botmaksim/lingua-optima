# Lingua Optima: DevOps & Deployment Documentation

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

This document describes the deployment architecture, CI/CD pipelines, Docker container infrastructure, and security and monitoring policies for the Lingua Optima platform.

## Tech Stack
- Java 21 + Spring Boot 3 (backend)
- React + TypeScript + Vite (frontend)
- PostgreSQL 16
- Redis 7
- Tesseract OCR (`tess4j` inside the Java container)
- Docker + Docker Compose

---

## 1. Docker Architecture

Below is the complete `docker-compose.yml` configuration for deploying all platform services locally.

```yaml
version: '3.8'

services:
  db:
    image: postgres:16-alpine
    container_name: lingua_optima_db
    restart: unless-stopped
    security_opt:
      - no-new-privileges:true
    mem_limit: 1024m
    cpus: 2.5
    pids_limit: 250
    environment:
      POSTGRES_USER: ${POSTGRES_USER:-postgres}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:-postgres}
      POSTGRES_DB: ${POSTGRES_DB:-lingua_optima}
    volumes:
      - postgres_data:/var/lib/postgresql/data
    ports:
      - "5432:5432"
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-postgres} -d ${POSTGRES_DB:-lingua_optima}"]
      interval: 5s
      timeout: 5s
      retries: 5
    networks:
      - lingua_network

  redis:
    image: redis:7-alpine
    container_name: lingua_optima_redis
    restart: unless-stopped
    security_opt:
      - no-new-privileges:true
    mem_limit: 512m
    cpus: 2.0
    pids_limit: 100
    ports:
      - "6379:6379"
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 5s
      timeout: 3s
      retries: 5
    networks:
      - lingua_network

  backend:
    build:
      context: ./backend
      dockerfile: Dockerfile
    container_name: lingua_optima_backend
    restart: unless-stopped
    security_opt:
      - no-new-privileges:true
    cap_drop:
      - ALL
    mem_limit: 2048m
    cpus: 3.5
    pids_limit: 500
    ports:
      - "8080:8080"
    environment:
      - SPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/${POSTGRES_DB:-lingua_optima}
      - SPRING_DATASOURCE_USERNAME=${POSTGRES_USER:-postgres}
      - SPRING_DATASOURCE_PASSWORD=${POSTGRES_PASSWORD:-postgres}
      - SPRING_REDIS_HOST=redis
      - SPRING_REDIS_PORT=6379
      - JWT_SECRET=${JWT_SECRET}
      - ENCRYPTION_KEY=${ENCRYPTION_KEY}
      - GOOGLE_CLIENT_ID=${GOOGLE_CLIENT_ID}
      - GOOGLE_CLIENT_SECRET=${GOOGLE_CLIENT_SECRET}
      - OPENROUTER_API_KEY=${OPENROUTER_API_KEY:-}
      - OPENROUTER_BASE_URL=${OPENROUTER_BASE_URL:-https://openrouter.ai/api/v1}
      - OPENROUTER_MODEL=${OPENROUTER_MODEL:-nvidia/nemotron-3.5-lightning:free}
      - GROQ_API_KEY=${GROQ_API_KEY}
      - GROQ_BASE_URL=${GROQ_BASE_URL:-https://ai-proxy.mybsu.online/groq/openai/v1}
      - GEMINI_API_KEY=${GEMINI_API_KEY}
      - GEMINI_BASE_URL=${GEMINI_BASE_URL:-https://ai-proxy.mybsu.online/gemini}
      - GEMINI_MODEL=${GEMINI_MODEL:-gemini-3.5-flash}
      - OPENAI_BASE_URL=${OPENAI_BASE_URL:-https://ai-proxy.mybsu.online/openai/v1}
      - ANTHROPIC_BASE_URL=${ANTHROPIC_BASE_URL:-https://ai-proxy.mybsu.online/anthropic/v1}
      - AI_PROXY_BASE_URL=${AI_PROXY_BASE_URL:-https://ai-proxy.mybsu.online}
      - DEEPSEEK_API_KEY=${DEEPSEEK_API_KEY:-}
      - DEEPSEEK_BASE_URL=${DEEPSEEK_BASE_URL:-https://api.deepseek.com}
      - QWEN_API_KEY=${QWEN_API_KEY:-}
      - QWEN_BASE_URL=${QWEN_BASE_URL:-https://dashscope-intl.aliyuncs.com/compatible-mode/v1}
      - KIMI_API_KEY=${KIMI_API_KEY:-}
      - KIMI_BASE_URL=${KIMI_BASE_URL:-https://api.moonshot.cn/v1}
      - ZAI_API_KEY=${ZAI_API_KEY:-}
      - ZAI_BASE_URL=${ZAI_BASE_URL:-https://open.bigmodel.cn/api/paas/v4}
      - ZAI_MODEL=${ZAI_MODEL:-glm-5}
      - CORS_ORIGINS=${CORS_ORIGINS:-http://localhost:5173}
      - SMTP_HOST=${SMTP_HOST:-smtp.gmail.com}
      - SMTP_PORT=${SMTP_PORT:-587}
      - SMTP_USER=${SMTP_USER:-}
      - SMTP_PASS=${SMTP_PASS:-}
    depends_on:
      db:
        condition: service_healthy
      redis:
        condition: service_healthy
    networks:
      - lingua_network

  frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
    container_name: lingua_optima_frontend
    restart: unless-stopped
    security_opt:
      - no-new-privileges:true
    mem_limit: 512m
    cpus: 2.0
    pids_limit: 200
    ports:
      - "5173:80"
    environment:
      - VITE_API_URL=${VITE_API_URL:-http://localhost:8080}
    depends_on:
      - backend
    networks:
      - lingua_network

  adminer:
    image: adminer
    container_name: lingua_optima_adminer
    restart: always
    security_opt:
      - no-new-privileges:true
    mem_limit: 256m
    cpus: 1.0
    pids_limit: 100
    ports:
      - "8081:8080"
    depends_on:
      db:
        condition: service_healthy
    networks:
      - lingua_network

volumes:
  postgres_data:

networks:
  lingua_network:
    driver: bridge
```

---

## 2. Dockerfile for Backend

The backend application uses a multi-stage Docker build. In the second stage, the native `tesseract-ocr` package and English traineddata are installed for `tess4j`.

```dockerfile
# Stage 1: Build
FROM gradle:8-jdk21 AS build
WORKDIR /app
COPY build.gradle settings.gradle ./
COPY src ./src
RUN gradle build --no-daemon -x test

# Stage 2: Run
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Install Tesseract OCR and the English language pack
RUN apk add --no-cache tesseract-ocr tesseract-ocr-eng
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

---

## 3. Dockerfile for Frontend

The frontend uses Vite to compile static production assets, which are then served via Nginx.

```dockerfile
# Stage 1: Build
FROM node:20-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm install
COPY . .
RUN npm run build

# Stage 2: Serve
FROM nginx:alpine
# Copy compiled assets to the Nginx html directory
COPY --from=build /app/dist /usr/share/nginx/html
# Copy custom Nginx configuration for Single-Page Application (SPA) routing
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
```

*Example `nginx.conf` (for SPA routing, `/api` proxy, and Actuator health):*
```nginx
server {
    listen 80;
    location = /actuator/health {
        proxy_pass http://backend:8080/actuator/health;
    }
    location /api/ {
        proxy_pass http://backend:8080/api/;
    }
    location / {
        root /usr/share/nginx/html;
        index index.html index.htm;
        try_files $uri $uri/ /index.html;
    }
}
```

---

## 4. Environment Variables

Complete reference table of all environment variables used across the system:

### Backend
| Variable | Description |
|---|---|
| `DB_URL` / `SPRING_DATASOURCE_URL` | PostgreSQL JDBC connection URL (e.g. `jdbc:postgresql://db:5432/lingua_optima`) |
| `DB_USER` / `SPRING_DATASOURCE_USERNAME` | Database username |
| `DB_PASS` / `SPRING_DATASOURCE_PASSWORD` | Database password |
| `REDIS_HOST` / `SPRING_REDIS_HOST` | Redis server hostname |
| `JWT_SECRET` | Secret key used for signing and verifying JWT tokens |
| `GOOGLE_CLIENT_ID` | OAuth 2.0 Client ID from Google Cloud Console used to verify the `aud` claim in Google ID tokens |
| `GOOGLE_CLIENT_SECRET` | OAuth 2.0 Client Secret from Google Cloud Console |
| `OPENROUTER_API_KEY` / `OPENROUTER_BASE_URL` | Primary platform default OpenRouter multi-model hub API key and endpoint (`nvidia/nemotron-3.5-lightning:free` with `google/gemma-4-26b-a4b-it:free` fallback) |
| `GROQ_API_KEY` | System fallback API key for Groq (Llama 3.3 70B & Llama 4 LLM) |
| `GROQ_BASE_URL` | Groq API base URL or Cloudflare Edge reverse-proxy endpoint (`https://ai-proxy.mybsu.online/groq/openai/v1`) |
| `GEMINI_API_KEY` | Secondary fallback API key for Google Gemini (`gemini-3.5-flash`) |
| `GEMINI_BASE_URL` / `GEMINI_MODEL` | Gemini API base URL (or Cloudflare Edge proxy) and default model override |
| `OPENAI_BASE_URL` | OpenAI API base URL or Cloudflare Edge reverse-proxy endpoint |
| `ANTHROPIC_BASE_URL` | Anthropic API base URL or Cloudflare Edge reverse-proxy endpoint |
| `DEEPSEEK_API_KEY` / `DEEPSEEK_BASE_URL` | DeepSeek V3.2 / R1 API key and base URL (`https://api.deepseek.com`) |
| `QWEN_API_KEY` / `QWEN_BASE_URL` | Alibaba Qwen 3 DashScope API key and base URL |
| `KIMI_API_KEY` / `KIMI_BASE_URL` | Moonshot Kimi K2 API key and base URL (`https://api.moonshot.cn/v1`) |
| `ZAI_API_KEY` / `ZAI_BASE_URL` | Z.ai GLM-5 API key and base URL (supports Cloudflare `/zai/*` proxy) |
| `ENCRYPTION_KEY` | AES-256-GCM encryption key used to protect user-supplied API keys at rest |
| `CORS_ORIGINS` | Allowed origins for Cross-Origin Resource Sharing (e.g. `http://localhost:5173`) |

### Frontend
| Variable | Description |
|---|---|
| `VITE_API_URL` | Base URL for the backend REST API (e.g. `http://localhost:8080` or `/api`) |
| `VITE_GOOGLE_CLIENT_ID` | OAuth 2.0 Client ID for the Google Identity Services sign-in button |


### PostgreSQL
| Variable | Description |
|---|---|
| `POSTGRES_USER` | Database superuser name |
| `POSTGRES_PASSWORD` | Database superuser password |
| `POSTGRES_DB` | Name of the database created on initialization |

---

## 5. CI/CD Pipeline

GitHub Actions workflow configuration (`.github/workflows/ci.yml`):

```yaml
name: CI/CD Pipeline

on:
  push:
    branches: [ "main" ]
  pull_request:
    branches: [ "main" ]

jobs:
  build-and-test:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout code
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'
          cache: gradle

      - name: Set up Node.js 20
        uses: actions/setup-node@v4
        with:
          node-version: '20'
          cache: 'npm'
          cache-dependency-path: frontend/package-lock.json

      - name: Build & Test Backend with JaCoCo Verification (99%+ Coverage)
        working-directory: ./backend
        run: |
          chmod +x gradlew
          ./gradlew test jacocoTestCoverageVerification

      - name: Install, Test & Build Frontend
        working-directory: ./frontend
        run: |
          npm ci
          npm run test
          npm run build

  docker-build:
    needs: build-and-test
    if: github.event_name == 'push' && github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    steps:
      - name: Checkout code
        uses: actions/checkout@v4

      - name: Build Backend Docker Image
        run: |
          for i in 1 2 3; do docker build -t lingua-optima/backend:latest ./backend && break || (echo "Retry $i..." && sleep 5); done

      - name: Build Frontend Docker Image
        run: |
          for i in 1 2 3; do docker build -t lingua-optima/frontend:latest ./frontend && break || (echo "Retry $i..." && sleep 5); done
```

---

## 6. Deployment Diagram

```mermaid
flowchart TD
    subgraph Client ["Client Side"]
        Browser["Web Browser"]
    end

    subgraph Prod ["Production Environment"]
        LB["Load Balancer / Nginx Reverse Proxy with SSL"]
        
        subgraph Services ["Docker Swarm / Kubernetes / EC2"]
            Frontend["Frontend React App Container"]
            Backend["Backend Java Spring Boot Container"]
        end
        
        subgraph Data ["Data Tier"]
            DB[("PostgreSQL 16")]
            Cache[("Redis 7")]
        end
    end

    subgraph External ["External Services"]
        Groq["Groq API"]
        Gemini["Google Gemini API"]
    end

    Browser -- HTTPS --> LB
    LB -- "Route /" --> Frontend
    LB -- "Route /api" --> Backend
    Backend -- JDBC --> DB
    Backend -- TCP --> Cache
    Backend -- HTTPS --> Groq
    Backend -- HTTPS --> Gemini

    classDef container fill:#e1f5fe,stroke:#01579b,stroke-width:2px;
    classDef db fill:#f3e5f5,stroke:#4a148c,stroke-width:2px;
    class Frontend,Backend container;
    class DB,Cache db;
```

---

## 7. Database Migrations

Database schema versioning is managed via **Flyway**, integrated directly into Spring Boot. All migration scripts reside in `backend/src/main/resources/db/migration/`.

**Naming convention:** `V<Version>__<Description>.sql` (note the double underscore separator).

### Migration List
- `V1__initial_schema.sql` — Baseline enterprise relational schema (users, quotas, cohorts, tasks, submissions).
- `V2__teacher_student_aliases.sql` — Educator student custom aliases and roster annotations.
- `V3__group_tasks.sql` — Explicit cohort-level task assignments (`group_tasks`) with enrollment backfill.

---

## 8. Monitoring & Logging

- **Spring Boot Actuator:** Exposes operational endpoints for health checks (`/actuator/health`), metrics collection (`/actuator/metrics`), and build information (`/actuator/info`).
- **Structured JSON Logging:** In production, Logback outputs structured JSON logs to streamline ingestion and indexing in centralized log aggregation stacks such as ELK (Elasticsearch, Logstash, Kibana) or Grafana Loki.
- **Key metrics to monitor:**
  - AI response time (request latency for Groq and Gemini calls)
  - OCR processing time (image preprocessing and text extraction duration in `tess4j`)
  - Active sessions (active JWT sessions and open SSE notification streams)
  - Error rates (frequency of HTTP 5xx responses and unhandled exceptions)

---

## 9. Security Checklist

- [x] **HTTPS only in production:** All traffic between clients and the load balancer is encrypted via TLS.
- [x] **CORS whitelist:** Only trusted origins are permitted to perform cross-origin API requests.
- [x] **Rate limiting (Redis):** Request rate limiting protects authentication, verification code dispatch (60s cooldown), and AI endpoints against brute-force and DoS attacks.
- [x] **Email Verification on Registration:** Rate-limited 6-digit confirmation codes sent via Gmail SMTP with 10-minute expiry to verify real email ownership.
- [x] **SQL injection prevention:** Parameterized queries enforced via Spring Data JPA / Hibernate.
- [x] **XSS prevention:** React automatic output escaping combined with strict Content Security Policy (CSP) headers.
- [x] **JWT in memory:** Access tokens are held exclusively in JS memory (and refresh tokens in `HttpOnly` cookies), avoiding insecure `localStorage` token persistence.
- [x] **API keys encrypted at rest:** User-supplied BYOK API keys are encrypted in PostgreSQL using AES-256-GCM.
- [x] **Zero-Retention OCR:** Homework images uploaded for OCR are processed strictly in RAM and immediately zeroed out (`0x00`), never touching disk storage.
- [x] **GDPR - delete account cascade:** Complete erasure of PII and anonymization of historical records upon account deletion.

---

## 10. Local Development Setup

Step-by-step guide to running the project locally:

1. **Prerequisites:** Ensure Java 21, Node.js 20, and Docker (with Docker Compose) are installed.
2. **Clone repo:** Clone the project repository.
   ```bash
   git clone <repo-url> lingua_optima
   cd lingua_optima
   ```
3. **Start infrastructure:** Launch PostgreSQL and Redis in the background.
   ```bash
   docker compose up db redis -d
   ```
4. **Backend:** Start the Spring Boot application.
   ```bash
   cd backend
   ./gradlew bootRun
   ```
5. **Frontend:** Start the Vite development server in a separate terminal.
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
6. **Access:** Open the application in your browser:
   - Frontend: `http://localhost:5173`
   - Backend API: `http://localhost:8080`

---

---

## 11. Cloudflare Edge Reverse-Proxy & Tunnel Architecture

To ensure continuous operation for deployments in geo-restricted regions (e.g. RU/BY), Lingua Optima combines two Cloudflare Edge components:
1. **Cloudflare Tunnel (`cloudflared`)**: Exposes the ARM64 server (`tvbox`, port `5173`) securely on **`https://linguaoptima.mybsu.online`** without opening inbound firewall ports.
2. **Cloudflare Worker AI Reverse-Proxy (`lingua-optima-ai-proxy`)**: Deployed from [`cloudflare-proxy/worker.js`](../cloudflare-proxy/worker.js) to **`https://ai-proxy.mybsu.online`** (and `https://lingua-optima-ai-proxy.maksimmon2008.workers.dev`). Strips origin client IP headers (`cf-connecting-ip`, `x-real-ip`, `x-forwarded-for`) and routes outbound AI API calls from Cloudflare's US/EU edge network.

```mermaid
flowchart LR
    User["User Browser"] -->|"HTTPS"| CF_Tunnel["Cloudflare Tunnel<br/>linguaoptima.mybsu.online"]
    CF_Tunnel -->|"localhost:5173"| Nginx["Frontend Nginx Container<br/>(SPA + /api proxy)"]
    Nginx -->|"lingua_network:8080"| Backend["Spring Boot Backend<br/>(AIBrokerService)"]
    Backend -->|"HTTPS (*_BASE_URL)"| CF_Worker["Cloudflare Worker<br/>ai-proxy.mybsu.online"]
    Backend -.->|"Direct HTTPS"| CN_AI["DeepSeek / Qwen / Kimi"]
    CF_Worker -->|"US/EU Egress IP"| West_AI["Groq / Gemini / OpenAI / Anthropic"]
```

### Worker Deployment

1. **Option A (Automated via Wrangler / Cloudflare API):**
   ```bash
   cd cloudflare-proxy
   export CLOUDFLARE_API_TOKEN="<your-token>"
   export CLOUDFLARE_ACCOUNT_ID="<your-account-id>"
   npx wrangler deploy
   ```
2. **Option B (Web Dashboard in 2 minutes):**
   - Cloudflare Dashboard → Workers & Pages → Create Application (`lingua-optima-ai-proxy`).
   - Quick Edit → Paste [`cloudflare-proxy/worker.js`](../cloudflare-proxy/worker.js) → Save & Deploy.
   - Add Custom Domain: `ai-proxy.mybsu.online`.

### Linking with Backend (`.env`)
In the root `.env` file, both system keys and user BYOK keys automatically use these configurable base URLs:
```env
GROQ_BASE_URL=https://ai-proxy.mybsu.online/groq/openai/v1
GEMINI_BASE_URL=https://ai-proxy.mybsu.online/gemini
OPENAI_BASE_URL=https://ai-proxy.mybsu.online/openai/v1
ANTHROPIC_BASE_URL=https://ai-proxy.mybsu.online/anthropic/v1
DEEPSEEK_BASE_URL=https://api.deepseek.com
QWEN_BASE_URL=https://dashscope-intl.aliyuncs.com/compatible-mode/v1
KIMI_BASE_URL=https://api.moonshot.cn/v1
```

---

---

## 12. Deployer Subsystem (`deployer/`)

Lingua Optima includes a hardened, standalone deployment and monitoring daemon (`deployer/server.py`) with zero external dependencies (pure Python 3 standard library):

### 12.1 Core Capabilities
- **Web Monitoring UI (`http://<host>:17777`)**: Clean dark-mode dashboard displaying live system resource gauges (RAM, Disk, CPU load), container statuses, and interactive 1-click redeployment controls.
- **Real-Time Log Streaming**: SSE endpoint (`/api/deploy/stream`) streaming colored terminal build output directly to the browser.
- **Container Log Inspection (`/api/logs?service=...&format=text`)**: Instant retrieval of container stdout/stderr with plain text or JSON output formatting.
- **Granular Service Restart (`POST /api/restart`)**: Safe restart of individual containers (`backend`, `frontend`, `db`, `redis`, `adminer`) with strict whitelist validation (rejects unauthorized services with HTTP 400 Bad Request).
- **Automated Pre-Deploy Security Policy Validator (`validate_security_policy`)**:
  - Rejects privileged mode (`privileged: true`).
  - Prohibits host namespace sharing (`network_mode: host`, `pid: host`, `ipc: host`, `userns_mode: host`).
  - Blocks dangerous Linux capabilities (`ALL`, `SYS_ADMIN`, `SYS_PTRACE`, `NET_ADMIN`).
  - Rejects sensitive host filesystem mounts (`/`, `/etc`, `/home`, `/var/run/docker.sock`).

### 12.2 Automated Testing
```bash
python3 -m unittest discover deployer
```
Executes 8 integration and unit tests verifying unauthenticated redirects, Bearer token auth, query param auth, status JSON payloads, SSE handshakes, and input validation.

---

## 13. Project Directory Structure

```text
lingua_optima/
├── backend/                — Java 21 + Spring Boot 3
├── frontend/               — React 18 + TypeScript + Vite (Route-based Code Splitting)
├── deployer/               — Standalone deployment daemon & monitoring dashboard (server.py, test_deployer.py)
├── cloudflare-proxy/       — Cloudflare Edge AI reverse-proxy (worker.js, wrangler.toml)
├── scripts/                — Curriculum generation & vocabulary enrichment scripts
├── docker-compose.yml      — All services orchestration (parameterized via .env)
├── docs/                   — Documentation & presentation
│   ├── presentation.html   — Interactive pitch deck
│   ├── README.md           — Master index
│   ├── BACKEND.md
│   ├── FRONTEND.md
│   ├── AI_INTEGRATION.md
│   └── DEVOPS.md
├── .github/
│   └── workflows/
│       └── ci.yml
├── .env.example            — Comprehensive template with all AI endpoints and secrets
└── .gitignore
```

---

## License and Copyright

Copyright (c) 2026 **Maksim Manastyrski**. All rights reserved.  
Licensed under the **[MIT License](../LICENSE)**.
