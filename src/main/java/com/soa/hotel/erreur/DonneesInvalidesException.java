package com.soa.hotel.erreur;

public class DonneesInvalidesException extends RuntimeException {

    public DonneesInvalidesException(String message) {
        super(message);
    }
}
