# Guía de Despliegue (100% por CLI) - PostgreSQL en Render

Este documento contiene **todos los comandos exactos** para desplegar la aplicación completa en producción.
Ningún paso se hace desde paneles web (salvo lo indicado como "paso manual único").

**Cambio importante**: Se usa **PostgreSQL nativo de Render** (gratis en plan Free) en lugar de TiDB Cloud.
Render crea la BD automáticamente e inyecta `DATABASE_URL` en el servicio web.

---

## Prerrequisitos

- Cuenta en **Render** (para backend Docker + PostgreSQL gratis)
- Cuenta en **Cloudflare** (Workers + Pages)
- Cuenta en **SendGrid** (email gratis: 100/día)
- Cuenta en **Groq** (LLM gratis: console.groq.com) **O** Google AI Studio (aistudio.google.com)
- CLIs instaladas y autenticadas:
  - `render` (Render CLI)
  - `wrangler` (Cloudflare CLI)
- Java 17, Maven, Node.js 18+ localmente (para build/test)

---

## Variables de Entorno Requeridas

Copia `.env.example` a `.env` y completa todos los valores **antes** de empezar.

```bash
cp .env.example .env
# Edita .env con tus valores reales
```

---

## 1. Backend: Render (Docker + PostgreSQL nativo)

### 1.1 Autenticar Render CLI

```bash
render login
# Abre navegador para autorizar
```

### 1.2 Crear base de datos PostgreSQL en Render (gratis)

```bash
# Render CLI no tiene comando directo para crear BD, se hace desde el panel web
# Paso manual único: Panel Render → New → PostgreSQL → Name: inscripciones-db → Plan: Free
# Anotar: se crea automáticamente y se liga al servicio web en el siguiente paso
```

> **⚠️ Paso manual único**: Crear la BD PostgreSQL desde el panel web de Render (New → PostgreSQL → Free). No hay CLI para esto aún.

### 1.3 Crear servicio web (Docker) y ligar BD

```bash
# Desde la raíz del repo (donde está backend/Dockerfile)
# El flag --postgresql-link crea la BD y la liga automáticamente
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
```

> **Nota**: `--postgresql-link inscripciones-db` le dice a Render que cree/conecte la BD `inscripciones-db` y que inyecte `DATABASE_URL` automáticamente en las env vars del servicio web.

### 1.4 Configurar variables de entorno en Render

```bash
# Render YA inyecta DATABASE_URL automáticamente gracias a --postgresql-link
# NO necesitas configurar DATABASE_URL, DB_USER, DB_PASSWORD manualmente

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

# Variables comunes (ambas opciones):
render env set WORKER_URL="https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar" --service inscripciones-backend
render env set WORKER_API_KEY="<WORKER_API_KEY_GENERADO>" --service inscripciones-backend
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev" --service inscripciones-backend
```

> **Nota**: `WORKER_API_KEY` se genera en paso 2. `WORKER_URL` y `FRONTEND_URL` se ponen DESPUÉS de pasos 2 y 3 (puedes poner placeholders ahora y actualizar luego).
> **Elige una opción**: Comenta/descomenta según el proveedor que uses. Por defecto usa Groq.

### 1.5 Desplegar y esperar

```bash
render deploys create --service inscripciones-backend --wait
```

### 1.6 Verificar

```bash
# Obtener URL del backend
render services list
# Anotar: https://inscripciones-backend.onrender.com

# Test health
curl https://inscripciones-backend.onrender.com/actuator/health

# Test API
curl -X POST https://inscripciones-backend.onrender.com/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Test","email":"test@mail.com","monto":1000}'
```

---

## 2. Worker: Cloudflare Workers (SendGrid)

### 2.1 Autenticar Wrangler

```bash
wrangler login
# Abre navegador para autorizar
```

### 2.2 Generar WORKER_API_KEY (clave compartida Backend↔Worker)

```bash
openssl rand -hex 32
# Ejemplo: a1b2c3d4e5f678901234567890abcdef1234567890abcdef1234567890abcdef
# GUARDA ESTA CLAVE - úsala en Render (paso 1.4) Y en Worker (paso 2.3)
```

### 2.3 Configurar secretos en Worker (NO en wrangler.jsonc)

```bash
cd worker

# SendGrid API Key (crear en SendGrid → Settings → API Keys → Create Key → "Mail Send")
wrangler secret put SENDGRID_API_KEY
# > Pegar: SG.xxxxxxxxxxxxxxxxxxxxxxxx

# Worker API Key (la MISMA generada en paso 2.2)
wrangler secret put WORKER_API_KEY
# > Pegar: a1b2c3d4... (64 chars hex)
```

### 2.4 Configurar SENDER_EMAIL en `worker/wrangler.jsonc`

Edita `worker/wrangler.jsonc`:
```jsonc
{
  "vars": {
    "SENDER_EMAIL": "noreply@tudominio.com"
  }
}
```
- Debe ser un **email verificado en SendGrid** (Single Sender Verification o Domain Authentication).

### 2.5 Desplegar Worker

```bash
wrangler deploy
# Anotar la URL: https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev
# La endpoint completa es: https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar
```

### 2.6 Test Worker

```bash
curl -X POST https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar \
  -H "Content-Type: application/json" \
  -H "x-api-key: <WORKER_API_KEY>" \
  -d '{"para":"test@mail.com","nombre":"Test","estado":"APROBADO","errores":[],"montoFinal":10000}'
```

---

## 3. Actualizar Backend con WORKER_URL real

```bash
# Usa la URL real del Worker del paso 2.5
render env set WORKER_URL="https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar" --service inscripciones-backend
render deploys create --service inscripciones-backend --wait
```

---

## 4. Frontend: Cloudflare Pages

### 4.1 Configurar API_BASE_URL para producción

```bash
# Editar frontend/config.js con la URL real del backend (del paso 1.6)
echo "window.API_BASE_URL = 'https://inscripciones-backend.onrender.com/api';" > frontend/config.js
```

### 4.2 Desplegar Frontend

```bash
cd frontend
wrangler deploy
# Anotar la URL: https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev
cd ..
```

---

## 5. Actualizar Backend con FRONTEND_URL real (CORS)

```bash
# Usa la URL real del Frontend del paso 4.2
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev" --service inscripciones-backend
render deploys create --service inscripciones-backend --wait
```

---

## 6. Verificación Final (Checklist R1-R6)

| Req | Verificación |
|-----|--------------|
| R1 | Backend Spring Boot + PostgreSQL (Render) + Frontend funcionando |
| R2 | Todo desplegado por CLI (render, wrangler) - **sin TiDB** |
| R3 | Worker Cloudflare + SendGrid enviando emails |
| R4 | Agente IA con 2 herramientas, Groq gratuito |
| R5 | Specs en `specs/`, commits `T0X: descripción` |
| R6 | URLs producción accesibles, demo completa |

### URLs de Producción (completar tras despliegue)

- Backend: `https://inscripciones-backend.onrender.com`
- Worker: `https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev`
- Frontend: `https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev`

### Test E2E en Producción

```bash
BACKEND="https://inscripciones-backend.onrender.com"

# 1. Caso APROBADO
curl -X POST $BACKEND/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Ana Gómez","email":"ana@mail.com","codigo_promocional":"DESC10","monto":80000}'

# 2. Caso REVISION (nombre ambiguo)
curl -X POST $BACKEND/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"asdf","email":"test@mail.com","monto":1000}'

# 3. Verificar lista
curl $BACKEND/api/inscripciones

# 4. Abrir frontend en navegador y probar formulario
```

---

## 7. Comandos Útiles Post-Despliegue

### Logs

```bash
# Backend (Render)
render logs tail --service inscripciones-backend

# Worker
wrangler tail
```

### Redeploy

```bash
# Backend
render deploys create --service inscripciones-backend --wait

# Worker
cd worker && wrangler deploy

# Frontend
cd frontend && wrangler deploy
```

### Base de Datos (Render PostgreSQL)

```bash
# Render no da acceso directo por CLI a la BD en plan Free
# Opción A: Panel Render → inscripciones-db → Connect → External Connection String
# Opción B: Usar psql con la connection string del panel
# psql "postgres://user:pass@host:port/db?sslmode=require"
```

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

## Nota sobre Secretos

**NUNCA** commitees secretos al repositorio. Usa:
- `.env` local (en `.gitignore`)
- `wrangler secret put` para Worker
- `render env set` para Backend
- **BD PostgreSQL**: Render gestiona credenciales automáticamente via `DATABASE_URL`