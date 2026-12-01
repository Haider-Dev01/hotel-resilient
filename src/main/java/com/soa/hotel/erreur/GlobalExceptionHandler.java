package com.soa.hotel.erreur;

import com.soa.hotel.journal.JournalService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final JournalService journalService;

    public GlobalExceptionHandler(JournalService journalService) {
        this.journalService = journalService;
    }

    @ExceptionHandler(RessourceIntrouvableException.class)
    public ResponseEntity<ErreurResponse> ressourceIntrouvable(
            RessourceIntrouvableException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.NOT_FOUND, "Ressource introuvable", request);
    }

    @ExceptionHandler(ConflitMetierException.class)
    public ResponseEntity<ErreurResponse> conflitMetier(
            ConflitMetierException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErreurResponse> verrouOptimiste(
            ObjectOptimisticLockingFailureException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.CONFLICT, "Donnée modifiée entre-temps, réessayez", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErreurResponse> donneesInvalides(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        String champs = ex.getBindingResult().getAllErrors().stream()
                .map(error -> {
                    if (error instanceof org.springframework.validation.FieldError fieldError) {
                        return fieldError.getField() + ": " + fieldError.getDefaultMessage();
                    }
                    return error.getDefaultMessage();
                })
                .collect(Collectors.joining("; "));
        String message = champs.isBlank() ? "Données invalides" : "Données invalides (" + champs + ")";
        return reponse(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErreurResponse> identifiantInvalide(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.BAD_REQUEST, "Identifiant invalide", request);
    }

    @ExceptionHandler(DonneesInvalidesException.class)
    public ResponseEntity<ErreurResponse> donneesMetierInvalides(
            DonneesInvalidesException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErreurResponse> corpsIllisible(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.BAD_REQUEST, "Corps de requête illisible", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErreurResponse> methodeNonAutorisee(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.METHOD_NOT_ALLOWED, "Méthode non autorisée", request);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErreurResponse> formatReponseNonSupporté(
            HttpMediaTypeNotAcceptableException ex,
            HttpServletRequest request
    ) {
        ResponseEntity<ErreurResponse> entity = reponse(HttpStatus.NOT_ACCEPTABLE, "Format de réponse non supporté", request);
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(entity.getBody());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErreurResponse> formatRequeteNonSupporté(
            HttpMediaTypeNotSupportedException ex,
            HttpServletRequest request
    ) {
        return reponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Format de requête non supporté", request);
    }

    @ExceptionHandler(ServiceIndisponibleException.class)
    public ResponseEntity<ErreurResponse> serviceIndisponible(
            ServiceIndisponibleException ex,
            HttpServletRequest request
    ) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.SERVICE_UNAVAILABLE;
        String message = ex.getMessage() != null ? ex.getMessage() : "Service temporairement indisponible";
        return reponse(status, message, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErreurResponse> erreurInterne(Exception ex, HttpServletRequest request) {
        log.error("Erreur interne", ex);
        return reponse(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne", request);
    }

    private ResponseEntity<ErreurResponse> reponse(HttpStatus status, String message, HttpServletRequest request) {
        String journal = request.getMethod() + " " + request.getRequestURI() + " — " + message;
        journalService.enregistrer(status.value(), journal);
        ErreurResponse body = new ErreurResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );
        return ResponseEntity.status(status).body(body);
    }
}
