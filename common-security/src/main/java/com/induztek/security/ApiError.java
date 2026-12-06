package com.induztek.security;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Cuerpo JSON uniforme para todos los errores HTTP de los microservicios. */
@Schema(description = "Cuerpo JSON uniforme de todos los errores. Nunca incluye trazas ni detalles internos.")
public record ApiError(
        @Schema(description = "Momento del error (ISO-8601, UTC).", example = "2026-11-23T21:30:00Z") String timestamp,
        @Schema(description = "Código HTTP.", example = "404") int status,
        @Schema(description = "Nombre estándar del código HTTP.", example = "Not Found") String error,
        @Schema(description = "Código estable del error, pensado para que la app decida qué mostrar.", example = "NOT_FOUND") String code,
        @Schema(description = "Mensaje legible del error.", example = "Equipment not found") String message,
        @Schema(description = "Ruta que se pidió.", example = "/api/equipos/TR-500KVA-01") String path,
        @Schema(description = "Errores por campo; solo se llena en errores de validación (400), si no viene vacío.") List<FieldDetail> details) {

    @Schema(description = "Error de validación de un campo.")
    public record FieldDetail(
            @Schema(description = "Nombre del campo inválido.", example = "email") String field,
            @Schema(description = "Motivo por el que no es válido.", example = "must be a well-formed email address") String message) {
    }
}
