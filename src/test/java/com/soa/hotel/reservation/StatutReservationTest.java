package com.soa.hotel.reservation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatutReservationTest {

    @Test
    void tableSpecTransitions() {
        assertTrue(StatutReservation.EN_ATTENTE.peutAllerVers(StatutReservation.CONFIRMEE));
        assertTrue(StatutReservation.EN_ATTENTE.peutAllerVers(StatutReservation.ANNULEE));
        assertTrue(StatutReservation.CONFIRMEE.peutAllerVers(StatutReservation.ANNULEE));
        assertTrue(StatutReservation.ANNULEE.peutAllerVers(StatutReservation.ANNULEE));
        assertFalse(StatutReservation.ANNULEE.peutAllerVers(StatutReservation.CONFIRMEE));
        assertFalse(StatutReservation.CONFIRMEE.peutAllerVers(StatutReservation.CONFIRMEE));
    }
}
