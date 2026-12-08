# Referencia Rápida de Comandos - Secrets & Variables (PostgreSQL en Render)

> Copia/pega estos bloques en tu terminal **después** de reemplazar los valores entre `< >`.

---

## 1. Render Backend (CLI `render`) - **Un solo comando crea BD + Servicio**

```bash
# Autenticar
render login

# Crear servicio Docker + BD PostgreSQL ligada (gratis, plan Free)
# --postgresql-link crea la BD 'inscripciones-db' e inyecta DATABASE_URL automáticamente
render services create \
  --type web \
  --name inscripciones-backend \
  --repo <TU_USUARIO_GITHUB>/inscripciones \
  --branch main \
  --dockerfile-path backend/Dockerfile \
  --plan free \
  --region oregon \
  --auto-deploy true \
  --postgresql-link inscripciones-db

# --- OPCIÓN A: Groq (OpenAI-compatible) ---
render env set LLM_PROVIDER="groq" --service inscripciones-backend
render env set LLM_BASE_URL="https://api.groq.com/openai/v1" --service inscripciones-backend
render env set LLM_API_KEY="<TU_GROQ_API_KEY>" --service inscripciones-backend
render env set LLM_MODEL="llama-3.3-70b-versatile" --service inscripciones-backend

# --- OPCIÓN B: Google AI Studio (Gemini) ---
# render env set LLM_PROVIDER="gemini" --service inscripciones-backend
# render env set GEMINI_API_KEY="<TU_GEMINI_API_KEY>" --service inscripciones-backend
# render env set GEMINI_MODEL="gemini-1.5-flash" --service inscripciones-backend
# render env set GEMINI_TIMEOUT_SECONDS="30" --service inscripciones-backend

# Variables comunes (ambas opciones, DATABASE_URL se inyecta SOLA)
render env set WORKER_URL="https://inscripciones-worker.<TU_SUB>.workers.dev/notificar" --service inscripciones-backend
render env set WORKER_API_KEY="<WORKER_API_KEY_64_CHARS>" --service inscripciones-backend
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUB>.pages.dev" --service inscripciones-backend

# Deploy y esperar
render deploys create --service inscripciones-backend --wait

# Ver URL backend
render services list
```

---

## 2. Cloudflare Worker (CLI `wrangler`)

```bash
# Autenticar
wrangler login

cd worker

# Secrets (NO en wrangler.jsonc)
wrangler secret put SENDGRID_API_KEY
# > Pega: SG.xxxxxxxxxxxxxxxxxxxxxxxx

wrangler secret put WORKER_API_KEY
# > Pega: <WORKER_API_KEY_64_CHARS_IGUAL_QUE_EN_RENDER>

# Variable SENDER_EMAIL en wrangler.jsonc (editar archivo)
# "vars": { "SENDER_EMAIL": "noreply@tudominio.com" }

# Deploy
wrangler deploy
# Anota: https://inscripciones-worker.<TU_SUB>.workers.dev
# Endpoint: https://inscripciones-worker.<TU_SUB>.workers.dev/notificar

cd ..
```

---

## 3. Actualizar Backend con Worker URL real

```bash
render env set WORKER_URL="https://inscripciones-worker.<TU_SUB>.workers.dev/notificar" --service inscripciones-backend
render deploys create --service inscripciones-backend --wait
```

---

## 4. Frontend (Cloudflare Pages)

```bash
# Editar config.js ANTES de deploy
echo "window.API_BASE_URL = 'https://inscripciones-backend.onrender.com/api';" > frontend/config.js

cd frontend
wrangler deploy
# Anota: https://inscripciones-frontend.<TU_SUB>.pages.dev
cd ..
```

---

## 5. Actualizar Backend con Frontend URL real (CORS)

```bash
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUB>.pages.dev" --service inscripciones-backend
render deploys create --service inscripciones-backend --wait
```

---

## 6. Tests E2E en Producción

```bash
BACKEND="https://inscripciones-backend.onrender.com"

# Health
curl $BACKEND/actuator/health

# APROBADO (DESC10 = 10% desc)
curl -X POST $BACKEND/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Ana Gómez","email":"ana@mail.com","codigo_promocional":"DESC10","monto":80000}'

# REVISION (nombre ambiguo "asdf")
curl -X POST $BACKEND/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"asdf","email":"test@mail.com","monto":1000}'

# Lista
curl $BACKEND/api/inscripciones
```

---

## 7. Worker Test Directo

```bash
curl -X POST https://inscripciones-worker.<TU_SUB>.workers.dev/notificar \
  -H "Content-Type: application/json" \
  -H "x-api-key: <WORKER_API_KEY>" \
  -d '{"para":"test@mail.com","nombre":"Test","estado":"APROBADO","errores":[],"montoFinal":10000}'
```

---

## Generar WORKER_API_KEY (ejecutar UNA vez)

```bash
# Linux/macOS/Git Bash
openssl rand -hex 32

# PowerShell
openssl rand -hex 32
# Guarda la salida (64 chars hex) - úsala en Render Y Worker
```

---

## Variables en `.env.example` (para referencia local)

```bash
# Backend (Render env vars)
# DATABASE_URL inyectado automáticamente por Render (--postgresql-link)

# --- Proveedor LLM (groq | gemini) ---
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
WORKER_URL=https://inscripciones-worker.<TU_SUB>.workers.dev/notificar
WORKER_API_KEY=<CLAVE_64_CHARS>
FRONTEND_URL=https://inscripciones-frontend.<TU_SUB>.pages.dev

# Worker (wrangler secret put)
# SENDGRID_API_KEY=SG...
# WORKER_API_KEY=<CLAVE_64_CHARS_IGUAL>

# Worker (wrangler.jsonc vars)
# SENDER_EMAIL=noreply@tudominio.com
```

---

## Checklist Final (R1-R6)

| Req | Verificación |
|-----|--------------|
| R1 | Backend Spring Boot + PostgreSQL (Render) + Frontend funcionando |
| R2 | Todo desplegado por CLI (`render`, `wrangler`) - **sin TiDB** |
| R3 | Worker Cloudflare + SendGrid enviando emails |
| R4 | Agente IA con 2 herramientas, Groq gratuito |
| R5 | Specs en `specs/`, commits `T0X: descripción` |
| R6 | URLs producción accesibles, demo completa (`asdf` → REVISION) |

---

## Troubleshooting Común

| Problema | Solución |
|----------|----------|
| Backend no conecta a BD | Verificar que `--postgresql-link` se usó al crear el servicio; `DATABASE_URL` se inyecta solo |
| Worker 401 | Verificar `WORKER_API_KEY` coincide en backend (Render env) y worker (`wrangler secret put`) |
| CORS error | Verificar `FRONTEND_URL` exacta (sin barra final) en backend |
| Email no llega | Verificar SendGrid API key, remitente verificado, logs `wrangler tail` |
| Agente falla (429) | Groq free tier tiene límites; esperar, cambiar modelo en `LLM_MODEL`, o cambiar a `LLM_PROVIDER=gemini` con Google AI Studio |
| Migraciones fallan | `ddl-auto: update` crea tablas automáticamente; revisar logs Render |

---

**Fecha límite: 09/12/2026**