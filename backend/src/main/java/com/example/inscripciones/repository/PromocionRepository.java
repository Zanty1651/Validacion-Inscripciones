package com.example.inscripciones.repository;

import com.example.inscripciones.model.Promocion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio para la entidad Promocion.
 * Proporciona operaciones CRUD básicas y consultas personalizadas.
 */
@Repository
public interface PromocionRepository extends JpaRepository<Promocion, String> {

    /**
     * Busca una promoción por su código y verifica si está activa.
     *
     * @param codigo código de la promoción
     * @return la promoción si existe y está activa, null en caso contrario
     */
    Promocion findByCodigoAndActivoTrue(String codigo);
}