package com.soa.hotel.erreur;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@JacksonXmlRootElement(localName = "erreur")
@Schema(description = "Format d'erreur commun (timestamp, status, error, message, path)")
public record ErreurResponse(
        LocalDateTime timestamp,
        int status,
        @Schema(description = "Libellé HTTP, ex. Conflict")
        String error,
        String message,
        String path
) {
}
