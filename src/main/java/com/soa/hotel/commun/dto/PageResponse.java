package com.soa.hotel.commun.dto;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@JacksonXmlRootElement(localName = "page")
@Schema(description = "Page au format de la spec : content, page, size, totalElements, totalPages")
public record PageResponse<T>(
        @JacksonXmlElementWrapper(localName = "content")
        @Schema(description = "Éléments de la page courante")
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
