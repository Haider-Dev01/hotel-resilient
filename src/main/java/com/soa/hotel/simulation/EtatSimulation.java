package com.soa.hotel.simulation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class EtatSimulation {

    private final AtomicBoolean pannesAleatoires = new AtomicBoolean(false);
    private final AtomicBoolean lenteur = new AtomicBoolean(false);
    private final AtomicBoolean indisponible = new AtomicBoolean(false);

    private final int tauxErreur;
    private final int lenteurMs;

    public EtatSimulation(
            @Value("${simulation.taux-erreur}") int tauxErreur,
            @Value("${simulation.lenteur-ms}") int lenteurMs
    ) {
        this.tauxErreur = tauxErreur;
        this.lenteurMs = lenteurMs;
    }

    public boolean isPannesAleatoires() {
        return pannesAleatoires.get();
    }

    public boolean isLenteur() {
        return lenteur.get();
    }

    public boolean isIndisponible() {
        return indisponible.get();
    }

    public int getTauxErreur() {
        return tauxErreur;
    }

    public int getLenteurMs() {
        return lenteurMs;
    }

    public void appliquer(boolean pannesAleatoires, boolean lenteur, boolean indisponible) {
        this.pannesAleatoires.set(pannesAleatoires);
        this.lenteur.set(lenteur);
        this.indisponible.set(indisponible);
    }

    public void reinitialiser() {
        appliquer(false, false, false);
    }
}
