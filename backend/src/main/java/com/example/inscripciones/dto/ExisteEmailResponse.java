package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * DTO de respuesta para el endpoint GET /api/inscripciones/existe.
 */
public class ExisteEmailResponse {

    @JsonProperty("existe")
    private boolean existe;

    public ExisteEmailResponse() {
    }

    public ExisteEmailResponse(boolean existe) {
        this.existe = existe;
    }

    public boolean isExiste() {
        return existe;
    }

    public void setExiste(boolean existe) {
        this.existe = existe;
    }
}