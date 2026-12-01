package com.soa.hotel.paiement.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PaiementRequest(UUID reservationId, BigDecimal montant) {
}
