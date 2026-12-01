package com.soa.hotel.chambre;

import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.chambre.dto.ChambreResponse;
import com.soa.hotel.commun.dto.PageResponse;
import com.soa.hotel.reservation.StatutReservation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChambreApiTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void crudFiltrePaginationEtSuppressionProtegee() {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        ChambreResponse simple = creer("T" + suffixe + "S", TypeChambre.SIMPLE, "70.00", 2);
        ChambreResponse suite = creer("T" + suffixe + "U", TypeChambre.SUITE, "300.00", 1);
        ChambreResponse autreSimple = creer("T" + suffixe + "V", TypeChambre.SIMPLE, "90.00", 4);

        ResponseEntity<ChambreResponse> get = rest.getForEntity("/api/chambres/{id}", ChambreResponse.class, simple.id());
        assertEquals(HttpStatus.OK, get.getStatusCode());
        assertEquals("T" + suffixe + "S", get.getBody().numeroChambre());

        ChambreRequest update = new ChambreRequest("T" + suffixe + "S", TypeChambre.SIMPLE, new BigDecimal("75.00"), 3);
        ResponseEntity<ChambreResponse> put = rest.exchange(
                "/api/chambres/{id}",
                HttpMethod.PUT,
                new HttpEntity<>(update),
                ChambreResponse.class,
                simple.id()
        );
        assertEquals(HttpStatus.OK, put.getStatusCode());
        assertEquals(0, new BigDecimal("75.00").compareTo(put.getBody().prixNuit()));
        assertEquals(3, put.getBody().quantite());

        ResponseEntity<PageResponse<ChambreResponse>> page = rest.exchange(
                "/api/chambres?typeChambre=SIMPLE&page=0&size=1",
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<>() {
                }
        );
        assertEquals(HttpStatus.OK, page.getStatusCode());
        assertNotNull(page.getBody());
        assertEquals(1, page.getBody().size());
        assertEquals(0, page.getBody().page());
        assertTrue(page.getBody().totalElements() >= 2);
        assertTrue(page.getBody().totalPages() >= 2);
        page.getBody().content().forEach(c -> assertEquals(TypeChambre.SIMPLE, c.typeChambre()));

        ResponseEntity<Void> deleteLibre = rest.exchange(
                "/api/chambres/{id}",
                HttpMethod.DELETE,
                null,
                Void.class,
                autreSimple.id()
        );
        assertEquals(HttpStatus.NO_CONTENT, deleteLibre.getStatusCode());

        jdbc.update(
                """
                INSERT INTO reservations_hotel (chambre_id, nom_client, quantite, date_arrivee, date_depart, statut)
                VALUES (?, ?, 1, ?, ?, ?)
                """,
                suite.id(),
                "Client test phase 3",
                LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(3),
                StatutReservation.EN_ATTENTE.name()
        );

        ResponseEntity<String> deleteReservee = rest.exchange(
                "/api/chambres/{id}",
                HttpMethod.DELETE,
                null,
                String.class,
                suite.id()
        );
        assertEquals(HttpStatus.CONFLICT, deleteReservee.getStatusCode());
        assertNotNull(deleteReservee.getBody());
        assertTrue(deleteReservee.getBody().contains("Chambre encore réservée"));
        assertTrue(!deleteReservee.getBody().contains("ERROR:"));

        rest.delete("/api/chambres/{id}", simple.id());
    }

    private ChambreResponse creer(String numero, TypeChambre type, String prix, int quantite) {
        ChambreRequest request = new ChambreRequest(numero, type, new BigDecimal(prix), quantite);
        ResponseEntity<ChambreResponse> response = rest.postForEntity("/api/chambres", request, ChambreResponse.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getHeaders().getLocation());
        assertTrue(response.getHeaders().getLocation().toString().contains("/api/chambres/" + response.getBody().id()));
        return response.getBody();
    }
}
