package com.soa.hotel.simulation;

import com.soa.hotel.erreur.ServiceIndisponibleException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.concurrent.ThreadLocalRandom;

@Component
public class SimulationInterceptor implements HandlerInterceptor {

    private static final String MESSAGE_INDISPONIBLE = "Service temporairement indisponible";

    private final EtatSimulation etat;

    public SimulationInterceptor(EtatSimulation etat) {
        this.etat = etat;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (etat.isIndisponible()) {
            throw new ServiceIndisponibleException(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE_INDISPONIBLE);
        }
        if (etat.isPannesAleatoires()
                && ThreadLocalRandom.current().nextInt(100) < etat.getTauxErreur()) {
            throw new ServiceIndisponibleException(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE_INDISPONIBLE);
        }
        if (etat.isLenteur()) {
            try {
                Thread.sleep(etat.getLenteurMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return true;
    }
}
