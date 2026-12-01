package com.soa.hotel.journal.dto;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.UUID;

@JacksonXmlRootElement(localName = "erreurJournal")
@Schema(description = "Entrée du journal des erreurs HTTP")
public record JournalErreurResponse(
        UUID id,
        LocalDateTime dateErreur,
        int codeHttp,
        String message
) {
}
