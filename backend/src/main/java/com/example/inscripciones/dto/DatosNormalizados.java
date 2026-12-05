package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * DTO que representa los datos de inscripción ya normalizados.
 * Se usa tanto en la petición al agente como en la respuesta del dictamen.
 */
public class DatosNormalizados {

    @JsonProperty("nombre")
    private String nombre;

    @JsonProperty("email")
    private String email;

    @JsonProperty("codigo_promocional")
    private String codigoPromocional;

    @JsonProperty("monto")
    private BigDecimal monto;

    public DatosNormalizados() {
    }

    public DatosNormalizados(String nombre, String email, String codigoPromocional, BigDecimal monto) {
        this.nombre = nombre;
        this.email = email;
        this.codigoPromocional = codigoPromocional;
        this.monto = monto;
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

    public BigDecimal getMonto() {
        return monto;
    }

    public void setMonto(BigDecimal monto) {
        this.monto = monto;
    }
}