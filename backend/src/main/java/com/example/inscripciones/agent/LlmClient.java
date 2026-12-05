package com.example.inscripciones.agent;

import com.example.inscripciones.dto.DatosNormalizados;
import java.util.List;

/**
 * Interfaz para el cliente del modelo de lenguaje (LLM).
 * Permite intercambiar implementaciones (Groq real, fake para tests, otros proveedores).
 */
public interface LlmClient {

    /**
     * Ejecuta el bucle de tool calling con el agente validador.
     *
     * @param datos datos normalizados de la inscripción
     * @return resultado del agente con nombre_ambiguo y herramientas usadas
     */
    AgentResult ejecutar(DatosNormalizados datos);

    /**
     * Resultado de la ejecución del agente.
     */
    record AgentResult(
            boolean nombreAmbiguo,
            List<String> herramientasUsadas,
            boolean falloHerramienta,
            String errorFallo
    ) {
    }
}