package com.soa.hotel.paiement;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
public class CalculateurMontant {

    public BigDecimal calculer(BigDecimal prixNuit, int quantite, LocalDate dateArrivee, LocalDate dateDepart) {
        long nuits = ChronoUnit.DAYS.between(dateArrivee, dateDepart);
        return prixNuit
                .multiply(BigDecimal.valueOf(quantite))
                .multiply(BigDecimal.valueOf(nuits))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
