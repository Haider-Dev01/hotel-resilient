package com.soa.hotel.reservation;

import com.soa.hotel.journal.JournalRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConfirmationPaiementTest {

    private static final String PAIEMENTS = "http://localhost:8083/api/paiements";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RestTemplate paiementRestTemplate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private JournalRepository journalRepository;

    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        server = MockRestServiceServer.bindTo(paiementRestTemplate).ignoreExpectOrder(true).build();
        circuitBreakerRegistry.circuitBreaker("paiement").reset();
    }

    @AfterEach
    void tearDown() {
        server.verify();
    }

    @Test
    void accepteConfirmeLaReservation() throws Exception {
        UUID reservationId = creerReservation();
        UUID paiementId = UUID.randomUUID();
        server.expect(requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(paiementJson(paiementId, reservationId, "ACCEPTE")));

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.paiementId").value(paiementId.toString()));
    }

    @Test
    void refuse201LaisseEnAttenteEt409() throws Exception {
        UUID reservationId = creerReservation();
        server.expect(requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(paiementJson(UUID.randomUUID(), reservationId, "REFUSE")));

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Paiement refusé, réservation non confirmée"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/reservations/{id}", reservationId))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));
    }

    @Test
    void dejaPayeDeclencheLeRapprochement() throws Exception {
        UUID reservationId = creerReservation();
        UUID paiementId = UUID.randomUUID();
        server.expect(requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CONFLICT));
        server.expect(requestTo(
                        org.hamcrest.Matchers.containsString("statut=ACCEPTE")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"content\":[" + paiementJson(paiementId, reservationId, "ACCEPTE") + "]}",
                        MediaType.APPLICATION_JSON));

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.paiementId").value(paiementId.toString()));
    }

    @Test
    void connexionRefuseeTroisTentativesPuis503() throws Exception {
        UUID reservationId = creerReservation();
        server.expect(ExpectedCount.times(3), requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new ResourceAccessException("Connection refused", new ConnectException("Connection refused"));
                });

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Service temporairement indisponible"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/reservations/{id}", reservationId))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));
    }

    @Test
    void timeoutLectureDonne504() throws Exception {
        UUID reservationId = creerReservation();
        server.expect(ExpectedCount.times(3), requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.message").value("Délai dépassé"));
    }

    @Test
    void circuitOuvertRejetteSansAppelHttp() throws Exception {
        UUID reservationId = creerReservation();
        server.expect(ExpectedCount.between(5, 9), requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR));

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isServiceUnavailable());

        server.verify();
        server.reset();
        circuitBreakerRegistry.circuitBreaker("paiement").transitionToOpenState();

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isServiceUnavailable());
        server.verify();
        assertEquals(CircuitBreaker.State.OPEN, circuitBreakerRegistry.circuitBreaker("paiement").getState());
    }

    @Test
    void remboursementEchoueAnnuleQuandMemeEtJournalise() throws Exception {
        UUID reservationId = creerReservation();
        UUID paiementId = UUID.randomUUID();
        server.expect(requestTo(PAIEMENTS))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(paiementJson(paiementId, reservationId, "ACCEPTE")));
        server.expect(ExpectedCount.times(3), requestTo(PAIEMENTS + "/" + paiementId + "/remboursement"))
                .andExpect(method(HttpMethod.PATCH))
                .andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR));

        mvc.perform(patch("/api/reservations/{id}/confirmation", reservationId))
                .andExpect(status().isOk());

        long avant = journalRepository.count();

        mvc.perform(patch("/api/reservations/{id}/annulation", reservationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.avertissement").value(notNullValue()));

        assertEquals(avant + 1, journalRepository.count());
    }

    private UUID creerReservation() throws Exception {
        String numero = "P" + UUID.randomUUID().toString().substring(0, 8);
        String chambreJson = mvc.perform(post("/api/chambres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroChambre":"%s","typeChambre":"SIMPLE","prixNuit":80.00,"quantite":5}
                                """.formatted(numero)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String chambreId = extraireId(chambreJson);
        String reservationJson = mvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"chambreId":"%s","nomClient":"Payeur","quantite":1,"dateArrivee":"%s","dateDepart":"%s"}
                                """.formatted(chambreId, LocalDate.now().plusDays(1), LocalDate.now().plusDays(3))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(extraireId(reservationJson));
    }

    private static String extraireId(String json) {
        return json.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }

    private static String paiementJson(UUID paiementId, UUID reservationId, String statut) {
        return """
                {"id":"%s","reservationId":"%s","montant":160.00,"statut":"%s","datePaiement":"2026-12-01T10:00:00"}
                """.formatted(paiementId, reservationId, statut);
    }
}
