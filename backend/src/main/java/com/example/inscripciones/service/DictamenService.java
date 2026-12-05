package com.example.inscripciones.service;

import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.DictamenDTO;
import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.agent.LlmClient;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Servicio que calcula el dictamen final acumulando errores del catálogo cerrado.
 * No decide el estado el modelo; se decide en código según las reglas de la especificación.
 */
@Service
public class DictamenService {

    // Catálogo de mensajes de error (rechazo)
    public static final String ERROR_NOMBRE_OBLIGATORIO = "El nombre es obligatorio";
    public static final String ERROR_NOMBRE_CORTO = "El nombre debe tener al menos 2 caracteres";
    public static final String ERROR_EMAIL_OBLIGATORIO = "El email es obligatorio";
    public static final String ERROR_EMAIL_FORMATO = "El email no tiene un formato válido";
    public static final String ERROR_MONTO_OBLIGATORIO = "El monto es obligatorio";
    public static final String ERROR_MONTO_INVALIDO = "El monto debe ser un número mayor a 0";
    public static final String ERROR_EMAIL_EXISTE = "El email ya está registrado";
    public static final String ERROR_PROMO_INVALIDA = "Código promocional inválido o expirado";
    public static final String ERROR_NOMBRE_AMBIGUO = "El nombre parece ambiguo o no es un nombre real";
    public static final String ERROR_HERRAMIENTAS = "No se pudo completar la verificación con las herramientas";

    /**
     * Calcula el dictamen final a partir de:
     * - Errores de validación local
     * - Resultados de las herramientas
     * - Resultado del agente (nombre_ambiguo)
     * - Fallos de herramientas/modelo
     *
     * @param datos              datos normalizados
     * @param erroresLocales     errores de validación local (orden: nombre, email, monto)
     * @param respuestaEmail     resultado de verificar_email_existente
     * @param respuestaPromo     resultado de validar_codigo_promo (null si no había código)
     * @param resultadoAgente    resultado del agente (nombre_ambiguo, herramientas_usadas, fallo)
     * @return dictamen final con estado, errores y herramientas usadas
     */
    public DictamenDTO calcularDictamen(
            DatosNormalizados datos,
            List<String> erroresLocales,
            ExisteEmailResponse respuestaEmail,
            ValidarPromoResponse respuestaPromo,
            LlmClient.AgentResult resultadoAgente
    ) {
        List<String> errores = new ArrayList<>(erroresLocales);
        List<String> herramientasUsadas = new ArrayList<>(resultadoAgente.herramientasUsadas());

        // Si hay errores locales, no se invocó al agente (herramientas_usadas = [])
        // Pero el agente puede haber fallado después de validaciones locales OK

        // 1. Email ya existe (herramienta)
        if (respuestaEmail != null && respuestaEmail.isExiste()) {
            errores.add(ERROR_EMAIL_EXISTE);
        }

        // 2. Código promocional inválido o inactivo
        if (datos.getCodigoPromocional() != null) {
            if (respuestaPromo == null || !respuestaPromo.isValido()) {
                errores.add(ERROR_PROMO_INVALIDA);
            }
        }

        // 3. Nombre ambiguo (según modelo)
        if (resultadoAgente.nombreAmbiguo()) {
            errores.add(ERROR_NOMBRE_AMBIGUO);
        }

        // 4. Fallo de herramienta/modelo o herramienta obligatoria no llamada
        if (resultadoAgente.falloHerramienta()) {
            errores.add(ERROR_HERRAMIENTAS);
        } else {
            // Verificar que se llamaron las herramientas obligatorias
            // Siempre debe llamarse verificar_email_existente
            boolean llamoEmail = herramientasUsadas.contains("verificar_email_existente");
            // Debe llamarse validar_codigo_promo si había código
            boolean llamoPromo = datos.getCodigoPromocional() == null
                    || herramientasUsadas.contains("validar_codigo_promo");

            if (!llamoEmail || !llamoPromo) {
                errores.add(ERROR_HERRAMIENTAS);
            }
        }

        // Determinar estado final
        String estado = determinarEstado(errores);

        return new DictamenDTO(estado, datos, errores, herramientasUsadas);
    }

    /**
     * Determina el estado final según el catálogo de errores.
     * - RECHAZADO: si hay algún error de rechazo
     * - REVISION: si no hay rechazo pero hay algún error de revisión
     * - APROBADO: si no hay errores
     */
    private String determinarEstado(List<String> errores) {
        if (errores.isEmpty()) {
            return "APROBADO";
        }

        // Errores de rechazo (catálogo)
        for (String error : errores) {
            if (esErrorRechazo(error)) {
                return "RECHAZADO";
            }
        }

        // Si no hay rechazo pero hay errores -> REVISION
        return "REVISION";
    }

    /**
     * Verifica si un error es de tipo rechazo según el catálogo.
     */
    private boolean esErrorRechazo(String error) {
        return error.equals(ERROR_NOMBRE_OBLIGATORIO)
                || error.equals(ERROR_NOMBRE_CORTO)
                || error.equals(ERROR_EMAIL_OBLIGATORIO)
                || error.equals(ERROR_EMAIL_FORMATO)
                || error.equals(ERROR_MONTO_OBLIGATORIO)
                || error.equals(ERROR_MONTO_INVALIDO)
                || error.equals(ERROR_EMAIL_EXISTE);
    }

    /**
     * Calcula el monto final aplicando el descuento.
     *
     * @param montoOriginal  monto original
     * @param descuento      porcentaje de descuento (0-100)
     * @return monto final redondeado a 2 decimales
     */
    public BigDecimal calcularMontoFinal(BigDecimal montoOriginal, int descuento) {
        if (descuento <= 0) {
            return montoOriginal.setScale(2, BigDecimal.ROUND_HALF_UP);
        }
        BigDecimal factor = BigDecimal.valueOf(100 - descuento)
                .divide(BigDecimal.valueOf(100), 10, BigDecimal.ROUND_HALF_UP);
        return montoOriginal.multiply(factor).setScale(2, BigDecimal.ROUND_HALF_UP);
    }
}