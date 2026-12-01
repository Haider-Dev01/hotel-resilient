package com.soa.hotel.reservation;

import com.soa.hotel.chambre.TypeChambre;
import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.chambre.dto.ChambreResponse;
import com.soa.hotel.erreur.ErreurResponse;
import com.soa.hotel.paiement.PaiementClient;
import com.soa.hotel.paiement.dto.ResultatPaiement;
import com.soa.hotel.reservation.dto.ReservationRequest;
import com.soa.hotel.reservation.dto.ReservationResponse;
import com.soa.hotel.reservation.dto.ReservationUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservationMachineEtatsTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private com.soa.hotel.chambre.ChambreRepository chambreRepository;

    @MockitoBean
    private PaiementClient paiementClient;

    private UUID chambreId;

    @BeforeEach
    void chambreDeTest() {
        when(paiementClient.payer(any(), any())).thenReturn(new ResultatPaiement.Accepte(UUID.randomUUID()));
        when(paiementClient.rembourser(any())).thenReturn(new ResultatPaiement.Accepte(UUID.randomUUID()));
        when(paiementClient.rechercherPaiementAccepte(any())).thenReturn(new ResultatPaiement.Accepte(UUID.randomUUID()));
        ChambreRequest chambre = new ChambreRequest(
                "M" + UUID.randomUUID().toString().substring(0, 8),
                TypeChambre.DOUBLE,
                new BigDecimal("120.00"),
                5
        );
        ResponseEntity<ChambreResponse> created = rest.postForEntity("/api/chambres", chambre, ChambreResponse.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        chambreId = created.getBody().id();
    }

    @Test
    void transitionsSpecEtSeptUri() {
        ReservationRequest create = new ReservationRequest(
                chambreId, "Alice", 1,
                LocalDate.now().plusDays(2),
                LocalDate.now().plusDays(5)
        );
        ResponseEntity<ReservationResponse> post = rest.postForEntity("/api/reservations", create, ReservationResponse.class);
        assertEquals(HttpStatus.CREATED, post.getStatusCode());
        assertNotNull(post.getHeaders().getLocation());
        UUID id = post.getBody().id();
        assertEquals(StatutReservation.EN_ATTENTE, post.getBody().statut());

        ResponseEntity<ReservationResponse> get = rest.getForEntity("/api/reservations/{id}", ReservationResponse.class, id);
        assertEquals(HttpStatus.OK, get.getStatusCode());

        ResponseEntity<String> liste = rest.getForEntity(
                "/api/reservations?statut=EN_ATTENTE&nomClient=Alice&chambreId={cid}&page=0&size=10",
                String.class,
                chambreId
        );
        assertEquals(HttpStatus.OK, liste.getStatusCode());
        assertTrue(liste.getBody().contains("Alice"));

        ReservationUpdateRequest update = new ReservationUpdateRequest(
                2,
                LocalDate.now().plusDays(2),
                LocalDate.now().plusDays(6)
        );
        ResponseEntity<ReservationResponse> put = rest.exchange(
                "/api/reservations/{id}",
                HttpMethod.PUT,
                new HttpEntity<>(update),
                ReservationResponse.class,
                id
        );
        assertEquals(HttpStatus.OK, put.getStatusCode());
        assertEquals(2, put.getBody().quantite());

        ResponseEntity<ReservationResponse> confirmee = rest.exchange(
                "/api/reservations/{id}/confirmation",
                HttpMethod.PATCH,
                null,
                ReservationResponse.class,
                id
        );
        assertEquals(HttpStatus.OK, confirmee.getStatusCode());
        assertEquals(StatutReservation.CONFIRMEE, confirmee.getBody().statut());

        ResponseEntity<ErreurResponse> reconfirme = rest.exchange(
                "/api/reservations/{id}/confirmation",
                HttpMethod.PATCH,
                null,
                ErreurResponse.class,
                id
        );
        assertEquals(HttpStatus.CONFLICT, reconfirme.getStatusCode());
        assertEquals("Opération impossible dans ce statut", reconfirme.getBody().message());

        ResponseEntity<ReservationResponse> annulee = rest.exchange(
                "/api/reservations/{id}/annulation",
                HttpMethod.PATCH,
                null,
                ReservationResponse.class,
                id
        );
        assertEquals(HttpStatus.OK, annulee.getStatusCode());
        assertEquals(StatutReservation.ANNULEE, annulee.getBody().statut());

        int stockApresPremiereAnnulation = chambreRepository.findById(chambreId).orElseThrow().getQuantite();
        ResponseEntity<ReservationResponse> reannule = rest.exchange(
                "/api/reservations/{id}/annulation",
                HttpMethod.PATCH,
                null,
                ReservationResponse.class,
                id
        );
        assertEquals(HttpStatus.OK, reannule.getStatusCode());
        assertEquals(StatutReservation.ANNULEE, reannule.getBody().statut());
        assertEquals(stockApresPremiereAnnulation, chambreRepository.findById(chambreId).orElseThrow().getQuantite());

        ResponseEntity<ErreurResponse> confirmerAnnulee = rest.exchange(
                "/api/reservations/{id}/confirmation",
                HttpMethod.PATCH,
                null,
                ErreurResponse.class,
                id
        );
        assertEquals(HttpStatus.CONFLICT, confirmerAnnulee.getStatusCode());

        ResponseEntity<Void> delete = rest.exchange(
                "/api/reservations/{id}",
                HttpMethod.DELETE,
                null,
                Void.class,
                id
        );
        assertEquals(HttpStatus.NO_CONTENT, delete.getStatusCode());
    }

    @Test
    void enAttenteVersAnnulee() {
        ReservationRequest create = new ReservationRequest(
                chambreId, "Bob", 1,
                LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(2)
        );
        UUID id = rest.postForEntity("/api/reservations", create, ReservationResponse.class).getBody().id();
        ResponseEntity<ReservationResponse> annulee = rest.exchange(
                "/api/reservations/{id}/annulation",
                HttpMethod.PATCH,
                null,
                ReservationResponse.class,
                id
        );
        assertEquals(HttpStatus.OK, annulee.getStatusCode());
        assertEquals(StatutReservation.ANNULEE, annulee.getBody().statut());
        assertEquals(5, chambreRepository.findById(chambreId).orElseThrow().getQuantite());
    }
}
