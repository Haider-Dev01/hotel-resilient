package com.soa.hotel.paiement;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalculateurMontantTest {

    private final CalculateurMontant calculateur = new CalculateurMontant();

    @Test
    void quantiteFoisNuitsFoisPrixArrondi() {
        BigDecimal montant = calculateur.calculer(
                new BigDecimal("80.00"),
                2,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4)
        );
        assertEquals(0, new BigDecimal("480.00").compareTo(montant));
    }
}
