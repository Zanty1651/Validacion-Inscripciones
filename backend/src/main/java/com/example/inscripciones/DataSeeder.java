package com.example.inscripciones;

import com.example.inscripciones.model.Inscripcion;
import com.example.inscripciones.model.Promocion;
import com.example.inscripciones.repository.InscripcionRepository;
import com.example.inscripciones.repository.PromocionRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Componente que inserta datos semilla en la base de datos al iniciar la aplicación.
 * Solo inserta si las tablas están vacías.
 * Activo en todos los perfiles (local y prod).
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private final PromocionRepository promocionRepository;
    private final InscripcionRepository inscripcionRepository;

    public DataSeeder(PromocionRepository promocionRepository,
                      InscripcionRepository inscripcionRepository) {
        this.promocionRepository = promocionRepository;
        this.inscripcionRepository = inscripcionRepository;
    }

    @Override
    public void run(String... args) {
        seedPromociones();
        seedInscripciones();
    }

    /**
     * Inserta las promociones semilla si la tabla está vacía.
     * Promociones: DESC10 (10%, activo), VERANO20 (20%, activo), VIEJO50 (50%, inactivo)
     */
    private void seedPromociones() {
        if (promocionRepository.count() == 0) {
            promocionRepository.save(new Promocion("DESC10", 10, true));
            promocionRepository.save(new Promocion("VERANO20", 20, true));
            promocionRepository.save(new Promocion("VIEJO50", 50, false));
        }
    }

    /**
     * Inscribe una inscripción semilla si la tabla está vacía.
     * Email: ocupado@mail.com
     */
    private void seedInscripciones() {
        if (inscripcionRepository.count() == 0) {
            // monto_original = 10000, descuento 0, monto_final = 10000
            inscripcionRepository.save(new Inscripcion(
                    "Usuario Ocupado",
                    "ocupado@mail.com",
                    null,
                    0,
                    new BigDecimal("10000.00"),
                    new BigDecimal("10000.00")
            ));
        }
    }
}