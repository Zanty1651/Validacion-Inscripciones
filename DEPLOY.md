# Guía de Despliegue (100% por CLI)

Este documento contiene **todos los comandos exactos** para desplegar la aplicación completa en producción.
Ningún paso se hace desde paneles web (salvo lo indicado como "paso manual único").

---

## Prerrequisitos

- Cuenta en **TiDB Cloud** (plan Starter gratuito)
- Cuenta en **Render** (para backend Docker)
- Cuenta en **Cloudflare** (Workers + Pages)
- Cuenta en **SendGrid** (email gratis: 100/día)
- CLIs instaladas y autenticadas:
  - `ticloud` o `ti` (TiDB Cloud CLI)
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

## 1. Base de Datos: TiDB Cloud Starter

### 1.1 Autenticar CLI
```bash
# Verificar qué CLI está instalada
ticloud --help
# o
ti --help

# Autenticar (abre navegador)
ticloud auth login
# o
ti auth login
```

### 1.2 Crear instancia Starter (gratis)
```bash
# Usar ticloud o ti según cuál tengas
ticloud cluster create \
  --name inscripciones-db \
  --provider aws \
  --region us-east-1 \
  --tier starter \
  --root-password "<GENERA_UNA_CONTRASEÑA_SEGURA>" \
  --display-name "Inscripciones DB"

# Esperar a que esté ACTIVE (puede tardar 5-10 min)
ticloud cluster list
```

> **⚠️ Paso manual único**: Si la CLI no permite generar la contraseña root, créala desde el panel web de TiDB Cloud en "Cluster Settings > Reset Password". Documenta la contraseña.

### 1.3 Obtener credenciales de conexión
```bash
# Obtener host y detalles
ticloud cluster info inscripciones-db

# Anotar:
# - Host (ej: xxxxxx.us-east-1.aws.tidbcloud.com)
# - Puerto: 4000
# - Usuario: raíz con prefijo (ej: 2aBcDeF.root)
# - Base de datos: test (default) o crea una: CREATE DATABASE inscripciones;
```

### 1.4 Configurar variables BD
```bash
# En tu .env:
DATABASE_URL=jdbc:mysql://<HOST>:4000/inscripciones?sslMode=VERIFY_IDENTITY
DB_USER=<USUARIO_CON_PREFIJO>  # ej: 2aBcDeF.root
DB_PASSWORD=<PASSWORD_ROOT>
```

---

## 2. Backend: Render (Docker)

### 2.1 Autenticar Render CLI
```bash
render login
# Abre navegador para autorizar
```

### 2.2 Crear servicio web (Docker)
```bash
# Desde la raíz del repo (donde está backend/Dockerfile)
render services create \
  --type web \
  --name inscripciones-backend \
  --repo <TU_USUARIO_GITHUB>/inscripciones \
  --branch main \
  --dockerfile-path backend/Dockerfile \
  --plan free \
  --region oregon \
  --auto-deploy true
```

### 2.3 Configurar variables de entorno en Render
```bash
# Una por una (o usa render env set --help para batch)
render env set DATABASE_URL="jdbc:mysql://<HOST>:4000/inscripciones?sslMode=VERIFY_IDENTITY" --service inscripciones-backend
render env set DB_USER="<USUARIO_CON_PREFIJO>" --service inscripciones-backend
render env set DB_PASSWORD="<PASSWORD_ROOT>" --service inscripciones-backend
render env set LLM_BASE_URL="https://api.groq.com/openai/v1" --service inscripciones-backend
render env set LLM_API_KEY="<TU_GROQ_API_KEY>" --service inscripciones-backend
render env set LLM_MODEL="llama-3.3-70b-versatile" --service inscripciones-backend
render env set WORKER_URL="https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar" --service inscripciones-backend
render env set WORKER_API_KEY="<WORKER_API_KEY_GENERADO>" --service inscripciones-backend
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev" --service inscripciones-backend
```

> **Nota**: `WORKER_API_KEY` se genera en paso 3. `FRONTEND_URL` en paso 4.

### 2.4 Desplegar y esperar
```bash
render deploys create --service inscripciones-backend --wait
```

### 2.5 Verificar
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

## 3. Worker: Cloudflare Workers (SendGrid)

### 3.1 Autenticar Wrangler
```bash
wrangler login
# Abre navegador para autorizar
```

### 3.2 Configurar secretos (NO en wrangler.jsonc)
```bash
cd worker

# SendGrid API Key (crear en SendGrid > Settings > API Keys)
wrangler secret put SENDGRID_API_KEY
# Pegar la key cuando pida

# Worker API Key (genera una al azar, ej: openssl rand -hex 32)
wrangler secret put WORKER_API_KEY
# Pegar la key cuando pida
```

### 3.3 Configurar SENDER_EMAIL en wrangler.jsonc
```bash
# Editar worker/wrangler.jsonc y poner tu email verificado en SendGrid
# "vars": { "SENDER_EMAIL": "noreply@tudominio.com" }
```

### 3.4 Desplegar Worker
```bash
wrangler deploy
# Anotar la URL: https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev
# La endpoint completa es: https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar
```

### 3.5 Test Worker
```bash
curl -X POST https://inscripciones-worker.<TU_SUBDOMINIO>.workers.dev/notificar \
  -H "Content-Type: application/json" \
  -H "x-api-key: <WORKER_API_KEY>" \
  -d '{"para":"test@mail.com","nombre":"Test","estado":"APROBADO","errores":[],"montoFinal":10000}'
```

---

## 4. Frontend: Cloudflare Pages

### 4.1 Configurar API_BASE_URL para producción
```bash
# Editar frontend/config.js
window.API_BASE_URL = 'https://inscripciones-backend.onrender.com/api';
```

### 4.2 Desplegar Frontend
```bash
cd frontend
wrangler deploy
# Anotar la URL: https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev
```

### 4.3 Actualizar CORS en Backend
```bash
# Actualizar FRONTEND_URL en Render con la URL real del frontend
render env set FRONTEND_URL="https://inscripciones-frontend.<TU_SUBDOMINIO>.pages.dev" --service inscripciones-backend

# Redesplegar backend
render deploys create --service inscripciones-backend --wait
```

---

## 5. Verificación Final (Checklist R1-R6)

| Req | Verificación |
|-----|--------------|
| R1 | Backend Spring Boot + MySQL + Frontend funcionando |
| R2 | Todo desplegado por CLI (ticloud/ti, render, wrangler) |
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
# 1. Caso APROBADO
curl -X POST <BACKEND_URL>/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"Ana Gómez","email":"ana@mail.com","codigo_promocional":"DESC10","monto":80000}'

# 2. Caso REVISION (nombre ambiguo)
curl -X POST <BACKEND_URL>/api/inscripciones \
  -H "Content-Type: application/json" \
  -d '{"nombre":"asdf","email":"test@mail.com","monto":1000}'

# 3. Verificar lista
curl <BACKEND_URL>/api/inscripciones

# 4. Abrir frontend en navegador y probar formulario
```

---

## 6. Comandos Útiles Post-Despliegue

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

### Base de Datos
```bash
# Conectar a TiDB (requiere MySQL client + SSL cert)
mysql -h <HOST> -P 4000 -u <USER> -p --ssl-mode=VERIFY_IDENTITY --ssl-ca=<CA_CERT> inscripciones
```

---

## Troubleshooting Común

| Problema | Solución |
|----------|----------|
| Backend no conecta a TiDB | Verificar `sslMode=VERIFY_IDENTITY`, usuario con prefijo, IP permitida en TiDB |
| Worker 401 | Verificar `WORKER_API_KEY` coincide en backend y worker |
| CORS error | Verificar `FRONTEND_URL` exacta (sin barra final) en backend |
| Email no llega | Verificar SendGrid API key, remitente verificado, logs `wrangler tail` |
| Agente falla (429) | Groq free tier tiene límites; esperar o cambiar modelo en `LLM_MODEL` |

---

## Nota sobre Secretos

**NUNCA** commitees secretos al repositorio. Usa:
- `.env` local (en `.gitignore`)
- `wrangler secret put` para Worker
- `render env set` para Backend
- Panel TiDB para contraseña BD (si CLI no permite)