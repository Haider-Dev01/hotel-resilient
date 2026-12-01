package com.soa.hotel.chambre;

import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.chambre.dto.ChambreResponse;
import com.soa.hotel.commun.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/chambres")
@Tag(name = "Chambres", description = "CRUD des chambres, filtres et pagination")
public class ChambreController {

    private final ChambreService chambreService;

    public ChambreController(ChambreService chambreService) {
        this.chambreService = chambreService;
    }

    @PostMapping
    @Operation(summary = "Créer une chambre")
    @ApiResponse(responseCode = "201", description = "Chambre créée, en-tête Location renseigné")
    public ResponseEntity<ChambreResponse> creer(@Valid @RequestBody ChambreRequest request) {
        Chambre created = chambreService.creer(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{chambreId}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(created));
    }

    @GetMapping
    @Operation(summary = "Lister les chambres (filtres optionnels, paginé)")
    @ApiResponse(responseCode = "200", description = "Page de chambres")
    public PageResponse<ChambreResponse> lister(
            @RequestParam(required = false) TypeChambre typeChambre,
            @RequestParam(required = false) BigDecimal prixMax,
            Pageable pageable
    ) {
        Page<Chambre> page = chambreService.lister(typeChambre, prixMax, pageable);
        return new PageResponse<>(
                page.getContent().stream().map(ChambreController::toResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @GetMapping("/{chambreId}")
    @Operation(summary = "Consulter une chambre")
    @ApiResponse(responseCode = "200", description = "Chambre trouvée")
    @ApiResponse(responseCode = "404", description = "Aucune chambre avec cet identifiant")
    public ChambreResponse consulter(@PathVariable UUID chambreId) {
        return toResponse(chambreService.consulter(chambreId));
    }

    @PutMapping("/{chambreId}")
    @Operation(summary = "Modifier une chambre")
    @ApiResponse(responseCode = "200", description = "Chambre mise à jour")
    @ApiResponse(responseCode = "404", description = "Aucune chambre avec cet identifiant")
    public ChambreResponse modifier(
            @PathVariable UUID chambreId,
            @Valid @RequestBody ChambreRequest request
    ) {
        return toResponse(chambreService.modifier(chambreId, request));
    }

    @DeleteMapping("/{chambreId}")
    @Operation(summary = "Supprimer une chambre")
    @ApiResponse(responseCode = "204", description = "Chambre supprimée")
    @ApiResponse(responseCode = "404", description = "Aucune chambre avec cet identifiant")
    @ApiResponse(responseCode = "409", description = "Chambre encore réservée")
    public ResponseEntity<Void> supprimer(@PathVariable UUID chambreId) {
        chambreService.supprimer(chambreId);
        return ResponseEntity.noContent().build();
    }

    static ChambreResponse toResponse(Chambre chambre) {
        return new ChambreResponse(
                chambre.getId(),
                chambre.getNumeroChambre(),
                chambre.getTypeChambre(),
                chambre.getPrixNuit(),
                chambre.getQuantite()
        );
    }
}
