package com.soa.hotel.reservation.dto;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import com.soa.hotel.reservation.StatutReservation;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.UUID;

@JacksonXmlRootElement(localName = "reservation")
@Schema(description = "Réservation renvoyée au client")
public record ReservationResponse(
        UUID id,
        UUID chambreId,
        String nomClient,
        Integer quantite,
        LocalDate dateArrivee,
        LocalDate dateDepart,
        StatutReservation statut,
        @Schema(description = "Identifiant du paiement MS3, absent tant que non confirmée")
        UUID paiementId,
        @Schema(description = "Présent seulement si le remboursement a échoué (traitement manuel)")
        String avertissement
) {
    public ReservationResponse avecAvertissement(String message) {
        return new ReservationResponse(
                id, chambreId, nomClient, quantite, dateArrivee, dateDepart, statut, paiementId, message);
    }
}
