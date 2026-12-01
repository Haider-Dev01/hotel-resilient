package com.soa.hotel.reservation;

import com.soa.hotel.reservation.dto.ReservationResponse;

import java.util.UUID;

public record ContexteAnnulation(boolean dejaAnnulee, UUID paiementId, ReservationResponse snapshot) {
}
