package com.example.inscripciones.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.io.Serializable;

/**
 * Entidad que representa una promoción en el sistema.
 * Mapeada a la tabla 'promociones' en la base de datos.
 */
@Entity
@Table(name = "promociones")
public class Promocion implements Serializable {

    @Id
    @Column(name = "codigo", length = 50, nullable = false)
    private String codigo;

    @Column(name = "descuento", nullable = false)
    private Integer descuento;

    @Column(name = "activo", nullable = false)
    private Boolean activo;

    /**
     * Constructor por defecto requerido por JPA.
     */
    public Promocion() {
    }

    /**
     * Constructor con todos los campos.
     *
     * @param codigo    código único de la promoción
     * @param descuento porcentaje de descuento
     * @param activo    si la promoción está activa
     */
    public Promocion(String codigo, Integer descuento, Boolean activo) {
        this.codigo = codigo;
        this.descuento = descuento;
        this.activo = activo;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public Integer getDescuento() {
        return descuento;
    }

    public void setDescuento(Integer descuento) {
        this.descuento = descuento;
    }

    public Boolean getActivo() {
        return activo;
    }

    public void setActivo(Boolean activo) {
        this.activo = activo;
    }
}