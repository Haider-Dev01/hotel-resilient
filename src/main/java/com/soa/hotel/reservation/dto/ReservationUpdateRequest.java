package com.soa.hotel.reservation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

@Schema(description = "Modification des dates et de la quantité ; chambre et nom du client non modifiables")
public record ReservationUpdateRequest(
        @NotNull
        @Positive
        Integer quantite,

        @NotNull
        @FutureOrPresent
        LocalDate dateArrivee,

        @NotNull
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
