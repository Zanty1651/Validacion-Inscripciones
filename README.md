# Validador de Inscripciones con Agente IA

Sistema de inscripción a talleres donde un agente de IA valida cada inscripción antes de guardarla. Desarrollado siguiendo **Spec-Driven Development (SDD)** para evaluación SENA ADSO.

## 🎯 Qué hace

1. **Frontend** envía datos de inscripción (nombre, email, código promo, monto)
2. **Backend** normaliza y valida localmente (Java, sin IA)
3. Si pasa validaciones locales → **Agente IA** (Groq) ejecuta herramientas:
   - `verificar_email_existente`: consulta BD si email ya registrado
   - `validar_codigo_promo`: consulta BD si código es válido y activo
   - Evalúa si el nombre parece ambiguo (ej. "asdf", "test")
4. **Backend** calcula dictamen final en código (catálogo cerrado de errores)
5. Si **APROBADO** → guarda en BD con monto final calculado
6. **Worker Cloudflare** envía email de notificación vía SendGrid (async)
7. **Frontend** muestra resultado con estado, errores, herramientas usadas y JSON crudo

## 🏗️ Arquitectura

```
┌─────────────┐     POST /api/inscripciones      ┌──────────────┐
│  Frontend   │ ──────────────────────────────▶ │   Backend    │
│ (HTML/JS)   │ ◀────────────────────────────── │ (Spring Boot)│
└─────────────┘      Dictamen + Inscripción     └──────┬───────┘
                                                      │
                        ┌─────────────────────────────┼─────────────────────────────┐
                        ▼                             ▼                             ▼
               ┌─────────────────┐           ┌─────────────────┐           ┌─────────────────┐
               │  Validación     │           │   Agente IA     │           │  Base de Datos  │
               │  Local (Java)   │           │  (Groq + Tools) │           │  (PostgreSQL/H2)│
               └─────────────────┘           └────────┬────────┘           └─────────────────┘
                                                      │
                        ┌─────────────────────────────┘
                        ▼
               ┌─────────────────┐
               │  Cloudflare     │
               │  Worker         │
               │  (SendGrid)     │
               └─────────────────┘
```

## 🛠️ Stack Tecnológico

| Componente | Tecnología |
|------------|------------|
| Backend | Java 17, Spring Boot 3.2, Maven |
| Base de Datos | **PostgreSQL (Render nativo en prod, H2 en local/tests)** |
| Agente IA | **Groq** (llama-3.3-70b-versatile) **o** **Google AI Studio** (gemini-1.5-flash), tool calling |
| Frontend | HTML5 + CSS3 + JavaScript plano (sin frameworks) |
| Worker | Cloudflare Workers (JavaScript) + SendGrid API |
| Despliegue | 100% CLI: `render`, `wrangler` (sin TiDB) |
| Tests | JUnit 5, MockMvc, H2 PostgreSQL mode, FakeLlmClient |

## 📁 Estructura del Proyecto

```
.
├── backend/                 # Spring Boot API
│   ├── src/main/java/.../agent/     # Agente IA (LlmClient, AgentExecutor)
│   ├── src/main/java/.../controller/ # REST Controllers
│   ├── src/main/java/.../service/    # Servicios (Dictamen, Worker, etc.)
│   ├── src/main/java/.../model/      # Entidades JPA
│   ├── src/main/java/.../repository/ # Spring Data JPA Repos
│   ├── src/main/java/.../dto/        # DTOs Request/Response
│   ├── src/main/resources/prompts/   # System prompt del agente
│   ├── src/test/...                  # Tests JUnit 5 (7 casos exactos)
│   ├── Dockerfile                    # Multi-stage (Maven + JRE 17)
│   └── pom.xml
├── worker/                  # Cloudflare Worker (SendGrid email)
│   ├── src/index.js
│   ├── wrangler.jsonc
│   └── package.json
├── frontend/                # Frontend estático (HTML/CSS/JS)
│   ├── index.html
│   ├── styles.css
│   ├── app.js
│   ├── config.js
│   └── wrangler.jsonc
├── specs/                   # SDD Specs
│   ├── spec.md              # Qué y por qué (requisitos, esquemas, catálogo)
│   ├── plan.md              # Arquitectura, decisiones, supuestos
│   └── tasks.md             # Checklist T01-T48
├── DEPLOY.md                # Comandos exactos de despliegue por CLI
├── .env.example             # Template de variables de entorno
└── README.md
```

## 🚀 Cómo Correr en Local

### Prerrequisitos
- Java 17
- Maven 3.9+
- Node.js 18+ (para Worker/Frontend dev)

### Backend (Perfil `local` con H2)
```bash
cd backend
./mvnw spring-boot:run -Dspring.profiles.active=local
# O con Maven instalado:
mvn spring-boot:run -Dspring.profiles.active=local
```
- API: `http://localhost:8080/api`
- H2 Console: `http://localhost:8080/h2-console` (JDBC: `jdbc:h2:mem:testdb`, user: `sa`, pass: ``)

### Tests
```bash
cd backend
mvn test
# Ejecuta 7 casos de prueba exactos + test de DictamenService
```

### Worker (Dev)
```bash
cd worker
npm install
# Configurar secretos locales en .dev.vars
echo 'SENDGRID_API_KEY=tu_key' > .dev.vars
echo 'WORKER_API_KEY=tu_key' >> .dev.vars
wrangler dev
# Worker en http://localhost:8787
```

### Frontend (Dev)
```bash
cd frontend
# Editar config.js para apuntar a localhost:8080
wrangler dev
# Frontend en http://localhost:8788 (o puerto que asigne wrangler)
```

## 🌐 URLs de Producción (Completar tras despliegue)

| Componente | URL |
|------------|-----|
| Backend API | `https://inscripciones-backend.onrender.com` |
| Worker | `https://inscripciones-worker.<subdominio>.workers.dev` |
| Frontend | `https://inscripciones-frontend.<subdominio>.pages.dev` |

Ver `DEPLOY.md` para comandos exactos de despliegue.

## ✅ Cumplimiento Requisitos (R1-R6)

| Req | Descripción | Cómo se cumple |
|-----|-------------|----------------|
| **R1** | Backend Spring Boot + BD + Frontend | `backend/` (Spring Boot 3, JPA, PostgreSQL), `frontend/` (HTML/JS) |
| **R2** | Despliegue 100% por CLI | `render` (Backend Docker + PostgreSQL nativo), `wrangler` (Worker+Frontend) |
| **R3** | Worker Cloudflare + SendGrid | `worker/` con `wrangler deploy`, secretos CLI |
| **R4** | Agente IA ≥2 herramientas, LLM gratuito | `agent/` con Groq **o** Gemini, tools: `verificar_email_existente`, `validar_codigo_promo` |
| **R5** | SDD obligatorio | `specs/spec.md`, `plan.md`, `tasks.md` + commits `T0X: descripción` |
| **R6** | Funcionando en producción 09/12/2026 | `DEPLOY.md` con comandos, URLs documentadas |

## 🧪 Casos de Prueba (7 Exactos)

| # | Entrada | Estado | Errores | Herramientas |
|---|---------|--------|---------|--------------|
| 1 | `{"nombre":"A",...}` | RECHAZADO | Nombre < 2 chars | `[]` |
| 2 | Promo inválida | REVISION | Promo inválida | `[email, promo]` |
| 3 | Todo válido + DESC10 | APROBADO | `[]` | `[email, promo]` |
| 4 | Sin promo | APROBADO | `[]` | `[email]` |
| 5 | Email `ocupado@mail.com` | RECHAZADO | Email existe | `[email]` |
| 6 | Tool falla | REVISION | Tool failure | `[email]` |
| 7 | Todos null/inválidos | RECHAZADO | 3 errores | `[]` |

**Demo manual**: nombre `asdf` → REVISION (nombre ambiguo)

## 🔐 Variables de Entorno Requeridas

Ver `.env.example` para template completo. Principales:

```bash
# Backend (Render env vars)
# DATABASE_URL inyectado automáticamente por Render (--postgresql-link)

# Proveedor LLM: groq | gemini
LLM_PROVIDER=groq

# --- Groq (OpenAI-compatible) ---
LLM_BASE_URL=https://api.groq.com/openai/v1
LLM_API_KEY=gsk_...
LLM_MODEL=llama-3.3-70b-versatile

# --- Google AI Studio (Gemini) ---
# GEMINI_API_KEY=...
# GEMINI_MODEL=gemini-1.5-flash
# GEMINI_TIMEOUT_SECONDS=30

# Comunes
WORKER_URL=https://.../notificar
WORKER_API_KEY=...
FRONTEND_URL=https://...

# Worker (wrangler secret put)
SENDGRID_API_KEY=SG...
WORKER_API_KEY=...

# Worker (wrangler.jsonc vars)
SENDER_EMAIL=noreply@tudominio.com
```

## 📦 Despliegue Rápido (Resumen)

```bash
# 1. Backend (Render) - crea BD PostgreSQL y servicio web en un paso
render login && render services create --type web --name inscripciones-backend \
  --repo <TU_USUARIO_GITHUB>/inscripciones --branch main \
  --dockerfile-path backend/Dockerfile --plan free --region oregon \
  --auto-deploy true --postgresql-link inscripciones-db

# Configurar variables en Render (DATABASE_URL se inyecta solo)
# --- OPCIÓN A: Groq ---
render env set LLM_PROVIDER="groq" --service inscripciones-backend
render env set LLM_API_KEY="gsk_..." --service inscripciones-backend
# --- OPCIÓN B: Google AI Studio (Gemini) ---
# render env set LLM_PROVIDER="gemini" --service inscripciones-backend
# render env set GEMINI_API_KEY="..." --service inscripciones-backend

render env set WORKER_API_KEY="<openssl rand -hex 32>" --service inscripciones-backend
# ... WORKER_URL y FRONTEND_URL se ponen después

render deploys create --service inscripciones-backend --wait

# 2. Worker (Cloudflare)
cd worker && wrangler secret put SENDGRID_API_KEY && wrangler secret put WORKER_API_KEY && wrangler deploy
# Anotar WORKER_URL real → actualizar en Render + redeploy

# 3. Frontend (Cloudflare Pages)
echo "window.API_BASE_URL = 'https://inscripciones-backend.onrender.com/api';" > ../frontend/config.js
cd ../frontend && wrangler deploy
# Anotar FRONTEND_URL real → actualizar en Render + redeploy final
```

Ver `DEPLOY.md` para versión detallada con todos los comandos exactos.

## 📝 Licencia

Proyecto educativo para evaluación SENA ADSO - Spec-Driven Development.