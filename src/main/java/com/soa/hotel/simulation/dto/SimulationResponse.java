package com.soa.hotel.simulation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "État courant des trois interrupteurs de simulation (mémoire, perdu au redémarrage)")
public record SimulationResponse(
        boolean pannesAleatoires,
        boolean lenteur,
        boolean indisponible
) {
}
