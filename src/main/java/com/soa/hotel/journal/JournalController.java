package com.soa.hotel.journal;

import com.soa.hotel.commun.dto.PageResponse;
import com.soa.hotel.journal.dto.JournalErreurResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/erreurs")
@Tag(name = "Journal", description = "Consultation et vidage du journal d'erreurs (exclu des pannes simulées en Phase 7)")
public class JournalController {

    private final JournalService journalService;

    public JournalController(JournalService journalService) {
        this.journalService = journalService;
    }

    @GetMapping
    @Operation(summary = "Lister le journal des erreurs")
    @ApiResponse(responseCode = "200", description = "Page d'entrées")
    public PageResponse<JournalErreurResponse> lister(
            @RequestParam(required = false) Integer codeHttp,
            Pageable pageable
    ) {
        Page<JournalErreur> page = journalService.lister(codeHttp, pageable);
        return new PageResponse<>(
                page.getContent().stream().map(JournalController::toResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @DeleteMapping
    @Operation(summary = "Vider le journal")
    @ApiResponse(responseCode = "204", description = "Journal vidé")
    public ResponseEntity<Void> vider() {
        journalService.vider();
        return ResponseEntity.noContent().build();
    }

    private static JournalErreurResponse toResponse(JournalErreur entree) {
        return new JournalErreurResponse(
                entree.getId(),
                entree.getDateErreur(),
                entree.getCodeHttp(),
                entree.getMessage()
        );
    }
}
