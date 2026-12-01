package com.soa.hotel.reservation;

import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;

public final class ReservationSpecifications {

    private ReservationSpecifications() {
    }

    public static Specification<ReservationHotel> avecStatut(StatutReservation statut) {
        if (statut == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("statut"), statut);
    }

    public static Specification<ReservationHotel> avecNomClient(String nomClient) {
        if (nomClient == null || nomClient.isBlank()) {
            return null;
        }
        String motif = "%" + nomClient.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("nomClient")), motif);
    }

    public static Specification<ReservationHotel> avecChambreId(UUID chambreId) {
        if (chambreId == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("chambre").get("id"), chambreId);
    }
}
