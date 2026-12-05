package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * DTO que representa el dictamen final del agente validador.
 * Contiene el estado, datos normalizados, errores y herramientas usadas.
 */
public class DictamenDTO {

    @JsonProperty("estado")
    private String estado; // APROBADO, RECHAZADO, REVISION

    @JsonProperty("datos_normalizados")
    private DatosNormalizados datosNormalizados;

    @JsonProperty("errores")
    private List<String> errores;

    @JsonProperty("herramientas_usadas")
    private List<String> herramientasUsadas;

    public DictamenDTO() {
    }

    public DictamenDTO(String estado, DatosNormalizados datosNormalizados,
                       List<String> errores, List<String> herramientasUsadas) {
        this.estado = estado;
        this.datosNormalizados = datosNormalizados;
        this.errores = errores;
        this.herramientasUsadas = herramientasUsadas;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public DatosNormalizados getDatosNormalizados() {
        return datosNormalizados;
    }

    public void setDatosNormalizados(DatosNormalizados datosNormalizados) {
        this.datosNormalizados = datosNormalizados;
    }

    public List<String> getErrores() {
        return errores;
    }

    public void setErrores(List<String> errores) {
        this.errores = errores;
    }

    public List<String> getHerramientasUsadas() {
        return herramientasUsadas;
    }

    public void setHerramientasUsadas(List<String> herramientasUsadas) {
        this.herramientasUsadas = herramientasUsadas;
    }
}