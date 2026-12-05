package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * DTO de respuesta para el endpoint GET /api/promociones/{codigo}.
 */
public class ValidarPromoResponse {

    @JsonProperty("valido")
    private boolean valido;

    @JsonProperty("descuento")
    private int descuento;

    public ValidarPromoResponse() {
    }

    public ValidarPromoResponse(boolean valido, int descuento) {
        this.valido = valido;
        this.descuento = descuento;
    }

    public boolean isValido() {
        return valido;
    }

    public void setValido(boolean valido) {
        this.valido = valido;
    }

    public int getDescuento() {
        return descuento;
    }

    public void setDescuento(int descuento) {
        this.descuento = descuento;
    }
}