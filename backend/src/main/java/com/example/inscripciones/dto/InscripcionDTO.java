package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO para representar una inscripción en las respuestas (GET y POST aprobado).
 * No incluye información sensible innecesaria.
 */
public class InscripcionDTO {

    @JsonProperty("id")
    private Long id;

    @JsonProperty("nombre")
    private String nombre;

    @JsonProperty("email")
    private String email;

    @JsonProperty("codigo_promocional")
    private String codigoPromocional;

    @JsonProperty("descuento_aplicado")
    private Integer descuentoAplicado;

    @JsonProperty("monto_original")
    private BigDecimal montoOriginal;

    @JsonProperty("monto_final")
    private BigDecimal montoFinal;

    @JsonProperty("fecha_creacion")
    private LocalDateTime fechaCreacion;

    public InscripcionDTO() {
    }

    public InscripcionDTO(Long id, String nombre, String email, String codigoPromocional,
                          Integer descuentoAplicado, BigDecimal montoOriginal,
                          BigDecimal montoFinal, LocalDateTime fechaCreacion) {
        this.id = id;
        this.nombre = nombre;
        this.email = email;
        this.codigoPromocional = codigoPromocional;
        this.descuentoAplicado = descuentoAplicado;
        this.montoOriginal = montoOriginal;
        this.montoFinal = montoFinal;
        this.fechaCreacion = fechaCreacion;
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