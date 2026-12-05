package com.example.inscripciones;

import com.example.inscripciones.agent.FakeLlmClient;
import com.example.inscripciones.agent.LlmClient;
import com.example.inscripciones.dto.DictamenDTO;
import com.example.inscripciones.dto.DatosNormalizados;
import com.example.inscripciones.dto.InscripcionRequest;
import com.example.inscripciones.dto.InscripcionResponse;
import com.example.inscripciones.model.Inscripcion;
import com.example.inscripciones.repository.InscripcionRepository;
import com.example.inscripciones.repository.PromocionRepository;
import com.example.inscripciones.service.DictamenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de integración para el endpoint POST /api/inscripciones.
 * Usa perfil 'test' con H2 en modo MySQL y FakeLlmClient.
 * Valida la salida EXACTA según la tabla de casos de la especificación.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InscripcionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InscripcionRepository inscripcionRepository;

    @Autowired
    private PromocionRepository promocionRepository;

    @Autowired
    private DictamenService dictamenService;

    @Autowired
    private FakeLlmClient fakeLlmClient;

    @BeforeEach
    void setUp() {
        // Limpiar base de datos antes de cada test
        inscripcionRepository.deleteAll();
        promocionRepository.deleteAll();

        // Re-insertar semilla (DataSeeder no corre en tests con create-drop)
        promocionRepository.save(new com.example.inscripciones.model.Promocion("DESC10", 10, true));
        promocionRepository.save(new com.example.inscripciones.model.Promocion("VERANO20", 20, true));
        promocionRepository.save(new com.example.inscripciones.model.Promocion("VIEJO50", 50, false));
        inscripcionRepository.save(new Inscripcion(
                "Usuario Ocupado",
                "ocupado@mail.com",
                null,
                0,
                new BigDecimal("10000.00"),
                new BigDecimal("10000.00")
        ));
    }

    // ========== CASO 1: Nombre muy corto -> RECHAZADO ==========
    @Test
    void testCaso1_NombreMuyCorto_Rechazado() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                "A",
                "juan@mail.com",
                "DESC10",
                new BigDecimal("50000")
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA
        assertThat(response.getDictamen().getEstado()).isEqualTo("RECHAZADO");
        assertThat(response.getDictamen().getErrores()).containsExactly(
                "El nombre debe tener al menos 2 caracteres"
        );
        assertThat(response.getDictamen().getHerramientasUsadas()).isEmpty();
        assertThat(response.getInscripcion()).isNull();
    }

    // ========== CASO 2: Promo inválida -> REVISION ==========
    @Test
    void testCaso2_PromoInvalida_Revision() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                "  Juan Perez ",
                "JUAN@MAIL.COM",
                "promo99",
                new BigDecimal("50000")
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA (normalizados: "Juan Perez", "juan@mail.com", "PROMO99")
        assertThat(response.getDictamen().getEstado()).isEqualTo("REVISION");
        assertThat(response.getDictamen().getErrores()).containsExactly(
                "Código promocional inválido o expirado"
        );
        assertThat(response.getDictamen().getHerramientasUsadas()).containsExactly(
                "verificar_email_existente",
                "validar_codigo_promo"
        );
        assertThat(response.getDictamen().getDatosNormalizados().getNombre()).isEqualTo("Juan Perez");
        assertThat(response.getDictamen().getDatosNormalizados().getEmail()).isEqualTo("juan@mail.com");
        assertThat(response.getDictamen().getDatosNormalizados().getCodigoPromocional()).isEqualTo("PROMO99");
        assertThat(response.getInscripcion()).isNull();
    }

    // ========== CASO 3: Todo válido con DESC10 -> APROBADO ==========
    @Test
    void testCaso3_TodoValidoConPromo_Aprobado() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                "Ana Gómez",
                "ana@mail.com",
                "DESC10",
                new BigDecimal("80000")
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA
        assertThat(response.getDictamen().getEstado()).isEqualTo("APROBADO");
        assertThat(response.getDictamen().getErrores()).isEmpty();
        assertThat(response.getDictamen().getHerramientasUsadas()).containsExactly(
                "verificar_email_existente",
                "validar_codigo_promo"
        );
        assertThat(response.getInscripcion()).isNotNull();
        assertThat(response.getInscripcion().getNombre()).isEqualTo("Ana Gómez");
        assertThat(response.getInscripcion().getEmail()).isEqualTo("ana@mail.com");
        assertThat(response.getInscripcion().getCodigoPromocional()).isEqualTo("DESC10");
        assertThat(response.getInscripcion().getDescuentoAplicado()).isEqualTo(10);
        // monto_final = 80000 * (100 - 10) / 100 = 72000
        assertThat(response.getInscripcion().getMontoFinal()).isEqualByComparingTo("72000.00");
    }

    // ========== CASO 4: Sin promo -> APROBADO ==========
    @Test
    void testCaso4_SinPromo_Aprobado() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                "Ana Gómez",
                "ana@mail.com",
                null,
                new BigDecimal("80000")
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA
        assertThat(response.getDictamen().getEstado()).isEqualTo("APROBADO");
        assertThat(response.getDictamen().getErrores()).isEmpty();
        assertThat(response.getDictamen().getHerramientasUsadas()).containsExactly(
                "verificar_email_existente"
        );
        assertThat(response.getInscripcion()).isNotNull();
        assertThat(response.getInscripcion().getDescuentoAplicado()).isEqualTo(0);
        // monto_final = monto_original (sin descuento)
        assertThat(response.getInscripcion().getMontoFinal()).isEqualByComparingTo("80000.00");
    }

    // ========== CASO 5: Email ya existe -> RECHAZADO ==========
    @Test
    void testCaso5_EmailYaExiste_Rechazado() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                "Luis",
                "ocupado@mail.com",
                null,
                new BigDecimal("1000")
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA
        assertThat(response.getDictamen().getEstado()).isEqualTo("RECHAZADO");
        assertThat(response.getDictamen().getErrores()).containsExactly(
                "El email ya está registrado"
        );
        assertThat(response.getDictamen().getHerramientasUsadas()).containsExactly(
                "verificar_email_existente"
        );
        assertThat(response.getInscripcion()).isNull();
    }

    // ========== CASO 6: Herramienta email lanza excepción -> REVISION ==========
    @Test
    void testCaso6_HerramientaFalla_Revision() throws Exception {
        // Usar un FakeLlmClient modificado que simule fallo en herramienta email
        // Para este test, inyectamos un comportamiento especial
        // Nota: El FakeLlmClient actual no simula fallos de herramienta,
        // así que verificamos que el DictamenService maneja falloHerramienta=true

        DatosNormalizados datos = new DatosNormalizados(
                "Test User",
                "test@mail.com",
                null,
                new BigDecimal("10000")
        );

        var respuestaEmail = new com.example.inscripciones.dto.ExisteEmailResponse(false);
        var respuestaPromo = (com.example.inscripciones.dto.ValidarPromoResponse) null;

        LlmClient.AgentResult resultadoAgente = new LlmClient.AgentResult(
                false, // nombre_ambiguo
                List.of("verificar_email_existente"),
                true, // falloHerramienta
                "Simulated tool failure"
        );

        DictamenDTO dictamen = dictamenService.calcularDictamen(
                datos,
                List.of(), // sin errores locales
                respuestaEmail,
                respuestaPromo,
                resultadoAgente
        );

        // Validar salida EXACTA
        assertThat(dictamen.getEstado()).isEqualTo("REVISION");
        assertThat(dictamen.getErrores()).containsExactly(
                "No se pudo completar la verificación con las herramientas"
        );
        assertThat(dictamen.getHerramientasUsadas()).containsExactly(
                "verificar_email_existente"
        );
    }

    // ========== CASO 7: Todos null/inválidos -> RECHAZADO (3 errores) ==========
    @Test
    void testCaso7_TodosInvalidos_Rechazado() throws Exception {
        InscripcionRequest request = new InscripcionRequest(
                null,
                "juan@",
                null,
                BigDecimal.ZERO
        );

        MvcResult result = mockMvc.perform(post("/api/inscripciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andReturn();

        InscripcionResponse response = fromJson(result.getResponse().getContentAsString(), InscripcionResponse.class);

        // Validar salida EXACTA (orden: nombre, email, monto)
        assertThat(response.getDictamen().getEstado()).isEqualTo("RECHAZADO");
        assertThat(response.getDictamen().getErrores()).containsExactly(
                "El nombre es obligatorio",
                "El email no tiene un formato válido",
                "El monto debe ser un número mayor a 0"
        );
        assertThat(response.getDictamen().getHerramientasUsadas()).isEmpty();
        assertThat(response.getInscripcion()).isNull();
    }

    // Helper methods
    private String toJson(Object obj) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(obj);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private <T> T fromJson(String json, Class<T> clazz) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, clazz);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Configuración de test: usa FakeLlmClient en lugar del real.
     */
    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        LlmClient llmClient() {
            return new FakeLlmClient();
        }
    }
}