package com.example.inscripciones.controller;

import com.example.inscripciones.dto.DictamenDTO;
import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.dto.InscripcionDTO;
import com.example.inscripciones.dto.InscripcionRequest;
import com.example.inscripciones.dto.InscripcionResponse;
import com.example.inscripciones.model.Inscripcion;
import com.example.inscripciones.service.InscripcionService;
import com.example.inscripciones.service.Normalizador;
import com.example.inscripciones.service.ValidadorLocal;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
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

    private final InscripcionService inscripcionService;
    private final Normalizador normalizador;
    private final ValidadorLocal validadorLocal;

    public InscripcionController(InscripcionService inscripcionService,
                                 Normalizador normalizador,
                                 ValidadorLocal validadorLocal) {
        this.inscripcionService = inscripcionService;
        this.normalizador = normalizador;
        this.validadorLocal = validadorLocal;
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

        // TODO: 3. Invocar agente (T17-T19)
        // TODO: 4. Decisión final (T20)
        // TODO: 5. Guardar si APROBADO (T21-T22)
        // TODO: 6. Llamar Worker (T23)

        // Placeholder temporal
        DictamenDTO dictamen = new DictamenDTO(
                "REVISION",
                datos,
                List.of("Agente no implementado aún"),
                List.of()
        );
        return new InscripcionResponse(dictamen, null);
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