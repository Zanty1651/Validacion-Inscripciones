# Plan de Arquitectura y Decisiones Técnicas

## 1. Arquitectura General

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
               │  Local (Java)   │           │  (Groq + Tools) │           │  (MySQL/H2)     │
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

**Flujo de datos**:
1. Frontend → Backend POST `/api/inscripciones`
2. Backend: Normalizar → Validar local → Si OK: Agente IA → Decisión final → Guardar si APROBADO → Llamar Worker (async, fire-and-forget) → Responder

---

## 2. Decisiones Técnicas

### 2.1 Backend

| Aspecto | Decisión | Justificación |
|---------|----------|---------------|
| **Framework** | Spring Boot 3.2+ | Estándar, maduro, soporte nativo RestClient |
| **Build** | Maven | Requerido por spec |
| **Perfiles** | `local` (H2), `prod` (MySQL/TiDB) | Sin Docker, H2 en memoria para tests/local |
| **DDL** | `update` + `CommandLineRunner` seed | Simple, sin migraciones complejas |
| **Validación** | Bean Validation + código manual | Validaciones locales específicas (orden, acumulación) |
| **Cliente HTTP IA** | Spring `RestClient` (sincrónico) | Nativo, sin dependencias extra, timeout configurable |
| **Agente** | Paquete `agent` con interfaz `LlmClient` + implementación `GroqClient` + `AgentExecutor` | Testabilidad: mock `LlmClient` en tests |
| **Prompt** | Archivo `src/main/resources/prompts/agente-validador.txt` | Externalizado, fácil de ajustar |
| **CORS** | `@CrossOrigin` configurable via `FRONTEND_URL` | Requisito spec |

### 2.2 Base de Datos

| Entidad | Tabla | Claves / Índices |
|---------|-------|------------------|
| Promocion | `promociones` | PK: `codigo` |
| Inscripcion | `inscripciones` | PK: `id` (AUTO_INCREMENT), UK: `email` |

- **Prod**: TiDB Cloud Starter → JDBC `jdbc:mysql://HOST:4000/DB?sslMode=VERIFY_IDENTITY`
- **Local/Tests**: H2 `jdbc:h2:mem:testdb;MODE=MySQL;DB_CLOSE_DELAY=-1`
- **Driver**: `mysql-connector-j` (compat MySQL/TiDB)
- **Monto**: `BigDecimal` en Java → `DECIMAL(12,2)` en BD

### 2.3 Agente IA

| Componente | Detalle |
|------------|---------|
| **Proveedor** | Groq (gratuito, OpenAI-compatible) |
| **Base URL** | `https://api.groq.com/openai/v1` (configurable via `LLM_BASE_URL`) |
| **Modelo** | `llama-3.3-70b-versatile` (o vigente con tool use) via `LLM_MODEL` |
| **Auth** | `Authorization: Bearer {LLM_API_KEY}` |
| **Parámetros** | `temperature=0`, `max_tokens=300`, timeout 20s |
| **Tool Calling** | Formato OpenAI `tools` array + `tool_choice: "auto"` |
| **Bucle** | Máx 4 iteraciones, registra `herramientas_usadas` desde ejecutor |
| **Fallo** | Cualquier error (HTTP, JSON, timeout, 429) → dictamen con error de revisión |

**Herramientas (Function Calling)**:
```json
[
  {"type":"function","function":{"name":"verificar_email_existente","description":"Verifica si un email ya está registrado","parameters":{"type":"object","properties":{"email":{"type":"string"}}, "required":["email"]}}},
  {"type":"function","function":{"name":"validar_codigo_promo","description":"Valida un código promocional","parameters":{"type":"object","properties":{"codigo":{"type":"string"}}, "required":["codigo"]}}}
]
```

### 2.4 Worker Cloudflare

- **Runtime**: Cloudflare Workers (JavaScript)
- **Auth**: Header `x-api-key` = `WORKER_API_KEY`
- **Email**: SendGrid API v3 (`/v3/mail/send`)
- **Secretos**: `wrangler secret put SENDGRID_API_KEY`, `wrangler secret put WORKER_API_KEY`
- **Config**: `SENDER_EMAIL` en `wrangler.jsonc`
- **Timeout**: 5s desde backend (RestClient)

### 2.5 Frontend

- **Estructura**: `index.html`, `styles.css`, `app.js`, `config.js`
- **Deploy**: Cloudflare Pages / Workers Assets via `wrangler deploy`
- **Config**: `config.js` con `API_BASE_URL` (inyectado en build o variable)

---

## 3. Supuestos (Registrados Aquí Según Regla #8)

1. **Modelo Groq**: Se asume `llama-3.3-70b-versatile` soporta tool calling. Si no, se cambiará `LLM_MODEL` a uno que sí (ej. `llama-3.1-70b-versatile`).
2. **TiDB CLI**: Se asume `ticloud` o `ti` está disponible. Comandos exactos se validarán en `DEPLOY.md` tras probar.
3. **Render CLI**: `render` CLI disponible; flags exactos se confirmarán con `render help`.
4. **SendGrid**: Cuenta gratuita con API key y remitente verificado (`SENDER_EMAIL`).
5. **Cloudflare**: Cuenta con Workers y Pages habilitados; `wrangler` autenticado.
6. **Puerto local**: 8080 (Spring Boot default), frontend servido por Wrangler dev o estático.
7. **CORS**: `FRONTEND_URL` = URL de producción del frontend (ej. `https://frontend.pages.dev`).
8. **Sin Docker local**: Perfil `local` usa H2; no hay `docker-compose.yml` ni Testcontainers.
9. **Variables de entorno**: Todas en `.env.example`; secretos nunca en repo.
10. **Java 17**: Disponible en PATH tanto local como en Render.

---

## 4. Estructura de Directorios

```
.
├── backend/
│   ├── src/main/java/com/example/inscripciones/
│   │   ├── controller/
│   │   ├── service/
│   │   ├── repository/
│   │   ├── model/
│   │   ├── dto/
│   │   ├── agent/
│   │   └── InscripcionesApplication.java
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   ├── application-local.yml
│   │   ├── application-prod.yml
│   │   └── prompts/agente-validador.txt
│   ├── src/test/java/... (tests JUnit 5)
│   ├── pom.xml
│   └── Dockerfile
├── worker/
│   ├── src/index.js
│   ├── wrangler.jsonc
│   └── package.json
├── frontend/
│   ├── index.html
│   ├── styles.css
│   ├── app.js
│   ├── config.js
│   └── wrangler.jsonc
├── specs/
│   ├── spec.md
│   ├── plan.md
│   └── tasks.md
├── DEPLOY.md
├── .env.example
└── README.md
```

---

## 5. Endpoints y Contratos

### Backend

| Método | Path | Request | Response |
|--------|------|---------|----------|
| POST | `/api/inscripciones` | `InscripcionRequest` | `InscripcionResponse{dictamen, inscripcion?}` |
| GET | `/api/inscripciones` | — | `List<InscripcionDTO>` |
| GET | `/api/inscripciones/existe` | `?email=` | `{existe: boolean}` |
| GET | `/api/promociones/{codigo}` | — | `{valido: boolean, descuento: number}` |

### Worker

| Método | Path | Headers | Body | Response |
|--------|------|---------|------|----------|
| POST | `/notificar` | `x-api-key` | `{para, nombre, estado, errores, montoFinal}` | 200 OK / 401 / 400 / 500 |

---

## 6. Variables de Entorno (Backend)

| Variable | Descripción | Requerida | Ejemplo |
|----------|-------------|-----------|---------|
| `DATABASE_URL` | JDBC URL MySQL/TiDB | Prod | `jdbc:mysql://host:4000/db?sslMode=VERIFY_IDENTITY` |
| `DB_USER` | Usuario BD (con prefijo TiDB) | Prod | `xxx.user` |
| `DB_PASSWORD` | Password BD | Prod | `***` |
| `LLM_BASE_URL` | Base URL API LLM | Sí | `https://api.groq.com/openai/v1` |
| `LLM_API_KEY` | API Key LLM | Sí | `gsk_...` |
| `LLM_MODEL` | Modelo a usar | Sí | `llama-3.3-70b-versatile` |
| `WORKER_URL` | URL Worker Cloudflare | Sí | `https://worker.workers.dev/notificar` |
| `WORKER_API_KEY` | Clave shared Worker | Sí | `wsk_...` |
| `FRONTEND_URL` | Origen CORS | Sí | `https://frontend.pages.dev` |
| `PORT` | Puerto servidor | No (default 8080) | `8080` |

---

## 7. Pruebas (Testing Strategy)

- **Perfil**: `local` (H2 MySQL mode)
- **Mock IA**: Interfaz `LlmClient` + `FakeLlmClient` en tests
- **Datos semilla en tests**: `ocupado@mail.com` existe; `DESC10` válido (10%), otros inválidos
- **Cobertura**: 7 casos exactos de la tabla de spec + demo manual `asdf`
- **Asserts**: Salida EXACTA (estado, errores[], herramientas_usadas[])