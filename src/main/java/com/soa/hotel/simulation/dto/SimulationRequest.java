package com.soa.hotel.simulation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "État complet des trois interrupteurs de simulation (remplacement, pas de patch)")
public record SimulationRequest(
        @NotNull
        @Schema(description = "Si vrai, ~taux-erreur % des requêtes métier renvoient 503", example = "false")
        Boolean pannesAleatoires,

        @NotNull
        @Schema(description = "Si vrai, chaque requête métier dort lenteur-ms avant de répondre", example = "false")
        Boolean lenteur,

        @NotNull
        @Schema(description = "Si vrai, toutes les URI métier renvoient 503 immédiatement", example = "false")
        Boolean indisponible
) {
}
