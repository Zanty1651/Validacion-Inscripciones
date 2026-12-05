package com.example.inscripciones.agent;

import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.agent.LlmClient.AgentResult;
import java.util.List;

/**
 * Implementación falsa de LlmClient para pruebas.
 * Simula el comportamiento del agente sin llamar a la IA real.
 * Reglas de simulación:
 * - Email "ocupado@mail.com" existe
 * - Solo código "DESC10" es válido con descuento 10%
 * - Nombre ambiguo: true si parece texto sin sentido (asdf, xxx, test, n/a)
 */
public class FakeLlmClient implements LlmClient {

    private static final List<String> NOMBRES_AMBIGUOS = List.of("asdf", "xxx", "test", "n/a", "null", "undefined");

    @Override
    public AgentResult ejecutar(DatosNormalizados datos) {
        List<String> herramientasUsadas = new java.util.ArrayList<>();
        boolean falloHerramienta = false;
        String errorFallo = null;

        // 1. Simular verificar_email_existente (siempre se llama)
        herramientasUsadas.add("verificar_email_existente");
        boolean emailExiste = "ocupado@mail.com".equals(datos.getEmail());

        // 2. Simular validar_codigo_promo (si hay código)
        boolean promoValida = false;
        int descuento = 0;
        if (datos.getCodigoPromocional() != null) {
            herramientasUsadas.add("validar_codigo_promo");
            promoValida = "DESC10".equals(datos.getCodigoPromocional());
            descuento = promoValida ? 10 : 0;
        }

        // 3. Evaluar nombre ambiguo
        boolean nombreAmbiguo = false;
        String nombre = datos.getNombre();
        if (nombre != null) {
            String lower = nombre.toLowerCase().trim();
            for (String ambiguo : NOMBRES_AMBIGUOS) {
                if (lower.equals(ambiguo) || lower.contains(ambiguo)) {
                    nombreAmbiguo = true;
                    break;
                }
            }
        }

        return new AgentResult(nombreAmbiguo, herramientasUsadas, falloHerramienta, errorFallo);
    }
}