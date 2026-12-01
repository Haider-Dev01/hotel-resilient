package com.soa.hotel.erreur;

import org.springframework.http.HttpStatus;

public class ServiceIndisponibleException extends RuntimeException {

    private final HttpStatus status;

    public ServiceIndisponibleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
