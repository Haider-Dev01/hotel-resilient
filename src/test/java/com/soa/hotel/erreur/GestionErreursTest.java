package com.soa.hotel.erreur;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(GestionErreursTest.SondesErreur.class)
class GestionErreursTest {

    @Autowired
    private MockMvc mvc;

    @RestController
    @RequestMapping("/api/__test")
    static class SondesErreur {

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret-technique");
        }

        @GetMapping("/indispo")
        void indispo() {
            throw new ServiceIndisponibleException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Service temporairement indisponible"
            );
        }

        @GetMapping("/timeout")
        void timeout() {
            throw new ServiceIndisponibleException(HttpStatus.GATEWAY_TIMEOUT, "Délai dépassé");
        }
    }

    @Test
    void onzeErreursAuBonFormatPuisJournal() throws Exception {
        mvc.perform(delete("/api/admin/erreurs")).andExpect(status().isNoContent());

        mvc.perform(get("/api/chambres/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Identifiant invalide"))
                .andExpect(jsonPath("$.path").value("/api/chambres/abc"))
                .andExpect(jsonPath("$.timestamp").exists());

        mvc.perform(post("/api/chambres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Corps de requête illisible"));

        mvc.perform(delete("/api/chambres"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.message").value("Méthode non autorisée"));

        mvc.perform(get("/api/chambres").accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.message").value("Format de réponse non supporté"));

        mvc.perform(post("/api/chambres")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("pas du json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.message").value("Format de requête non supporté"));

        mvc.perform(post("/api/chambres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"typeChambre":"SIMPLE","prixNuit":80,"quantite":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("Données invalides")))
                .andExpect(jsonPath("$.message").value(containsString("numeroChambre")));

        mvc.perform(get("/api/chambres/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Ressource introuvable"));

        String numero = "E" + UUID.randomUUID().toString().substring(0, 8);
        String created = mvc.perform(post("/api/chambres")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroChambre":"%s","typeChambre":"SIMPLE","prixNuit":80,"quantite":0}
                                """.formatted(numero)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String chambreId = created.replaceAll(".*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        mvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"chambreId":"%s","nomClient":"Test","quantite":1,"dateArrivee":"%s","dateDepart":"%s"}
                                """.formatted(chambreId, LocalDate.now().plusDays(1), LocalDate.now().plusDays(2))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Chambres insuffisantes"));

        mvc.perform(get("/api/__test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("Erreur interne"))
                .andExpect(jsonPath("$.message").value(not(containsString("secret-technique"))));

        mvc.perform(get("/api/__test/indispo"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.message").value("Service temporairement indisponible"));

        mvc.perform(get("/api/__test/timeout"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.status").value(504))
                .andExpect(jsonPath("$.message").value("Délai dépassé"));

        mvc.perform(get("/api/admin/erreurs").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.content[0].codeHttp").exists())
                .andExpect(jsonPath("$.content[0].message").exists());

        mvc.perform(delete("/api/admin/erreurs")).andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/erreurs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
