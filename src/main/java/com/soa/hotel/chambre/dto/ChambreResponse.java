package com.soa.hotel.chambre.dto;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import com.soa.hotel.chambre.TypeChambre;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.UUID;

@JacksonXmlRootElement(localName = "chambre")
@Schema(description = "Chambre renvoyée au client (sans le champ technique version)")
public record ChambreResponse(
        UUID id,
        String numeroChambre,
        TypeChambre typeChambre,
        BigDecimal prixNuit,
        Integer quantite
) {
}
