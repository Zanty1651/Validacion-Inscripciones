<#
=============================================================================
SETUP SECRETS - Validador de Inscripciones (PostgreSQL en Render)
=============================================================================
Script PowerShell para configurar TODOS los secrets/variables de entorno.
Ejecutar desde: C:\Users\Zanty\Validador de inscripciones\

INSTRUCCIONES:
1. Completa TODAS las variables en la sección "CONFIGURACIÓN" (líneas 30-65)
2. Ejecuta en PowerShell: .\setup-secrets.ps1
3. El script te pedirá confirmación antes de cada paso crítico
=============================================================================
#>

# =============================================================================
# CONFIGURACIÓN - COMPLETA ESTOS VALORES ANTES DE EJECUTAR
# =============================================================================

# --- PROVEEDOR LLM (groq | gemini) ---
$llmProvider     = "groq"   # Cambiar a "gemini" para usar Google AI Studio

# --- Groq (LLM Gratis) ---
$groqApiKey      = "gsk_XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"  # console.groq.com
$groqModel       = "llama-3.3-70b-versatile"
$groqBaseUrl     = "https://api.groq.com/openai/v1"

# --- Google AI Studio (Gemini - Gratis) ---
$geminiApiKey    = "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"  # aistudio.google.com/apikey
$geminiModel     = "gemini-1.5-flash"
$geminiTimeout   = 30

# --- SendGrid (Email) ---
$sendgridApiKey  = "SG.XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"   # SendGrid → Settings → API Keys
$senderEmail     = "noreply@tudominio.com"                     # Email verificado en SendGrid

# --- Cloudflare (Worker + Frontend) ---
$cfSubdomain     = "tu-subdominio"              # Tu subdominio Cloudflare (ej: miusuario)
$workerName      = "inscripciones-worker"
$frontendName    = "inscripciones-frontend"

# --- Render (Backend) ---
$renderServiceName = "inscripciones-backend"
$renderRepo        = "TU_USUARIO_GITHUB/inscripciones"  # Tu repo GitHub
$renderBranch      = "main"

# =============================================================================
# GENERAR WORKER_API_KEY (clave compartida Backend↔Worker)
# =============================================================================
$workerApiKey = (openssl rand -hex 32)
Write-Host "WORKER_API_KEY generada: $workerApiKey" -ForegroundColor Cyan
Write-Host "GUARDA ESTA CLAVE - se usa en Render y Worker" -ForegroundColor Yellow

# =============================================================================
# URLs DERIVADAS (se completan tras deploys)
# =============================================================================
# NOTA: DATABASE_URL se inyecta AUTOMÁTICAMENTE por Render (--postgresql-link)
$workerUrl        = "https://$workerName.$cfSubdomain.workers.dev/notificar"
$frontendUrl      = "https://$frontendName.$cfSubdomain.pages.dev"
$backendUrl       = "https://$renderServiceName.onrender.com"  # Render asigna este patrón

# =============================================================================
# FUNCIONES AUXILIARES
# =============================================================================
function ConfirmStep($message) {
    $response = Read-Host "`n$message `n¿Continuar? (s/n)"
    return $response -eq 's'
}

function RunCmd($cmd, $description) {
    Write-Host "`n▶ $description" -ForegroundColor Green
    Write-Host "  $cmd" -ForegroundColor Gray
    try {
        Invoke-Expression $cmd
        Write-Host "  ✓ OK" -ForegroundColor Green
    } catch {
        Write-Host "  ✗ ERROR: $_" -ForegroundColor Red
        if (-not (ConfirmStep "¿Continuar de todos modos?")) { exit 1 }
    }
}

# =============================================================================
# INICIO
# =============================================================================
Write-Host "=============================================================================" -ForegroundColor Cyan
Write-Host "  SETUP SECRETS - Validador de Inscripciones (PostgreSQL Render)" -ForegroundColor Cyan
Write-Host "=============================================================================" -ForegroundColor Cyan
Write-Host "Directorio de trabajo: $(Get-Location)" -ForegroundColor Gray

if (-not (ConfirmStep "¿Has completado TODAS las variables en la sección CONFIGURACIÓN del script?")) {
    Write-Host "Edita el script y completa las variables. Saliendo..." -ForegroundColor Red
    exit 1
}

# =============================================================================
# PASO 1: Render - Crear BD PostgreSQL + servicio web
# =============================================================================
Write-Host "`n========== PASO 1: Render Backend + PostgreSQL ==========" -ForegroundColor Magenta

if (ConfirmStep "¿Autenticar Render CLI? (abre navegador)") {
    RunCmd "render login" "Autenticar Render CLI"
}

if (ConfirmStep "¿Crear servicio web Docker + BD PostgreSQL ligada? (--postgresql-link)") {
    $cmd = @"
render services create `
  --type web `
  --name $renderServiceName `
  --repo $renderRepo `
  --branch $renderBranch `
  --dockerfile-path backend/Dockerfile `
  --plan free `
  --region oregon `
  --auto-deploy true `
  --postgresql-link inscripciones-db
"@
    RunCmd $cmd "Crear servicio Render (Docker + PostgreSQL)"
    Write-Host "`n⚠️ IMPORTANTE: Si la BD 'inscripciones-db' no existe, Render la crea gratis (plan Free)." -ForegroundColor Yellow
    Write-Host "   DATABASE_URL se inyecta AUTOMÁTICAMENTE en las env vars del servicio." -ForegroundColor Yellow
}

# Variables de entorno en Render (SIN DATABASE_URL, DB_USER, DB_PASSWORD)
$envVars = @{
    "LLM_PROVIDER"      = $llmProvider
    "WORKER_URL"        = $workerUrl
    "WORKER_API_KEY"    = $workerApiKey
    "FRONTEND_URL"      = $frontendUrl
}

# Agregar variables específicas del proveedor
if ($llmProvider -eq "gemini") {
    $envVars["GEMINI_API_KEY"]    = $geminiApiKey
    $envVars["GEMINI_MODEL"]      = $geminiModel
    $envVars["GEMINI_TIMEOUT_SECONDS"] = $geminiTimeout
} else {
    $envVars["LLM_BASE_URL"]      = $groqBaseUrl
    $envVars["LLM_API_KEY"]       = $groqApiKey
    $envVars["LLM_MODEL"]         = $groqModel
}

if (ConfirmStep "¿Configurar variables de entorno en Render? (DATABASE_URL se inyecta sola)") {
    foreach ($key in $envVars.Keys) {
        $val = $envVars[$key]
        RunCmd "render env set $key=`"$val`" --service $renderServiceName" "Set $key"
    }
}

if (ConfirmStep "¿Desplegar backend y esperar? (tarda varios minutos)") {
    RunCmd "render deploys create --service $renderServiceName --wait" "Deploy backend"
    RunCmd "render services list" "Ver URL del backend (anótala)"
}

# =============================================================================
# PASO 2: Cloudflare Worker
# =============================================================================
Write-Host "`n========== PASO 2: Cloudflare Worker ==========" -ForegroundColor Magenta

if (ConfirmStep "¿Autenticar Wrangler? (abre navegador)") {
    RunCmd "wrangler login" "Autenticar Wrangler"
}

Set-Location "worker"

if (ConfirmStep "¿Configurar secretos en Worker? (SENDGRID_API_KEY, WORKER_API_KEY)") {
    RunCmd "wrangler secret put SENDGRID_API_KEY" "Secret: SendGrid API Key"
    RunCmd "wrangler secret put WORKER_API_KEY" "Secret: Worker API Key (la MISMA que en Render)"
}

if (ConfirmStep "¿Actualizar SENDER_EMAIL en wrangler.jsonc?") {
    $jsonc = Get-Content "wrangler.jsonc" -Raw
    $jsonc = $jsonc -replace '"SENDER_EMAIL"\s*:\s*".*?"', "`"SENDER_EMAIL`": `"$senderEmail`""
    Set-Content "wrangler.jsonc" $jsonc -Encoding UTF8
    Write-Host "  ✓ wrangler.jsonc actualizado con SENDER_EMAIL=$senderEmail" -ForegroundColor Green
}

if (ConfirmStep "¿Desplegar Worker?") {
    RunCmd "wrangler deploy" "Deploy Worker"
    Write-Host "`n⚠️ ANOTA la URL del Worker: https://$workerName.$cfSubdomain.workers.dev" -ForegroundColor Yellow
    Write-Host "La endpoint completa es: $workerUrl" -ForegroundColor Yellow
}

Set-Location ".."

# =============================================================================
# PASO 3: Actualizar BACKEND con WORKER_URL real
# =============================================================================
Write-Host "`n========== PASO 3: Actualizar Backend con Worker URL ==========" -ForegroundColor Magenta

$realWorkerUrl = Read-Host "`nPega la URL REAL del Worker (ej: https://inscripciones-worker.misub.workers.dev/notificar)"
if ($realWorkerUrl) {
    RunCmd "render env set WORKER_URL=`"$realWorkerUrl`" --service $renderServiceName" "Actualizar WORKER_URL"
    RunCmd "render deploys create --service $renderServiceName --wait" "Redeploy backend"
}

# =============================================================================
# PASO 4: Frontend
# =============================================================================
Write-Host "`n========== PASO 4: Frontend Cloudflare Pages ==========" -ForegroundColor Magenta

$realBackendUrl = Read-Host "`nPega la URL REAL del Backend (ej: https://inscripciones-backend.onrender.com/api)"
if ($realBackendUrl) {
    $configJs = @"
window.API_BASE_URL = '$realBackendUrl';
"
    Set-Content "frontend/config.js" $configJs -Encoding UTF8
    Write-Host "  ✓ frontend/config.js actualizado" -ForegroundColor Green
}

Set-Location "frontend"

if (ConfirmStep "¿Desplegar Frontend?") {
    RunCmd "wrangler deploy" "Deploy Frontend"
    Write-Host "`n⚠️ ANOTA la URL del Frontend: https://$frontendName.$cfSubdomain.pages.dev" -ForegroundColor Yellow
}

Set-Location ".."

# =============================================================================
# PASO 5: Actualizar BACKEND con FRONTEND_URL real (CORS)
# =============================================================================
Write-Host "`n========== PASO 5: Actualizar CORS en Backend ==========" -ForegroundColor Magenta

$realFrontendUrl = Read-Host "`nPega la URL REAL del Frontend (ej: https://inscripciones-frontend.misub.pages.dev)"
if ($realFrontendUrl) {
    RunCmd "render env set FRONTEND_URL=`"$realFrontendUrl`" --service $renderServiceName" "Actualizar FRONTEND_URL"
    RunCmd "render deploys create --service $renderServiceName --wait" "Redeploy backend final"
}

# =============================================================================
# PASO 6: Verificación E2E
# =============================================================================
Write-Host "`n========== PASO 6: Verificación E2E ==========" -ForegroundColor Magenta

$finalBackendUrl = Read-Host "`nURL final del Backend para tests (ej: https://inscripciones-backend.onrender.com)"
if ($finalBackendUrl) {
    Write-Host "`n--- Test 1: Health ---" -ForegroundColor Cyan
    RunCmd "curl `"$finalBackendUrl/actuator/health`"" "Health check"

    Write-Host "`n--- Test 2: Caso APROBADO (DESC10) ---" -ForegroundColor Cyan
    RunCmd @"
curl -X POST `"$finalBackendUrl/api/inscripciones`" `
  -H "Content-Type: application/json" `
  -d '{"nombre":"Ana Gómez","email":"ana@mail.com","codigo_promocional":"DESC10","monto":80000}'
"@ "Test APROBADO"

    Write-Host "`n--- Test 3: Caso REVISION (nombre ambiguo 'asdf') ---" -ForegroundColor Cyan
    RunCmd @"
curl -X POST `"$finalBackendUrl/api/inscripciones`" `
  -H "Content-Type: application/json" `
  -d '{"nombre":"asdf","email":"test@mail.com","monto":1000}'
"@ "Test REVISION"

    Write-Host "`n--- Test 4: Lista inscripciones ---" -ForegroundColor Cyan
    RunCmd "curl `"$finalBackendUrl/api/inscripciones`"" "Listar inscripciones"
}

Write-Host "`n=============================================================================" -ForegroundColor Green
Write-Host "  ¡SETUP COMPLETO!" -ForegroundColor Green
Write-Host "=============================================================================" -ForegroundColor Green
Write-Host "Próximos pasos manuales:" -ForegroundColor Yellow
Write-Host "  1. Push a GitHub: git push -u origin main" -ForegroundColor Gray
Write-Host "  2. Verificar builds en Render/GitHub Actions" -ForegroundColor Gray
Write-Host "  3. Demo manual en frontend: nombre 'asdf' → REVISION" -ForegroundColor Gray
Write-Host "  4. Checklist R1-R6 antes del 09/12/2026" -ForegroundColor Gray