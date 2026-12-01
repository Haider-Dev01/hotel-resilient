package com.soa.hotel.paiement.dto;

import org.springframework.http.HttpStatus;

import java.util.UUID;

public sealed interface ResultatPaiement {

    record Accepte(UUID paiementId) implements ResultatPaiement {
    }

    record Refuse(String message) implements ResultatPaiement {
    }

    record Invalide(String message) implements ResultatPaiement {
    }

    record DejaPaye() implements ResultatPaiement {
    }

    record Indisponible(HttpStatus status, String msg) implements ResultatPaiement {
    }
}
