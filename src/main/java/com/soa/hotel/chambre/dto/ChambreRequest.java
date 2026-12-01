package com.soa.hotel.chambre.dto;

import com.soa.hotel.chambre.TypeChambre;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

@Schema(description = "Données d'une chambre à créer ou modifier")
public record ChambreRequest(
        @NotBlank
        @Schema(description = "Numéro unique affiché au client", example = "101")
        String numeroChambre,

        @NotNull
        @Schema(description = "SIMPLE, DOUBLE ou SUITE")
        TypeChambre typeChambre,

        @NotNull
        @Positive
        @Schema(description = "Prix par nuit, strictement positif", example = "80.00")
        BigDecimal prixNuit,

        @NotNull
        @PositiveOrZero
        @Schema(description = "Nombre de chambres de ce type disponibles", example = "5")
        Integer quantite
) {
}
