# Checklist de Tareas (Orden Sugerido)

## Fase 1: Estructura Base Backend

- [x] **T01**: Crear proyecto Spring Boot (`backend/`) con Maven, Java 17, dependencias: Web, Data JPA, Validation, MySQL Driver, H2
- [x] **T02**: Configurar `application.yml`, `application-local.yml` (H2), `application-prod.yml` (MySQL/TiDB), perfiles
- [x] **T03**: Crear paquetes: `controller`, `service`, `repository`, `model`, `dto`, `agent`
- [x] **T04**: Entidades JPA: `Promocion`, `Inscripcion` + repositorios `PromocionRepository`, `InscripcionRepository`
- [x] **T05**: `CommandLineRunner` para semilla: promociones (DESC10, VERANO20, VIEJO50) + inscripción `ocupado@mail.com`
- [x] **T06**: DTOs: `InscripcionRequest`, `InscripcionResponse`, `DictamenDTO`, `InscripcionDTO`, `ExisteEmailResponse`, `ValidarPromoResponse`

## Fase 2: Servicios de Herramientas + Endpoints GET

- [x] **T07**: `PromocionService.validarCodigoPromo(codigo)` → lógica de negocio + `ValidarPromoResponse`
- [x] **T08**: `InscripcionService.verificarEmailExiste(email)` → lógica + `ExisteEmailResponse`
- [x] **T09**: `PromocionController.GET /api/promociones/{codigo}`
- [x] **T10**: `InscripcionController.GET /api/inscripciones` (lista aprobadas) + `GET /api/inscripciones/existe?email=`

## Fase 3: Normalización y Validación Local

- [x] **T11**: `Normalizador` (utilidad): trim, vacíos→null, email→lower, codigo→upper
- [x] **T12**: `ValidadorLocal` (servicio): validaciones en orden (nombre, email, monto) → lista errores catálogo
- [x] **T13**: Integrar en flujo: normalizar → validar local → si errores: dictamen RECHAZADO sin agente

## Fase 4: Agente IA (Cliente + Bucle)

- [x] **T14**: Interfaz `LlmClient` + implementación `AgentExecutor` (HttpClient, temp=0, maxTokens=300, timeout 20s, config por @Value)
- [x] **T15**: Cargar system prompt desde `src/main/resources/prompts/agente-validador.txt`
- [x] **T16**: Definir tools OpenAI (JSON Schema) para `verificar_email_existente` y `validar_codigo_promo`
- [x] **T17**: `AgentExecutor`: bucle máx 4 vueltas, ejecutar tool calls, registrar `herramientas_usadas`, manejar errores tools
- [x] **T18**: Parseo respuesta final: `{"nombre_ambiguo": boolean}` (quitar code fences, validar JSON)
- [x] **T19**: `FakeLlmClient` para tests (simula tools: email `ocupado@mail.com` existe, solo `DESC10` válido con 10%)

## Fase 5: Decisión Final + Endpoint POST

- [x] **T20**: `DictamenService`: acumula errores catálogo (validaciones locales + resultados tools + nombre_ambiguo + fallos) → estado final
- [x] **T21**: Cálculo `monto_final = monto * (100 - descuento) / 100` (BigDecimal, 2 decimales)
- [x] **T22**: `InscripcionController.POST /api/inscripciones` → orquestación completa → respuesta exacta spec
- [x] **T23**: Llamada a Worker (async, timeout 5s, log errores, no romper respuesta) — `RestClient`
- [x] **T24**: CORS configurado vía `FRONTEND_URL`

## Fase 6: Pruebas (JUnit 5, Perfil Local)

- [x] **T25**: Configurar test profile `local` (H2 MySQL mode) + `@SpringBootTest` + `FakeLlmClient`
- [x] **T26**: Test caso #1: nombre "A" → RECHAZADO, error nombre <2, tools []
- [x] **T27**: Test caso #2: nombre normal, email upper, promo inválida → REVISION, error promo, tools [email, promo]
- [x] **T28**: Test caso #3: todo válido con DESC10 → APROBADO, errors [], tools [email, promo], inscripcion guardada
- [x] **T29**: Test caso #4: sin promo → APROBADO, tools [email]
- [x] **T30**: Test caso #5: email ocupado@mail.com → RECHAZADO, error email existe, tools [email]
- [x] **T31**: Test caso #6: tool email lanza excepción → REVISION, error "No se pudo completar...", tools [email]
- [x] **T32**: Test caso #7: todos null/inválidos → RECHAZADO, 3 errores, tools []

## Fase 7: Cloudflare Worker

- [x] **T33**: `worker/src/index.js`: POST `/notificar`, validar `x-api-key`, validar body, SendGrid API
- [x] **T34**: `worker/wrangler.jsonc` con `SENDER_EMAIL` variable, secretos: `SENDGRID_API_KEY`, `WORKER_API_KEY`
- [x] **T35**: `worker/package.json` + deploy test local (`wrangler dev`)

## Fase 8: Frontend

- [x] **T36**: `frontend/index.html`: formulario 4 campos + botón, área resultados, tabla inscripciones
- [x] **T37**: `frontend/styles.css`: colores estado (verde/amarillo/rojo), tabla responsive
- [x] **T38**: `frontend/app.js`: POST a backend, render dictamen, GET inscripciones, mostrar JSON crudo
- [x] **T39**: `frontend/config.js`: `API_BASE_URL` (inyectable)
- [x] **T40**: `frontend/wrangler.jsonc` para deploy assets estáticos

## Fase 9: Dockerfile + Despliegue (DEPLOY.md)

- [x] **T41**: `backend/Dockerfile` multi-etapa (maven:3.9-eclipse-temurin-17 → build → jre:17-slim runtime)
- [x] **T42**: `DEPLOY.md` con TODOS los comandos exactos en orden:
  - TiDB Cloud: `ticloud auth login`, crear instancia Starter, obtener credenciales
  - Render: `render login`, `render services create` (Docker), `render deploys create --wait`, set env vars
  - Worker: `wrangler secret put SENDGRID_API_KEY`, `wrangler secret put WORKER_API_KEY`, `wrangler deploy`
  - Frontend: `wrangler deploy` (desde `frontend/`)
- [x] **T43**: `.env.example` con todas las variables (sin valores reales)
- [x] **T44**: `README.md` final: qué hace, correr local (perfil `local`), URLs producción, cumplimiento R1-R6

## Fase 10: Commits y Push Final

- [x] **T45**: Commits locales por tarea (`T0X: descripción` en español) — **HECHO** (10 commits)
- [ ] **T46**: Push a GitHub + verificar build/actions
- [ ] **T47**: Demo manual en producción (caso `asdf` → REVISION)
- [ ] **T48**: Verificar checklist completo R1-R6 antes del 09/12/2026

---

## Notas de Ejecución

- **Una tarea = un commit** con mensaje `T0X: descripción corta en español`
- **No hacer push** hasta T45 (commits locales primero)
- **Marcar `[x]`** al terminar cada tarea en este archivo
- **Orden sugerido** es orientativo; dependencias reales mandan (ej. T07/T08 antes de T17)