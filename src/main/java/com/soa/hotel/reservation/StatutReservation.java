package com.soa.hotel.reservation;

/**
 * Machine à états des réservations (spec §5, cycle de vie).
 * Toute transition autorisée ou refusée se décide ici.
 */
public enum StatutReservation {
    EN_ATTENTE,
    CONFIRMEE,
    ANNULEE;

    /**
     * Spec §5 : EN_ATTENTE → CONFIRMEE | ANNULEE ;
     * CONFIRMEE → ANNULEE seulement (re-confirmer = 409) ;
     * ANNULEE → ANNULEE (idempotence), pas de retour vers CONFIRMEE.
     */
    public boolean peutAllerVers(StatutReservation cible) {
        if (cible == null) {
            return false;
        }
        return switch (this) {
            case EN_ATTENTE -> cible == CONFIRMEE || cible == ANNULEE;
            case CONFIRMEE -> cible == ANNULEE;
            case ANNULEE -> cible == ANNULEE;
        };
    }
}
