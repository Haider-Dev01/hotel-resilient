package com.soa.hotel.reservation;

import com.soa.hotel.reservation.dto.ReservationResponse;

final class ReservationMapper {

    private ReservationMapper() {
    }

    static ReservationResponse toResponse(ReservationHotel reservation) {
        return toResponse(reservation, null);
    }

    static ReservationResponse toResponse(ReservationHotel reservation, String avertissement) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getChambre().getId(),
                reservation.getNomClient(),
                reservation.getQuantite(),
                reservation.getDateArrivee(),
                reservation.getDateDepart(),
                reservation.getStatut(),
                reservation.getPaiementId(),
                avertissement
        );
    }
}
