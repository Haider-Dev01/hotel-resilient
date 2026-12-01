package com.soa.hotel.simulation;

import com.soa.hotel.simulation.dto.SimulationRequest;
import com.soa.hotel.simulation.dto.SimulationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/simulation")
@Tag(name = "Simulation", description = "Interrupteurs de pannes simulées (exclu des pannes elles-mêmes)")
public class SimulationController {

    private final EtatSimulation etat;

    public SimulationController(EtatSimulation etat) {
        this.etat = etat;
    }

    @GetMapping
    @Operation(summary = "Consulter l'état des trois interrupteurs")
    @ApiResponse(responseCode = "200", description = "État courant (mémoire)")
    public SimulationResponse consulter() {
        return toResponse();
    }

    @PutMapping
    @Operation(summary = "Remplacer l'état des trois interrupteurs")
    @ApiResponse(responseCode = "200", description = "Nouvel état appliqué")
    public SimulationResponse appliquer(@Valid @RequestBody SimulationRequest request) {
        etat.appliquer(request.pannesAleatoires(), request.lenteur(), request.indisponible());
        return toResponse();
    }

    private SimulationResponse toResponse() {
        return new SimulationResponse(
                etat.isPannesAleatoires(),
                etat.isLenteur(),
                etat.isIndisponible()
        );
    }
}
