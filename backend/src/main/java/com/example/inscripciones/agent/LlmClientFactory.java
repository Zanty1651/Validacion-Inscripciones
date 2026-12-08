package com.example.inscripciones.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Factory para crear la implementación de LlmClient según configuración.
 * Permite elegir entre Groq (OpenAI-compatible) y Google AI Studio (Gemini).
 * Usa los *Executors* que tienen acceso a los services para tool calling real.
 */
@Component
public class LlmClientFactory {

    private static final Logger log = LoggerFactory.getLogger(LlmClientFactory.class);

    private final LlmClient agentExecutor;      // Groq con tools reales
    private final LlmClient geminiExecutor;     // Gemini con tools reales
    private final LlmClient groqClient;         // Groq simple (sin services)
    private final LlmClient geminiClient;       // Gemini simple (sin services)
    private final String activeProvider;

    public LlmClientFactory(
            AgentExecutor agentExecutor,
            GeminiExecutor geminiExecutor,
            GroqClient groqClient,
            GeminiClient geminiClient,
            @Value("${agent.llm.provider:groq}") String activeProvider
    ) {
        this.agentExecutor = agentExecutor;
        this.geminiExecutor = geminiExecutor;
        this.groqClient = groqClient;
        this.geminiClient = geminiClient;
        this.activeProvider = activeProvider.toLowerCase().trim();
        log.info("Proveedor LLM activo: {}", this.activeProvider);
    }

    /**
     * Obtiene el cliente LLM activo según configuración.
     * Por defecto usa los *Executors* (con tool calling real).
     *
     * @return implementación de LlmClient a usar
     */
    public LlmClient getActiveClient() {
        return switch (activeProvider) {
            case "gemini", "google", "google-ai-studio" -> {
                log.debug("Usando GeminiExecutor (Google AI Studio con tools reales)");
                yield geminiExecutor;
            }
            case "groq", "openai-compatible" -> {
                log.debug("Usando AgentExecutor (Groq con tools reales)");
                yield agentExecutor;
            }
            default -> {
                log.warn("Proveedor desconocido '{}', usando AgentExecutor (Groq) por defecto", activeProvider);
                yield agentExecutor;
            }
        };
    }

    /**
     * Obtiene cliente simple (sin services) - útil para tests o desarrollo.
     */
    public LlmClient getSimpleClient() {
        return switch (activeProvider) {
            case "gemini", "google", "google-ai-studio" -> geminiClient;
            default -> groqClient;
        };
    }

    /**
     * Verifica si el proveedor activo es Gemini.
     */
    public boolean isGeminiActive() {
        return "gemini".equals(activeProvider) || "google".equals(activeProvider) || "google-ai-studio".equals(activeProvider);
    }

    /**
     * Verifica si el proveedor activo es Groq.
     */
    public boolean isGroqActive() {
        return "groq".equals(activeProvider) || "openai-compatible".equals(activeProvider);
    }
}