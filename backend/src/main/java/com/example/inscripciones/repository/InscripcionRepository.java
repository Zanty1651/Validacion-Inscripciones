package com.example.inscripciones.repository;

import com.example.inscripciones.model.Inscripcion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio para la entidad Inscripcion.
 * Proporciona operaciones CRUD básicas y consultas personalizadas.
 */
@Repository
public interface InscripcionRepository extends JpaRepository<Inscripcion, Long> {

    /**
     * Verifica si existe una inscripción con el email dado.
     *
     * @param email email a verificar
     * @return true si existe, false en caso contrario
     */
    boolean existsByEmail(String email);

    /**
     * Busca una inscripción por email.
     *
     * @param email email a buscar
     * @return la inscripción si existe, null en caso contrario
     */
    Inscripcion findByEmail(String email);
}