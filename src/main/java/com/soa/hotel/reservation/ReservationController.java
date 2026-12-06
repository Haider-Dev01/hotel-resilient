package com.soa.hotel.reservation;

import com.soa.hotel.commun.dto.PageResponse;
import com.soa.hotel.reservation.dto.ReservationRequest;
import com.soa.hotel.reservation.dto.ReservationResponse;
import com.soa.hotel.reservation.dto.ReservationUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/reservations")
@Tag(name = "Réservations", description = "CRUD, confirmation avec paiement, annulation avec remboursement et machine à états")
public class ReservationController {

    private final ReservationService reservationService;
    private final ConfirmationService confirmationService;

    public ReservationController(ReservationService reservationService, ConfirmationService confirmationService) {
        this.reservationService = reservationService;
        this.confirmationService = confirmationService;
    }

    @PostMapping
    @Operation(summary = "Créer une réservation")
    @ApiResponse(responseCode = "201", description = "Réservation créée, Location renseigné")
    @ApiResponse(responseCode = "409", description = "Stock insuffisant ou conflit de version")
    public ResponseEntity<ReservationResponse> reserver(@Valid @RequestBody ReservationRequest request) {
        ReservationResponse created = reservationService.reserver(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{reservationId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lister les réservations (filtres optionnels, paginé)")
    @ApiResponse(responseCode = "200", description = "Page de réservations")
    public PageResponse<ReservationResponse> lister(
            @RequestParam(required = false) StatutReservation statut,
            @RequestParam(required = false) String nomClient,
            @RequestParam(required = false) UUID chambreId,
            Pageable pageable
    ) {
        Page<ReservationResponse> page = reservationService.lister(statut, nomClient, chambreId, pageable);
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @GetMapping("/{reservationId}")
    @Operation(summary = "Consulter une réservation")
    @ApiResponse(responseCode = "200", description = "Réservation trouvée")
    @ApiResponse(responseCode = "404", description = "Aucune réservation avec cet identifiant")
    public ReservationResponse consulter(@PathVariable UUID reservationId) {
        return reservationService.consulter(reservationId);
    }

    @PutMapping("/{reservationId}")
    @Operation(summary = "Modifier une réservation EN_ATTENTE")
    @ApiResponse(responseCode = "200", description = "Réservation mise à jour")
    @ApiResponse(responseCode = "409", description = "Statut non modifiable ou stock insuffisant")
    public ReservationResponse modifier(
            @PathVariable UUID reservationId,
            @Valid @RequestBody ReservationUpdateRequest request
    ) {
        return reservationService.modifier(reservationId, request);
    }

    @PatchMapping("/{reservationId}/confirmation")
    @Operation(summary = "Confirmer une réservation via le Payment Service")
    @ApiResponse(responseCode = "200", description = "Réservation CONFIRMEE")
    @ApiResponse(responseCode = "409", description = "Statut incompatible ou paiement refusé")
    public ReservationResponse confirmer(@PathVariable UUID reservationId) {
        return confirmationService.confirmer(reservationId);
    }

    @PatchMapping("/{reservationId}/annulation")
    @Operation(summary = "Annuler une réservation (idempotent, remboursement si payée)")
    @ApiResponse(responseCode = "200", description = "Réservation ANNULEE")
    public ReservationResponse annuler(@PathVariable UUID reservationId) {
        return confirmationService.annulerAvecRemboursement(reservationId);
    }

    @DeleteMapping("/{reservationId}")
    @Operation(summary = "Supprimer une réservation ANNULEE")
    @ApiResponse(responseCode = "204", description = "Réservation supprimée")
    @ApiResponse(responseCode = "409", description = "La réservation n'est pas ANNULEE")
    public ResponseEntity<Void> supprimer(@PathVariable UUID reservationId) {
        reservationService.supprimer(reservationId);
        return ResponseEntity.noContent().build();
    }
}
