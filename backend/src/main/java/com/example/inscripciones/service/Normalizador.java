package com.example.inscripciones.service;

import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.InscripcionRequest;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Utilidad para normalizar los datos de entrada de una inscripción.
 * Aplica trim, convierte vacíos a null, email a minúsculas, código a mayúsculas.
 * No corrige ni inventa valores (ej. no cambia @gmial.com por @gmail.com).
 */
@Component
public class Normalizador {

    /**
     * Normaliza los datos de una petición de inscripción.
     *
     * @param request petición cruda del frontend
     * @return datos normalizados listos para validar
     */
    public DatosNormalizados normalizar(InscripcionRequest request) {
        String nombre = normalizarString(request.getNombre());
        String email = normalizarEmail(request.getEmail());
        String codigoPromocional = normalizarCodigoPromocional(request.getCodigoPromocional());
        BigDecimal monto = request.getMonto();

        return new DatosNormalizados(nombre, email, codigoPromocional, monto);
    }

    /**
     * Normaliza un string genérico: trim y vacío → null.
     *
     * @param valor string a normalizar
     * @return string normalizado o null
     */
    private String normalizarString(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Normaliza un email: trim, vacío → null, minúsculas.
     *
     * @param email email a normalizar
     * @return email normalizado o null
     */
    private String normalizarEmail(String email) {
        String normalized = normalizarString(email);
        return normalized != null ? normalized.toLowerCase() : null;
    }

    /**
     * Normaliza un código promocional: trim, vacío → null, mayúsculas.
     *
     * @param codigo código a normalizar
     * @return código normalizado o null
     */
    private String normalizarCodigoPromocional(String codigo) {
        String normalized = normalizarString(codigo);
        return normalized != null ? normalized.toUpperCase() : null;
    }
}