package com.example.inscripciones.controller;

import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.service.PromocionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador para endpoints de promociones.
 * Expone la herramienta validar_codigo_promo como GET para demo y pruebas.
 */
@RestController
@RequestMapping("/api/promociones")
public class PromocionController {

    private final PromocionService promocionService;

    public PromocionController(PromocionService promocionService) {
        this.promocionService = promocionService;
    }

    /**
     * Valida un código promocional.
     * GET /api/promociones/{codigo}
     *
     * @param codigo código promocional
     * @return respuesta con validez y descuento
     */
    @GetMapping("/{codigo}")
    public ValidarPromoResponse validarCodigo(@PathVariable String codigo) {
        // El código llega en mayúsculas por normalización del frontend,
        // pero lo normalizamos aquí también por seguridad
        String codigoNormalizado = codigo != null ? codigo.trim().toUpperCase() : null;
        return promocionService.validarCodigoPromo(codigoNormalizado);
    }
}