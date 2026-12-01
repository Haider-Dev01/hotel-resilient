package com.soa.hotel.paiement.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PaiementResponse(
        UUID id,
        UUID reservationId,
        BigDecimal montant,
        String statut,
        String datePaiement
) {
}
