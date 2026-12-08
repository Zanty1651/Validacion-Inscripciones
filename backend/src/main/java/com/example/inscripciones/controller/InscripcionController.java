package com.example.inscripciones.controller;

import com.example.inscripciones.dto.DictamenDTO;
import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.dto.InscripcionDTO;
import com.example.inscripciones.dto.InscripcionRequest;
import com.example.inscripciones.dto.InscripcionResponse;
import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.model.Inscripcion;
import com.example.inscripciones.agent.LlmClient;
import com.example.inscripciones.service.DictamenService;
import com.example.inscripciones.service.InscripcionService;
import com.example.inscripciones.service.Normalizador;
import com.example.inscripciones.service.PromocionService;
import com.example.inscripciones.service.ValidadorLocal;
import com.example.inscripciones.service.WorkerService;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador principal para inscripciones.
 * Expone: POST /api/inscripciones, GET /api/inscripciones, GET /api/inscripciones/existe
 */
@RestController
@RequestMapping("/api/inscripciones")
@CrossOrigin(origins = "${frontend.url}")
public class InscripcionController {

    private static final Logger log = LoggerFactory.getLogger(InscripcionController.class);

    private final InscripcionService inscripcionService;
    private final PromocionService promocionService;
    private final Normalizador normalizador;
    private final ValidadorLocal validadorLocal;
    private final LlmClient llmClient;
    private final DictamenService dictamenService;
    private final WorkerService workerService;

    public InscripcionController(InscripcionService inscripcionService,
                                 PromocionService promocionService,
                                 Normalizador normalizador,
                                 ValidadorLocal validadorLocal,
                                 @Qualifier("geminiExecutor") LlmClient llmClient,
                                 DictamenService dictamenService,
                                 WorkerService workerService) {
        this.inscripcionService = inscripcionService;
        this.promocionService = promocionService;
        this.normalizador = normalizador;
        this.validadorLocal = validadorLocal;
        this.llmClient = llmClient;
        this.dictamenService = dictamenService;
        this.workerService = workerService;
    }

    /**
     * Verifica si un email ya existe.
     * GET /api/inscripciones/existe?email=...
     *
     * @param email email a verificar
     * @return respuesta con existencia
     */
    @GetMapping("/existe")
    public ExisteEmailResponse verificarEmailExiste(@RequestParam String email) {
        String emailNormalizado = email != null ? email.trim().toLowerCase() : null;
        return inscripcionService.verificarEmailExiste(emailNormalizado);
    }

    /**
     * Lista todas las inscripciones aprobadas.
     * GET /api/inscripciones
     *
     * @return lista de inscripciones
     */
    @GetMapping
    public List<InscripcionDTO> listarIncripciones() {
        return inscripcionService.obtenerTodas()
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Crea una nueva inscripción (validación + agente + guardado + notificación).
     * POST /api/inscripciones
     * Siempre retorna 200 si el JSON es parseable.
     *
     * @param request datos de la inscripción
     * @return respuesta con dictamen e inscripción (si APROBADO)
     */
    @PostMapping
    public InscripcionResponse crearInscripcion(@RequestBody InscripcionRequest request) {
        // 1. Normalizar
        DatosNormalizados datos = normalizador.normalizar(request);

        // 2. Validaciones locales
        List<String> erroresLocales = validadorLocal.validar(datos);

        // Si hay errores locales: RECHAZADO, no invocar agente
        if (validadorLocal.tieneErroresRechazo(erroresLocales)) {
            DictamenDTO dictamen = new DictamenDTO(
                    "RECHAZADO",
                    datos,
                    erroresLocales,
                    List.of() // herramientas_usadas = []
            );
            return new InscripcionResponse(dictamen, null);
        }

        // 3. Ejecutar herramientas directamente (email y promo) para obtener resultados
        // Estas se usan tanto para el dictamen como para pasarle al agente
        var respuestaEmail = inscripcionService.verificarEmailExiste(datos.getEmail());
        ValidarPromoResponse respuestaPromo = null;
        if (datos.getCodigoPromocional() != null) {
            respuestaPromo = promocionService.validarCodigoPromo(datos.getCodigoPromocional());
        }

        // 4. Invocar agente (solo para evaluar nombre_ambiguo)
        LlmClient.AgentResult resultadoAgente = llmClient.ejecutar(datos);

        // 5. Calcular dictamen final
        DictamenDTO dictamen = dictamenService.calcularDictamen(
                datos,
                erroresLocales,
                respuestaEmail,
                respuestaPromo,
                resultadoAgente
        );

        // 6. Si APROBADO, guardar inscripción
        InscripcionDTO inscripcionDTO = null;
        if ("APROBADO".equals(dictamen.getEstado())) {
            try {
                int descuento = 0;
                if (respuestaPromo != null && respuestaPromo.isValido()) {
                    descuento = respuestaPromo.getDescuento();
                }
                BigDecimal montoFinal = dictamenService.calcularMontoFinal(datos.getMonto(), descuento);

                Inscripcion inscripcion = new Inscripcion(
                        datos.getNombre(),
                        datos.getEmail(),
                        datos.getCodigoPromocional(),
                        descuento,
                        datos.getMonto(),
                        montoFinal
                );
                Inscripcion guardada = inscripcionService.guardar(inscripcion);
                inscripcionDTO = toDTO(guardada);
            } catch (Exception e) {
                // Si falla por email duplicado (race condition), responder RECHAZADO
                log.error("Error guardando inscripción: {}", e.getMessage());
                if (e.getMessage() != null && e.getMessage().contains("Duplicate entry")) {
                    DictamenDTO dictamenRechazado = new DictamenDTO(
                            "RECHAZADO",
                            datos,
                            List.of(DictamenService.ERROR_EMAIL_EXISTE),
                            dictamen.getHerramientasUsadas()
                    );
                    return new InscripcionResponse(dictamenRechazado, null);
                }
                // Otro error -> REVISION
                DictamenDTO dictamenRevision = new DictamenDTO(
                        "REVISION",
                        datos,
                        List.of(DictamenService.ERROR_HERRAMIENTAS),
                        dictamen.getHerramientasUsadas()
                );
                return new InscripcionResponse(dictamenRevision, null);
            }
        }

        // 7. Llamar Worker para notificar (async, no bloquear respuesta)
        // Solo si email tiene formato válido (ya validado en validadorLocal)
        if (datos.getEmail() != null) {
            workerService.notificarAsync(
                    datos.getEmail(),
                    datos.getNombre(),
                    dictamen.getEstado(),
                    dictamen.getErrores(),
                    "APROBADO".equals(dictamen.getEstado()) ?
                            dictamenService.calcularMontoFinal(datos.getMonto(),
                                    respuestaPromo != null && respuestaPromo.isValido() ? respuestaPromo.getDescuento() : 0)
                            : datos.getMonto()
            );
        }

        return new InscripcionResponse(dictamen, inscripcionDTO);
    }

    private InscripcionDTO toDTO(Inscripcion inscripcion) {
        return new InscripcionDTO(
                inscripcion.getId(),
                inscripcion.getNombre(),
                inscripcion.getEmail(),
                inscripcion.getCodigoPromocional(),
                inscripcion.getDescuentoAplicado(),
                inscripcion.getMontoOriginal(),
                inscripcion.getMontoFinal(),
                inscripcion.getFechaCreacion()
        );
    }
}