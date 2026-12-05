package com.example.inscripciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * DTO de respuesta completa del endpoint POST /api/inscripciones.
 * Contiene el dictamen y la inscripción guardada (solo si APROBADO).
 */
public class InscripcionResponse {

    @JsonProperty("dictamen")
    private DictamenDTO dictamen;

    @JsonProperty("inscripcion")
    private InscripcionDTO inscripcion;

    public InscripcionResponse() {
    }

    public InscripcionResponse(DictamenDTO dictamen, InscripcionDTO inscripcion) {
        this.dictamen = dictamen;
        this.inscripcion = inscripcion;
    }

    public DictamenDTO getDictamen() {
        return dictamen;
    }

    public void setDictamen(DictamenDTO dictamen) {
        this.dictamen = dictamen;
    }

    public InscripcionDTO getInscripcion() {
        return inscripcion;
    }

    public void setInscripcion(InscripcionDTO inscripcion) {
        this.inscripcion = inscripcion;
    }
}