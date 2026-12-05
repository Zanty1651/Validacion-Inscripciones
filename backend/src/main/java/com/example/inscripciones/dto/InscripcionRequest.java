package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * DTO para la petición de creación de inscripción.
 * Contiene los datos crudos enviados por el frontend antes de normalizar.
 */
public class InscripcionRequest {

    @JsonProperty("nombre")
    private String nombre;

    @JsonProperty("email")
    private String email;

    @JsonProperty("codigo_promocional")
    private String codigoPromocional;

    @JsonProperty("monto")
    private BigDecimal monto;

    public InscripcionRequest() {
    }

    public InscripcionRequest(String nombre, String email, String codigoPromocional, BigDecimal monto) {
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