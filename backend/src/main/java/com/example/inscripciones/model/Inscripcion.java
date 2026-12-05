package com.example.inscripciones.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entidad que representa una inscripción en el sistema.
 * Mapeada a la tabla 'inscripciones' en la base de datos.
 */
@Entity
@Table(name = "inscripciones", uniqueConstraints = @UniqueConstraint(columnNames = "email"))
public class Inscripcion implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "nombre", length = 100, nullable = false)
    private String nombre;

    @Column(name = "email", length = 150, nullable = false)
    private String email;

    @Column(name = "codigo_promocional", length = 50)
    private String codigoPromocional;

    @Column(name = "descuento_aplicado", nullable = false)
    private Integer descuentoAplicado;

    @Column(name = "monto_original", precision = 12, scale = 2, nullable = false)
    private BigDecimal montoOriginal;

    @Column(name = "monto_final", precision = 12, scale = 2, nullable = false)
    private BigDecimal montoFinal;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /**
     * Constructor por defecto requerido por JPA.
     */
    public Inscripcion() {
    }

    /**
     * Constructor con todos los campos excepto id y fecha (se generan automáticamente).
     *
     * @param nombre             nombre del inscrito
     * @param email              email del inscrito
     * @param codigoPromocional  código promocional usado (puede ser null)
     * @param descuentoAplicado  descuento aplicado (0 si no hay promo)
     * @param montoOriginal      monto original
     * @param montoFinal         monto final con descuento
     */
    public Inscripcion(String nombre, String email, String codigoPromocional,
                       Integer descuentoAplicado, BigDecimal montoOriginal, BigDecimal montoFinal) {
        this.nombre = nombre;
        this.email = email;
        this.codigoPromocional = codigoPromocional;
        this.descuentoAplicado = descuentoAplicado;
        this.montoOriginal = montoOriginal;
        this.montoFinal = montoFinal;
        this.fechaCreacion = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getCodigoPromocional() {
        return codigoPromocional;
    }

    public void setCodigoPromocional(String codigoPromocional) {
        this.codigoPromocional = codigoPromocional;
    }

    public Integer getDescuentoAplicado() {
        return descuentoAplicado;
    }

    public void setDescuentoAplicado(Integer descuentoAplicado) {
        this.descuentoAplicado = descuentoAplicado;
    }

    public BigDecimal getMontoOriginal() {
        return montoOriginal;
    }

    public void setMontoOriginal(BigDecimal montoOriginal) {
        this.montoOriginal = montoOriginal;
    }

    public BigDecimal getMontoFinal() {
        return montoFinal;
    }

    public void setMontoFinal(BigDecimal montoFinal) {
        this.montoFinal = montoFinal;
    }

    public LocalDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(LocalDateTime fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }
}