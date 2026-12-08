package com.example.inscripciones.agent;

import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.dto.ValidarPromoResponse;
import com.example.inscripciones.agent.LlmClient.AgentResult;
import com.example.inscripciones.service.InscripcionService;
import com.example.inscripciones.service.PromocionService;
import com.fasterxml.jackson.annotation.JsonInclude;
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
 * Ejecutor del agente que usa Google AI Studio (Gemini API).
 * Implementa LlmClient y ejecuta las herramientas reales usando los services del backend.
 * Similar a AgentExecutor pero adaptado al formato de Gemini.
 */
@Component
public class GeminiExecutor implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiExecutor.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final InscripcionService inscripcionService;
    private final PromocionService promocionService;

    public GeminiExecutor(
            @Value("${agent.llm.gemini.api-key}") String apiKey,
            @Value("${agent.llm.gemini.model}") String model,
            @Value("${agent.llm.gemini.timeout-seconds}") int timeoutSeconds,
            InscripcionService inscripcionService,
            PromocionService promocionService
    ) {
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
        this.baseUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.inscripcionService = inscripcionService;
        this.promocionService = promocionService;
    }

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

            // 3. Definir tools (function calling estilo Gemini)
            ArrayNode tools = crearToolsDefinitionGemini();

            // 4. Bucle de tool calling (máx 4 vueltas)
            List<Content> contents = new ArrayList<>();
            contents.add(new Content("user", List.of(new Part(systemPrompt))));
            contents.add(new Content("user", List.of(new Part(userMessage))));

            for (int vuelta = 0; vuelta < 4; vuelta++) {
                log.debug("Agente Gemini: vuelta {} de tool calling", vuelta + 1);

                // Llamar a la API
                String responseJson = llamarApiGemini(contents, tools);
                JsonNode response = MAPPER.readTree(responseJson);

                // Extraer respuesta
                JsonNode candidates = response.path("candidates");
                if (candidates.isMissingNode() || candidates.size() == 0) {
                    falloHerramienta = true;
                    errorFallo = "Respuesta sin candidates";
                    break;
                }

                JsonNode candidate = candidates.get(0);
                JsonNode content = candidate.path("content");
                JsonNode parts = content.path("parts");

                // Añadir respuesta al historial
                List<Part> responseParts = new ArrayList<>();
                for (JsonNode part : parts) {
                    JsonNode functionCall = part.path("functionCall");
                    JsonNode thoughtSignature = part.hasNonNull("thoughtSignature")
                            ? part.get("thoughtSignature")
                            : null;
                    if (!functionCall.isMissingNode()) {
                        responseParts.add(new Part(null, functionCall, null, thoughtSignature));
                    } else if (part.hasNonNull("text")) {
                        String text = part.get("text").asText();
                        responseParts.add(new Part(text, null, null, thoughtSignature));
                    }
                }
                contents.add(new Content("model", responseParts));

                // Verificar si hay function calls
                boolean hasFunctionCalls = false;
                List<FunctionCall> functionCalls = new ArrayList<>();

                for (JsonNode part : parts) {
                    JsonNode functionCall = part.path("functionCall");
                    if (!functionCall.isMissingNode()) {
                        hasFunctionCalls = true;
                        String name = functionCall.path("name").asText();
                        JsonNode args = functionCall.path("args");
                        functionCalls.add(new FunctionCall(name, args));
                    }
                }

                // Si no hay function calls, terminamos
                if (!hasFunctionCalls) {
                    // Parsear respuesta final: buscar nombre_ambiguo en el texto
                    String fullText = "";
                    for (JsonNode part : parts) {
                        fullText += part.path("text").asText("");
                    }
                    boolean nombreAmbiguo = parsearNombreAmbiguo(fullText);
                    return new AgentResult(nombreAmbiguo, herramientasUsadas, falloHerramienta, errorFallo);
                }

                // Ejecutar cada function call
                List<Part> functionResponseParts = new ArrayList<>();
                for (FunctionCall fc : functionCalls) {
                    String functionName = fc.name();
                    JsonNode arguments = fc.args();

                    // Registrar herramienta usada (desde el ejecutor, NUNCA desde el modelo)
                    herramientasUsadas.add(functionName);

                    // Ejecutar herramienta real
                    String toolResult;
                    try {
                        toolResult = ejecutarHerramientaReal(functionName, arguments, datos);
                    } catch (Exception e) {
                        log.error("Error ejecutando herramienta {}: {}", functionName, e.getMessage());
                        toolResult = "{\"error\": \"" + escaparJson(e.getMessage()) + "\"}";
                        falloHerramienta = true;
                        errorFallo = "Fallo en herramienta " + functionName + ": " + e.getMessage();
                    }

                    // Añadir respuesta de la función al historial
                    functionResponseParts.add(new Part(
                            null,
                            null,
                            MAPPER.createObjectNode()
                                    .put("name", functionName)
                                    .set("response", MAPPER.readTree(toolResult))
                    ));
                }

                // Añadir respuestas de funciones como mensaje "user" (estilo Gemini)
                contents.add(new Content("user", functionResponseParts));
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
            log.error("Error inesperado en agente Gemini: {}", e.getMessage());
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

    private ArrayNode crearToolsDefinitionGemini() {
        ArrayNode tools = MAPPER.createArrayNode();
        ObjectNode functionDeclarations = MAPPER.createObjectNode();
        ArrayNode functions = MAPPER.createArrayNode();

        // Tool 1: verificar_email_existente
        ObjectNode fn1 = MAPPER.createObjectNode();
        fn1.put("name", "verificar_email_existente");
        fn1.put("description", "Verifica si un email ya está registrado en el sistema");
        ObjectNode params1 = MAPPER.createObjectNode();
        params1.put("type", "OBJECT");
        ObjectNode props1 = MAPPER.createObjectNode();
        ObjectNode emailProp = MAPPER.createObjectNode();
        emailProp.put("type", "STRING");
        emailProp.put("description", "Email a verificar");
        props1.set("email", emailProp);
        params1.set("properties", props1);
        ArrayNode required1 = MAPPER.createArrayNode();
        required1.add("email");
        params1.set("required", required1);
        fn1.set("parameters", params1);
        functions.add(fn1);

        // Tool 2: validar_codigo_promo
        ObjectNode fn2 = MAPPER.createObjectNode();
        fn2.put("name", "validar_codigo_promo");
        fn2.put("description", "Valida un código promocional y devuelve su descuento si es válido");
        ObjectNode params2 = MAPPER.createObjectNode();
        params2.put("type", "OBJECT");
        ObjectNode props2 = MAPPER.createObjectNode();
        ObjectNode codigoProp = MAPPER.createObjectNode();
        codigoProp.put("type", "STRING");
        codigoProp.put("description", "Código promocional a validar");
        props2.set("codigo", codigoProp);
        params2.set("properties", props2);
        ArrayNode required2 = MAPPER.createArrayNode();
        required2.add("codigo");
        params2.set("required", required2);
        fn2.set("parameters", params2);
        functions.add(fn2);

        functionDeclarations.set("functionDeclarations", functions);
        tools.add(functionDeclarations);

        return tools;
    }

    private String llamarApiGemini(List<Content> contents, ArrayNode tools) throws Exception {
        ObjectNode requestBody = MAPPER.createObjectNode();
        ArrayNode contentsArray = MAPPER.createArrayNode();

        for (Content content : contents) {
            ObjectNode contentNode = MAPPER.createObjectNode();
            contentNode.put("role", content.role());
            ArrayNode partsArray = MAPPER.createArrayNode();
            for (Part part : content.parts()) {
                ObjectNode partNode = MAPPER.createObjectNode();
                if (part.text() != null) {
                    partNode.put("text", part.text());
                }
                if (part.functionCall() != null) {
                    partNode.set("functionCall", part.functionCall());
                }
                if (part.functionResponse() != null) {
                    partNode.set("functionResponse", part.functionResponse());
                }
                if (part.thoughtSignature() != null) {
                    partNode.set("thoughtSignature", part.thoughtSignature());
                }
                partsArray.add(partNode);
            }
            contentNode.set("parts", partsArray);
            contentsArray.add(contentNode);
        }
        requestBody.set("contents", contentsArray);

        // Configuración de generación
        ObjectNode generationConfig = MAPPER.createObjectNode();
        generationConfig.put("temperature", 0);
        generationConfig.put("maxOutputTokens", 300);
        requestBody.set("generationConfig", generationConfig);

        // Tools
        requestBody.set("tools", tools);
        ObjectNode toolConfig = MAPPER.createObjectNode();
        ObjectNode functionCallingConfig = MAPPER.createObjectNode();
        functionCallingConfig.put("mode", "AUTO");
        toolConfig.set("functionCallingConfig", functionCallingConfig);
        requestBody.set("toolConfig", toolConfig);

        String jsonBody = MAPPER.writeValueAsString(requestBody);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "?key=" + apiKey))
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

    private String ejecutarHerramientaReal(String functionName, JsonNode arguments, DatosNormalizados datos) {
        try {
            return switch (functionName) {
                case "verificar_email_existente" -> {
                    String email = arguments.path("email").asText(datos.getEmail());
                    ExisteEmailResponse response = inscripcionService.verificarEmailExiste(email);
                    yield MAPPER.writeValueAsString(response);
                }
                case "validar_codigo_promo" -> {
                    String codigo = arguments.path("codigo").asText(datos.getCodigoPromocional());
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
     * Parte de un mensaje (texto, functionCall o functionResponse)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record Part(
            String text,
            JsonNode functionCall,
            JsonNode functionResponse,
            JsonNode thoughtSignature
    ) {
        public Part(String text) {
            this(text, null, null, null);
        }

        public Part(String text, JsonNode functionCall) {
            this(text, functionCall, null, null);
        }

        public Part(String text, JsonNode functionCall, JsonNode functionResponse) {
            this(text, functionCall, functionResponse, null);
        }
    }

    /**
     * Contenido de un mensaje (role + parts)
     */
    private record Content(String role, List<Part> parts) {
    }

    /**
     * Llamada a función extraída de la respuesta
     */
    private record FunctionCall(String name, JsonNode args) {
    }
}