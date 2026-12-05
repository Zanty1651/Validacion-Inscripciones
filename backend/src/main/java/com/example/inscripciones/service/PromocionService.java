package com.example.inscripciones.service;

import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.model.Promocion;
import com.example.inscripciones.repository.PromocionRepository;
import org.springframework.stereotype.Service;

/**
 * Servicio para la lógica de negocio de promociones.
 * Compartida entre el agente (herramienta validar_codigo_promo) y el endpoint GET.
 */
@Service
public class PromocionService {

    private final PromocionRepository promocionRepository;

    public PromocionService(PromocionRepository promocionRepository) {
        this.promocionRepository = promocionRepository;
    }

    /**
     * Valida un código promocional consultando la base de datos.
     * Es válido si existe y está activo (activo = true).
     *
     * @param codigo código promocional (ya normalizado a mayúsculas)
     * @return respuesta con validez y descuento
     */
    public ValidarPromoResponse validarCodigoPromo(String codigo) {
        if (codigo == null) {
            return new ValidarPromoResponse(false, 0);
        }

        Promocion promocion = promocionRepository.findByCodigoAndActivoTrue(codigo);

        if (promocion != null) {
            return new ValidarPromoResponse(true, promocion.getDescuento());
        }

        return new ValidarPromoResponse(false, 0);
    }
}