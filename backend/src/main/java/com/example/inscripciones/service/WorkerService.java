package com.example.inscripciones.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Servicio para llamar al Worker de Cloudflare que envía emails de notificación.
 * La llamada es asíncrona (fire-and-forget): los fallos se loguean pero no rompen la respuesta.
 */
@Service
public class WorkerService {

    private static final Logger log = LoggerFactory.getLogger(WorkerService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RestClient restClient;
    private final String workerUrl;
    private final String workerApiKey;
    private final int timeoutSeconds = 5;

    public WorkerService(
            @Value("${worker.url}") String workerUrl,
            @Value("${worker.api-key}") String workerApiKey
    ) {
        this.workerUrl = workerUrl;
        this.workerApiKey = workerApiKey;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeoutSeconds * 1000);
        requestFactory.setReadTimeout(timeoutSeconds * 1000);

        this.restClient = RestClient.builder()
                .baseUrl(workerUrl)
                .defaultHeader("x-api-key", workerApiKey)
                .defaultHeader("Content-Type", "application/json")
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Notifica al worker de forma asíncrona.
     * No lanza excepciones; los errores se registran en log.
     *
     * @param para         email destinatario
     * @param nombre       nombre del inscrito
     * @param estado       estado del dictamen (APROBADO, RECHAZADO, REVISION)
     * @param errores      lista de errores
     * @param montoFinal   monto final (si aprobado) u original
     */
    public void notificarAsync(String para, String nombre, String estado,
                               List<String> errores, BigDecimal montoFinal) {
        CompletableFuture.runAsync(() -> {
            try {
                notificar(para, nombre, estado, errores, montoFinal);
            } catch (Exception e) {
                log.error("Error notificando al worker (fire-and-forget): {}", e.getMessage());
            }
        });
    }

    /**
     * Notifica al worker (síncrono, usado internamente por notificarAsync).
     */
    private void notificar(String para, String nombre, String estado,
                           List<String> errores, BigDecimal montoFinal) {
        if (workerUrl == null || workerUrl.isBlank() || workerApiKey == null || workerApiKey.isBlank()) {
            log.warn("Worker no configurado (worker.url o worker.api-key vacíos), saltando notificación");
            return;
        }

        try {
            Map<String, Object> body = Map.of(
                    "para", para,
                    "nombre", nombre,
                    "estado", estado,
                    "errores", errores,
                    "montoFinal", montoFinal != null ? montoFinal.doubleValue() : 0.0
            );

            String response = restClient.post()
                    .uri("/notificar")
                    .body(body)
                    .retrieve()
                    .body(String.class);

            log.debug("Worker notificación exitosa: {}", response);
        } catch (Exception e) {
            log.error("Falló notificación al worker: {}", e.getMessage());
            throw e; // Para que notificarAsync lo capture y loguee
        }
    }
}