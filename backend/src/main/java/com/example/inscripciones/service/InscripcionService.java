package com.example.inscripciones.service;

import com.example.inscripciones.dto.ExisteEmailResponse;
import com.example.inscripciones.model.Inscripcion;
import com.example.inscripciones.repository.InscripcionRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Servicio para la lógica de negocio de inscripciones.
 * Compartida entre el agente (herramienta verificar_email_existente) y el endpoint GET.
 */
@Service
public class InscripcionService {

    private final InscripcionRepository inscripcionRepository;

    public InscripcionService(InscripcionRepository inscripcionRepository) {
        this.inscripcionRepository = inscripcionRepository;
    }

    /**
     * Verifica si un email ya está registrado en la base de datos.
     *
     * @param email email a verificar (ya normalizado a minúsculas)
     * @return respuesta con existencia
     */
    public ExisteEmailResponse verificarEmailExiste(String email) {
        boolean existe = false;
        if (email != null) {
            existe = inscripcionRepository.existsByEmail(email);
        }
        return new ExisteEmailResponse(existe);
    }

    /**
     * Guarda una inscripción aprobada en la base de datos.
     *
     * @param inscripcion inscripción a guardar
     * @return inscripción guardada con ID generado
     */
    public Inscripcion guardar(Inscripcion inscripcion) {
        return inscripcionRepository.save(inscripcion);
    }

    /**
     * Obtiene todas las inscripciones aprobadas (para el endpoint GET).
     *
     * @return lista de inscripciones
     */
    public List<Inscripcion> obtenerTodas() {
        return inscripcionRepository.findAll();
    }
}