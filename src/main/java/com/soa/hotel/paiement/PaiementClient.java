package com.soa.hotel.paiement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soa.hotel.paiement.dto.PaiementListeResponse;
import com.soa.hotel.paiement.dto.PaiementRequest;
import com.soa.hotel.paiement.dto.PaiementResponse;
import com.soa.hotel.paiement.dto.ResultatPaiement;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.UUID;

@Component
public class PaiementClient {

    private final RestTemplate paiementRestTemplate;
    private final String baseUrl;
    private final ObjectMapper objectMapper;

    public PaiementClient(
            RestTemplate paiementRestTemplate,
            @Value("${paiement.base-url}") String baseUrl,
            ObjectMapper objectMapper
    ) {
        this.paiementRestTemplate = paiementRestTemplate;
        this.baseUrl = baseUrl;
        this.objectMapper = objectMapper;
    }

    @Retry(name = "paiement", fallbackMethod = "fallbackPaiement")
    @CircuitBreaker(name = "paiement")
    public ResultatPaiement payer(UUID reservationId, BigDecimal montant) {
        return client().post()
                .uri("/api/paiements")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new PaiementRequest(reservationId, montant))
                .exchange((request, response) -> traduirePaiement(response));
    }

    @Retry(name = "paiement", fallbackMethod = "fallbackRecherche")
    @CircuitBreaker(name = "paiement")
    public ResultatPaiement rechercherPaiementAccepte(UUID reservationId) {
        return client().get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/paiements")
                        .queryParam("reservationId", reservationId)
                        .queryParam("statut", "ACCEPTE")
                        .build())
                .exchange((request, response) -> traduireRecherche(response));
    }

    @Retry(name = "paiement", fallbackMethod = "fallbackRemboursement")
    @CircuitBreaker(name = "paiement")
    public ResultatPaiement rembourser(UUID paiementId) {
        return client().patch()
                .uri("/api/paiements/{id}/remboursement", paiementId)
                .exchange((request, response) -> traduireRemboursement(response, paiementId));
    }

    private ResultatPaiement traduirePaiement(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response)
            throws IOException {
        HttpStatusCode status = response.getStatusCode();
        if (status.is5xxServerError()) {
            throw HttpServerErrorException.create(status, "Payment service error", response.getHeaders(), new byte[0], null);
        }
        if (status.value() == 409) {
            return new ResultatPaiement.DejaPaye();
        }
        if (status.value() == 400) {
            return new ResultatPaiement.Invalide(lireMessage(response));
        }
        if (status.value() == 201 || status.is2xxSuccessful()) {
            PaiementResponse body = objectMapper.readValue(response.getBody(), PaiementResponse.class);
            if (body != null && "ACCEPTE".equalsIgnoreCase(body.statut())) {
                return new ResultatPaiement.Accepte(body.id());
            }
            return new ResultatPaiement.Refuse("Paiement refusé, réservation non confirmée");
        }
        return new ResultatPaiement.Invalide("Réponse inattendue du paiement");
    }

    private ResultatPaiement traduireRecherche(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response)
            throws IOException {
        if (response.getStatusCode().is5xxServerError()) {
            throw HttpServerErrorException.create(
                    response.getStatusCode(), "Payment service error", response.getHeaders(), new byte[0], null);
        }
        if (!response.getStatusCode().is2xxSuccessful()) {
            return new ResultatPaiement.Refuse("aucun paiement accepté trouvé");
        }
        PaiementListeResponse page = objectMapper.readValue(response.getBody(), PaiementListeResponse.class);
        if (page == null || page.content() == null || page.content().isEmpty()) {
            return new ResultatPaiement.Refuse("aucun paiement accepté trouvé");
        }
        return new ResultatPaiement.Accepte(page.content().get(0).id());
    }

    private ResultatPaiement traduireRemboursement(
            RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response,
            UUID paiementId
    ) throws IOException {
        if (response.getStatusCode().is5xxServerError()) {
            throw HttpServerErrorException.create(
                    response.getStatusCode(), "Payment service error", response.getHeaders(), new byte[0], null);
        }
        if (response.getStatusCode().is2xxSuccessful()) {
            return new ResultatPaiement.Accepte(paiementId);
        }
        return new ResultatPaiement.Indisponible(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Remboursement impossible, traitement manuel requis"
        );
    }

    private String lireMessage(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) {
        try {
            JsonNode node = objectMapper.readTree(response.getBody());
            if (node.hasNonNull("message")) {
                return node.get("message").asText();
            }
        } catch (Exception ignored) {
            // corps non JSON : message générique
        }
        return "Données invalides";
    }

    ResultatPaiement fallbackPaiement(UUID reservationId, BigDecimal montant, Throwable t) {
        return indisponible(t);
    }

    ResultatPaiement fallbackRecherche(UUID reservationId, Throwable t) {
        return indisponible(t);
    }

    ResultatPaiement fallbackRemboursement(UUID paiementId, Throwable t) {
        return indisponible(t);
    }

    private ResultatPaiement indisponible(Throwable t) {
        if (estTimeout(t)) {
            return new ResultatPaiement.Indisponible(HttpStatus.GATEWAY_TIMEOUT, "Délai dépassé");
        }
        return new ResultatPaiement.Indisponible(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Service temporairement indisponible"
        );
    }

    private boolean estTimeout(Throwable t) {
        Throwable current = t;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            if (current instanceof ResourceAccessException rae && rae.getCause() instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private RestClient client() {
        return RestClient.builder()
                .requestFactory(paiementRestTemplate.getRequestFactory())
                .baseUrl(baseUrl)
                .build();
    }
}
