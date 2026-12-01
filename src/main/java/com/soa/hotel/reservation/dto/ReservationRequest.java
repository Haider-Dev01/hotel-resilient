package com.soa.hotel.reservation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Création d'une réservation de chambre")
public record ReservationRequest(
        @NotNull
        @Schema(description = "Identifiant de la chambre à réserver")
        UUID chambreId,

        @NotBlank
        @Size(max = 200)
        @Schema(description = "Nom du client, 200 caractères max (VARCHAR métier)")
        String nomClient,

        @NotNull
        @Positive
        Integer quantite,

        @NotNull
        @FutureOrPresent
        @Schema(description = "Date d'arrivée, aujourd'hui ou plus tard")
        LocalDate dateArrivee,

        @NotNull
        @Schema(description = "Date de départ, strictement après l'arrivée")
        LocalDate dateDepart
) {

    @AssertTrue(message = "Dates invalides")
    public boolean isPeriodeValide() {
        if (dateArrivee == null || dateDepart == null) {
            return true;
        }
        return dateDepart.isAfter(dateArrivee);
    }
}
