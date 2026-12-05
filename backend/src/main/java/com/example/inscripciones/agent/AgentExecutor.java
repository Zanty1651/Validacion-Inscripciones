package com.example.inscripciones.agent;

import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.agent.LlmClient.AgentResult;
import com.example.inscripciones.service.InscripcionService;
import com.example.inscripciones.service.PromocionService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Ejecutor del agente que maneja el bucle de tool calling.
 * Implementa LlmClient y ejecuta las herramientas reales usando los services del backend.
 */
@Component
public class AgentExecutor implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(AgentExecutor.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final HttpClient httpClient;
    private final InscripcionService inscripcionService;
    private final PromocionService promocionService;

    public AgentExecutor(
            @Value("${agent.llm.base-url}") String baseUrl,
            @Value("${agent.llm.api-key}") String apiKey,
            @Value("${agent.llm.model}") String model,
            @Value("${agent.llm.timeout-seconds}") int timeoutSeconds,
            InscripcionService inscripcionService,
            PromocionService promocionService
    ) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.inscripcionService = inscripcionService;
        this.promocionService = promocionService;
    }

    /**
     * Ejecuta el agente validador con los datos normalizados.
     *
     * @param datos datos de la inscripción ya normalizados
     * @return resultado con nombre_ambiguo, herramientas usadas y posibles fallos
     */
    @Override
    public AgentResult ejecutar(DatosNormalizados datos) {
        List<String> herramientasUsadas = new ArrayList<>();
        boolean falloHerramienta = false;
        String errorFallo = null;

        try {
            // 1. Cargar system prompt
            String systemPrompt = cargarSystemPrompt();

            // 2. Preparar mensaje de usuario con datos normalizados
            String userMessage = MAPPER.writeValueAsString(datos);

            // 3. Definir tools (function calling)
            ArrayNode tools = crearToolsDefinition();

            // 4. Bucle de tool calling (máx 4 vueltas)
            List<Message> messages = new ArrayList<>();
            messages.add(new Message("system", systemPrompt));
            messages.add(new Message("user", userMessage));

            for (int vuelta = 0; vuelta < 4; vuelta++) {
                log.debug("Agente: vuelta {} de tool calling", vuelta + 1);

                // Llamar a la API
                String responseJson = llamarApi(messages, tools);
                JsonNode response = MAPPER.readTree(responseJson);

                // Extraer choice
                JsonNode choice = response.path("choices").get(0);
                if (choice.isMissingNode()) {
                    falloHerramienta = true;
                    errorFallo = "Respuesta sin choices";
                    break;
                }

                JsonNode message = choice.path("message");
                String content = message.path("content").asText("");
                JsonNode toolCalls = message.path("tool_calls");

                // Añadir mensaje del asistente al historial
                messages.add(new Message("assistant", content, toolCalls));

                // Si no hay tool_calls, terminamos
                if (toolCalls.isMissingNode() || !toolCalls.isArray() || toolCalls.size() == 0) {
                    // Parsear respuesta final: {"nombre_ambiguo": true|false}
                    boolean nombreAmbiguo = parsearNombreAmbiguo(content);
                    return new AgentResult(nombreAmbiguo, herramientasUsadas, falloHerramienta, errorFallo);
                }

                // Ejecutar cada tool_call
                for (JsonNode toolCall : toolCalls) {
                    String toolCallId = toolCall.path("id").asText();
                    String functionName = toolCall.path("function").path("name").asText();
                    String argumentsJson = toolCall.path("function").path("arguments").asText();

                    // Registrar herramienta usada (desde el ejecutor, NUNCA desde el modelo)
                    herramientasUsadas.add(functionName);

                    // Ejecutar herramienta real
                    String toolResult;
                    try {
                        toolResult = ejecutarHerramientaReal(functionName, argumentsJson, datos);
                    } catch (Exception e) {
                        log.error("Error ejecutando herramienta {}: {}", functionName, e.getMessage());
                        toolResult = "{\"error\": \"" + escaparJson(e.getMessage()) + "\"}";
                        falloHerramienta = true;
                        errorFallo = "Fallo en herramienta " + functionName + ": " + e.getMessage();
                    }

                    // Añadir resultado al historial como mensaje tool
                    messages.add(new Message("tool", toolResult, toolCallId));
                }
            }

            // Si se agotaron las vueltas sin respuesta final
            falloHerramienta = true;
            errorFallo = "Bucle de tool calling no terminó en 4 vueltas";
            return new AgentResult(false, herramientasUsadas, falloHerramienta, errorFallo);

        } catch (JsonProcessingException e) {
            log.error("Error serializando/deserializando JSON: {}", e.getMessage());
            falloHerramienta = true;
            errorFallo = "Error JSON: " + e.getMessage();
            return new AgentResult(false, herramientasUsadas, falloHerramienta, errorFallo);
        } catch (Exception e) {
            log.error("Error inesperado en agente: {}", e.getMessage());
            falloHerramienta = true;
            errorFallo = "Error inesperado: " + e.getMessage();
            return new AgentResult(false, herramientasUsadas, falloHerramienta, errorFallo);
        }
    }

    private String cargarSystemPrompt() {
        try {
            return new String(getClass().getClassLoader()
                    .getResourceAsStream("prompts/agente-validador.txt")
                    .readAllBytes());
        } catch (IOException e) {
            log.error("No se pudo cargar system prompt: {}", e.getMessage());
            throw new IllegalStateException("System prompt no encontrado", e);
        }
    }

    private ArrayNode crearToolsDefinition() {
        ArrayNode tools = MAPPER.createArrayNode();

        // Tool 1: verificar_email_existente
        ObjectNode tool1 = MAPPER.createObjectNode();
        tool1.put("type", "function");
        ObjectNode fn1 = MAPPER.createObjectNode();
        fn1.put("name", "verificar_email_existente");
        fn1.put("description", "Verifica si un email ya está registrado en el sistema");
        ObjectNode params1 = MAPPER.createObjectNode();
        params1.put("type", "object");
        ObjectNode props1 = MAPPER.createObjectNode();
        ObjectNode emailProp = MAPPER.createObjectNode();
        emailProp.put("type", "string");
        emailProp.put("description", "Email a verificar");
        props1.set("email", emailProp);
        params1.set("properties", props1);
        ArrayNode required1 = MAPPER.createArrayNode();
        required1.add("email");
        params1.set("required", required1);
        fn1.set("parameters", params1);
        tool1.set("function", fn1);
        tools.add(tool1);

        // Tool 2: validar_codigo_promo
        ObjectNode tool2 = MAPPER.createObjectNode();
        tool2.put("type", "function");
        ObjectNode fn2 = MAPPER.createObjectNode();
        fn2.put("name", "validar_codigo_promo");
        fn2.put("description", "Valida un código promocional y devuelve su descuento si es válido");
        ObjectNode params2 = MAPPER.createObjectNode();
        params2.put("type", "object");
        ObjectNode props2 = MAPPER.createObjectNode();
        ObjectNode codigoProp = MAPPER.createObjectNode();
        codigoProp.put("type", "string");
        codigoProp.put("description", "Código promocional a validar");
        props2.set("codigo", codigoProp);
        params2.set("properties", props2);
        ArrayNode required2 = MAPPER.createArrayNode();
        required2.add("codigo");
        params2.set("required", required2);
        fn2.set("parameters", params2);
        tool2.set("function", fn2);
        tools.add(tool2);

        return tools;
    }

    private String llamarApi(List<Message> messages, ArrayNode tools) throws Exception {
        ObjectNode requestBody = MAPPER.createObjectNode();
        requestBody.put("model", model);
        requestBody.put("temperature", 0);
        requestBody.put("max_tokens", 300);

        ArrayNode messagesArray = MAPPER.createArrayNode();
        for (Message msg : messages) {
            ObjectNode msgNode = MAPPER.createObjectNode();
            msgNode.put("role", msg.role());
            if (msg.content() != null && !msg.content().isEmpty()) {
                msgNode.put("content", msg.content());
            }
            if (msg.toolCalls() != null) {
                msgNode.set("tool_calls", msg.toolCalls());
            }
            if (msg.toolCallId() != null) {
                msgNode.put("tool_call_id", msg.toolCallId());
            }
            messagesArray.add(msgNode);
        }
        requestBody.set("messages", messagesArray);
        requestBody.set("tools", tools);
        requestBody.put("tool_choice", "auto");

        String jsonBody = MAPPER.writeValueAsString(requestBody);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/chat/completions"))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new RuntimeException("HTTP " + response.statusCode() + ": " + response.body());
        }

        return response.body();
    }

    private String ejecutarHerramientaReal(String functionName, String argumentsJson, DatosNormalizados datos) {
        try {
            JsonNode args = MAPPER.readTree(argumentsJson);

            return switch (functionName) {
                case "verificar_email_existente" -> {
                    String email = args.path("email").asText(datos.getEmail());
                    ExisteEmailResponse response = inscripcionService.verificarEmailExiste(email);
                    yield MAPPER.writeValueAsString(response);
                }
                case "validar_codigo_promo" -> {
                    String codigo = args.path("codigo").asText(datos.getCodigoPromocional());
                    ValidarPromoResponse response = promocionService.validarCodigoPromo(codigo);
                    yield MAPPER.writeValueAsString(response);
                }
                default -> "{\"error\": \"Herramienta desconocida: " + functionName + "\"}";
            };
        } catch (JsonProcessingException e) {
            return "{\"error\": \"Error serializando resultado: " + escaparJson(e.getMessage()) + "\"}";
        }
    }

    private boolean parsearNombreAmbiguo(String content) {
        try {
            // Limpiar posibles code fences ```json ... ```
            String cleaned = content.trim();
            if (cleaned.startsWith("```")) {
                int firstNewline = cleaned.indexOf('\n');
                int lastBackticks = cleaned.lastIndexOf("```");
                if (firstNewline > 0 && lastBackticks > firstNewline) {
                    cleaned = cleaned.substring(firstNewline + 1, lastBackticks).trim();
                }
            }
            JsonNode node = MAPPER.readTree(cleaned);
            return node.path("nombre_ambiguo").asBoolean(false);
        } catch (Exception e) {
            log.warn("No se pudo parsear nombre_ambiguo de: {}", content);
            return false;
        }
    }

    private String escaparJson(String s) {
        return s.replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }

    /**
     * Mensaje en el historial de conversación.
     */
    private record Message(
            String role,
            String content,
            JsonNode toolCalls,
            String toolCallId
    ) {
        public Message(String role, String content) {
            this(role, content, null, null);
        }

        public Message(String role, String content, JsonNode toolCalls) {
            this(role, content, toolCalls, null);
        }

        public Message(String role, String content, String toolCallId) {
            this(role, content, null, toolCallId);
        }
    }
}