#!/usr/bin/env bash
# =============================================================================
# SETUP SECRETS - Validador de Inscripciones (PostgreSQL en Render)
# =============================================================================
# Ejecutar desde: /c/Users/Zanty/Validador de inscripciones/  (Git Bash en Windows)
# O desde Linux/macOS: cd ~/Validador\ de\ inscripciones && ./setup-secrets.sh
#
# INSTRUCCIONES:
# 1. chmod +x setup-secrets.sh
# 2. Completa TODAS las variables en la sección "CONFIGURACIÓN"
# 3. ./setup-secrets.sh
# =============================================================================

set -euo pipefail

# Colores
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
MAGENTA='\033[0;35m'
GRAY='\033[0;90m'
NC='\033[0m' # No Color

# =============================================================================
# CONFIGURACIÓN - COMPLETA ESTOS VALORES ANTES DE EJECUTAR
# =============================================================================

# --- PROVEEDOR LLM (groq | gemini) ---
llm_provider="groq"   # Cambiar a "gemini" para usar Google AI Studio

# --- Groq (LLM Gratis) ---
groq_api_key="gsk_XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"  # console.groq.com
groq_model="llama-3.3-70b-versatile"
groq_base_url="https://api.groq.com/openai/v1"

# --- Google AI Studio (Gemini - Gratis) ---
gemini_api_key="XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"  # aistudio.google.com/apikey
gemini_model="gemini-1.5-flash"
gemini_timeout=30

# --- SendGrid (Email) ---
sendgrid_api_key="SG.XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"  # SendGrid → Settings → API Keys
sender_email="noreply@tudominio.com"                          # Email verificado en SendGrid

# --- Cloudflare ---
cf_subdomain="tu-subdominio"                     # Tu subdominio Cloudflare
worker_name="inscripciones-worker"
frontend_name="inscripciones-frontend"

# --- Render ---
render_service_name="inscripciones-backend"
render_repo="TU_USUARIO_GITHUB/inscripciones"    # Tu repo GitHub
render_branch="main"

# =============================================================================
# GENERAR WORKER_API_KEY
# =============================================================================
worker_api_key=$(openssl rand -hex 32)
echo -e "${CYAN}WORKER_API_KEY generada: ${worker_api_key}${NC}"
echo -e "${YELLOW}GUARDA ESTA CLAVE - se usa en Render y Worker${NC}"

# =============================================================================
# URLs DERIVADAS
# =============================================================================
# NOTA: DATABASE_URL se inyecta AUTOMÁTICAMENTE por Render (--postgresql-link)
worker_url="https://${worker_name}.${cf_subdomain}.workers.dev/notificar"
frontend_url="https://${frontend_name}.${cf_subdomain}.pages.dev"
backend_url="https://${render_service_name}.onrender.com"

# =============================================================================
# FUNCIONES
# =============================================================================
confirm_step() {
    local msg="$1"
    echo -e "\n${msg}"
    read -p "¿Continuar? (s/n) " -n 1 -r
    echo
    [[ $REPLY =~ ^[Ss]$ ]]
}

run_cmd() {
    local cmd="$1"
    local desc="$2"
    echo -e "\n${GREEN}▶ ${desc}${NC}"
    echo -e "${GRAY}  ${cmd}${NC}"
    if eval "$cmd"; then
        echo -e "  ${GREEN}✓ OK${NC}"
    else
        echo -e "  ${RED}✗ ERROR${NC}"
        if ! confirm_step "¿Continuar de todos modos?"; then
            exit 1
        fi
    fi
}

# =============================================================================
# INICIO
# =============================================================================
echo -e "${CYAN}=============================================================================${NC}"
echo -e "${CYAN}  SETUP SECRETS - Validador de Inscripciones (PostgreSQL Render)${NC}"
echo -e "${CYAN}=============================================================================${NC}"
echo -e "${GRAY}Directorio de trabajo: $(pwd)${NC}"

if ! confirm_step "¿Has completado TODAS las variables en la sección CONFIGURACIÓN del script?"; then
    echo -e "${RED}Edita el script y completa las variables. Saliendo...${NC}"
    exit 1
fi

# =============================================================================
# PASO 1: Render - Crear BD PostgreSQL + servicio web
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 1: Render Backend + PostgreSQL ==========${NC}"

if confirm_step "¿Autenticar Render CLI? (abre navegador)"; then
    run_cmd "render login" "Autenticar Render CLI"
fi

if confirm_step "¿Crear servicio web Docker + BD PostgreSQL ligada? (--postgresql-link)"; then
    run_cmd "render services create \
  --type web \
  --name ${render_service_name} \
  --repo ${render_repo} \
  --branch ${render_branch} \
  --dockerfile-path backend/Dockerfile \
  --plan free \
  --region oregon \
  --auto-deploy true \
  --postgresql-link inscripciones-db" "Crear servicio Render (Docker + PostgreSQL)"
    echo -e "\n${YELLOW}⚠️ IMPORTANTE: Si la BD 'inscripciones-db' no existe, Render la crea gratis (plan Free).${NC}"
    echo -e "${YELLOW}   DATABASE_URL se inyecta AUTOMÁTICAMENTE en las env vars del servicio.${NC}"
fi

# Variables de entorno en Render (SIN DATABASE_URL, DB_USER, DB_PASSWORD)
declare -A env_vars=(
    ["LLM_PROVIDER"]="${llm_provider}"
    ["WORKER_URL"]="${worker_url}"
    ["WORKER_API_KEY"]="${worker_api_key}"
    ["FRONTEND_URL"]="${frontend_url}"
)

# Agregar variables específicas del proveedor
if [[ "${llm_provider}" == "gemini" ]]; then
    env_vars["GEMINI_API_KEY"]="${gemini_api_key}"
    env_vars["GEMINI_MODEL"]="${gemini_model}"
    env_vars["GEMINI_TIMEOUT_SECONDS"]="${gemini_timeout}"
else
    env_vars["LLM_BASE_URL"]="${groq_base_url}"
    env_vars["LLM_API_KEY"]="${groq_api_key}"
    env_vars["LLM_MODEL"]="${groq_model}"
fi

if confirm_step "¿Configurar variables de entorno en Render? (DATABASE_URL se inyecta sola)"; then
    for key in "${!env_vars[@]}"; do
        val="${env_vars[$key]}"
        run_cmd "render env set ${key}=\"${val}\" --service ${render_service_name}" "Set ${key}"
    done
fi

if confirm_step "¿Desplegar backend y esperar? (tarda varios minutos)"; then
    run_cmd "render deploys create --service ${render_service_name} --wait" "Deploy backend"
    run_cmd "render services list" "Ver URL del backend (anótala)"
fi

# =============================================================================
# PASO 2: Cloudflare Worker
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 2: Cloudflare Worker ==========${NC}"

if confirm_step "¿Autenticar Wrangler? (abre navegador)"; then
    run_cmd "wrangler login" "Autenticar Wrangler"
fi

cd worker

if confirm_step "¿Configurar secretos en Worker? (SENDGRID_API_KEY, WORKER_API_KEY)"; then
    run_cmd "wrangler secret put SENDGRID_API_KEY" "Secret: SendGrid API Key"
    run_cmd "wrangler secret put WORKER_API_KEY" "Secret: Worker API Key (la MISMA que en Render)"
fi

if confirm_step "¿Actualizar SENDER_EMAIL en wrangler.jsonc?"; then
    # Usa sed para actualizar el JSONC (requiere jq o sed cuidadoso)
    if command -v jq &> /dev/null; then
        jq --arg email "${sender_email}" '.vars.SENDER_EMAIL = $email' wrangler.jsonc > wrangler.jsonc.tmp && mv wrangler.jsonc.tmp wrangler.jsonc
    else
        sed -i "s/\"SENDER_EMAIL\"[[:space:]]*:[[:space:]]*\"[^\"]*\"/\"SENDER_EMAIL\": \"${sender_email}\"/" wrangler.jsonc
    fi
    echo -e "  ${GREEN}✓ wrangler.jsonc actualizado con SENDER_EMAIL=${sender_email}${NC}"
fi

if confirm_step "¿Desplegar Worker?"; then
    run_cmd "wrangler deploy" "Deploy Worker"
    echo -e "\n${YELLOW}⚠️ ANOTA la URL del Worker: https://${worker_name}.${cf_subdomain}.workers.dev${NC}"
    echo -e "${YELLOW}La endpoint completa es: ${worker_url}${NC}"
fi

cd ..

# =============================================================================
# PASO 3: Actualizar BACKEND con WORKER_URL real
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 3: Actualizar Backend con Worker URL ==========${NC}"

read -p $'\nPega la URL REAL del Worker (ej: https://inscripciones-worker.misub.workers.dev/notificar): ' real_worker_url
if [[ -n "${real_worker_url}" ]]; then
    run_cmd "render env set WORKER_URL=\"${real_worker_url}\" --service ${render_service_name}" "Actualizar WORKER_URL"
    run_cmd "render deploys create --service ${render_service_name} --wait" "Redeploy backend"
fi

# =============================================================================
# PASO 4: Frontend
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 4: Frontend Cloudflare Pages ==========${NC}"

read -p $'\nPega la URL REAL del Backend (ej: https://inscripciones-backend.onrender.com/api): ' real_backend_url
if [[ -n "${real_backend_url}" ]]; then
    echo "window.API_BASE_URL = '${real_backend_url}';" > frontend/config.js
    echo -e "  ${GREEN}✓ frontend/config.js actualizado${NC}"
fi

cd frontend

if confirm_step "¿Desplegar Frontend?"; then
    run_cmd "wrangler deploy" "Deploy Frontend"
    echo -e "\n${YELLOW}⚠️ ANOTA la URL del Frontend: https://${frontend_name}.${cf_subdomain}.pages.dev${NC}"
fi

cd ..

# =============================================================================
# PASO 5: Actualizar BACKEND con FRONTEND_URL real (CORS)
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 5: Actualizar CORS en Backend ==========${NC}"

read -p $'\nPega la URL REAL del Frontend (ej: https://inscripciones-frontend.misub.pages.dev): ' real_frontend_url
if [[ -n "${real_frontend_url}" ]]; then
    run_cmd "render env set FRONTEND_URL=\"${real_frontend_url}\" --service ${render_service_name}" "Actualizar FRONTEND_URL"
    run_cmd "render deploys create --service ${render_service_name} --wait" "Redeploy backend final"
fi

# =============================================================================
# PASO 6: Verificación E2E
# =============================================================================
echo -e "\n${MAGENTA}========== PASO 6: Verificación E2E ==========${NC}"

read -p $'\nURL final del Backend para tests (ej: https://inscripciones-backend.onrender.com): ' final_backend_url
if [[ -n "${final_backend_url}" ]]; then
    echo -e "\n${CYAN}--- Test 1: Health ---${NC}"
    run_cmd "curl \"${final_backend_url}/actuator/health\"" "Health check"

    echo -e "\n${CYAN}--- Test 2: Caso APROBADO (DESC10) ---${NC}"
    run_cmd "curl -X POST \"${final_backend_url}/api/inscripciones\" \
  -H \"Content-Type: application/json\" \
  -d '{\"nombre\":\"Ana Gómez\",\"email\":\"ana@mail.com\",\"codigo_promocional\":\"DESC10\",\"monto\":80000}'" "Test APROBADO"

    echo -e "\n${CYAN}--- Test 3: Caso REVISION (nombre ambiguo 'asdf') ---${NC}"
    run_cmd "curl -X POST \"${final_backend_url}/api/inscripciones\" \
  -H \"Content-Type: application/json\" \
  -d '{\"nombre\":\"asdf\",\"email\":\"test@mail.com\",\"monto\":1000}'" "Test REVISION"

    echo -e "\n${CYAN}--- Test 4: Lista inscripciones ---${NC}"
    run_cmd "curl \"${final_backend_url}/api/inscripciones\"" "Listar inscripciones"
fi

echo -e "\n${GREEN}=============================================================================${NC}"
echo -e "${GREEN}  ¡SETUP COMPLETO!${NC}"
echo -e "${GREEN}=============================================================================${NC}"
echo -e "${YELLOW}Próximos pasos manuales:${NC}"
echo -e "${GRAY}  1. Push a GitHub: git push -u origin main${NC}"
echo -e "${GRAY}  2. Verificar builds en Render/GitHub Actions${NC}"
echo -e "${GRAY}  3. Demo manual en frontend: nombre 'asdf' → REVISION${NC}"
echo -e "${GRAY}  4. Checklist R1-R6 antes del 09/12/2026${NC}"