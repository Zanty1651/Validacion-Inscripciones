package com.example.inscripciones.service;

import com.example.inscripciones.dto.DatosNormalizados;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Servicio que ejecuta las validaciones locales en código Java (sin IA).
 * Se evalúan en orden: nombre, email, monto y se acumulan todos los errores.
 * Usa el catálogo cerrado de mensajes de error de la especificación.
 */
@Component
public class ValidadorLocal {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    // Catálogo de mensajes de error (rechazo)
    public static final String ERROR_NOMBRE_OBLIGATORIO = "El nombre es obligatorio";
    public static final String ERROR_NOMBRE_CORTO = "El nombre debe tener al menos 2 caracteres";
    public static final String ERROR_EMAIL_OBLIGATORIO = "El email es obligatorio";
    public static final String ERROR_EMAIL_FORMATO = "El email no tiene un formato válido";
    public static final String ERROR_MONTO_OBLIGATORIO = "El monto es obligatorio";
    public static final String ERROR_MONTO_INVALIDO = "El monto debe ser un número mayor a 0";

    /**
     * Valida los datos normalizados y devuelve lista de errores (vacía si todo OK).
     * Orden: nombre → email → monto.
     *
     * @param datos datos ya normalizados
     * @return lista de errores (vacía si no hay errores)
     */
    public List<String> validar(DatosNormalizados datos) {
        List<String> errores = new ArrayList<>();

        // 1. Validar nombre
        validarNombre(datos.getNombre(), errores);

        // 2. Validar email
        validarEmail(datos.getEmail(), errores);

        // 3. Validar monto
        validarMonto(datos.getMonto(), errores);

        return errores;
    }

    private void validarNombre(String nombre, List<String> errores) {
        if (nombre == null) {
            errores.add(ERROR_NOMBRE_OBLIGATORIO);
        } else if (nombre.length() < 2) {
            errores.add(ERROR_NOMBRE_CORTO);
        }
    }

    private void validarEmail(String email, List<String> errores) {
        if (email == null) {
            errores.add(ERROR_EMAIL_OBLIGATORIO);
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            errores.add(ERROR_EMAIL_FORMATO);
        }
    }

    private void validarMonto(BigDecimal monto, List<String> errores) {
        if (monto == null) {
            errores.add(ERROR_MONTO_OBLIGATORIO);
        } else if (monto.compareTo(BigDecimal.ZERO) <= 0) {
            errores.add(ERROR_MONTO_INVALIDO);
        }
    }

    /**
     * Verifica si hay errores de rechazo (para decidir si invocar al agente).
     *
     * @param errores lista de errores
     * @return true si hay al menos un error de rechazo
     */
    public boolean tieneErroresRechazo(List<String> errores) {
        return !errores.isEmpty();
    }
}