package com.soa.hotel.simulation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SimulationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EtatSimulation etat;

    @AfterEach
    void reinitialiserInterrupteurs() {
        etat.reinitialiser();
    }

    @Test
    void indisponibleRenvoie503AuFormatCommunSurLesChambres() throws Exception {
        etat.appliquer(false, false, true);

        mvc.perform(get("/api/chambres"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.error").value("Service Unavailable"))
                .andExpect(jsonPath("$.message").value("Service temporairement indisponible"))
                .andExpect(jsonPath("$.path").value("/api/chambres"));
    }

    @Test
    void indisponibleLaisseLaSimulationAccessiblePourSortirDeLaPanne() throws Exception {
        etat.appliquer(false, false, true);

        mvc.perform(get("/api/admin/simulation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pannesAleatoires").value(false))
                .andExpect(jsonPath("$.lenteur").value(false))
                .andExpect(jsonPath("$.indisponible").value(true));

        mvc.perform(put("/api/admin/simulation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pannesAleatoires":false,"lenteur":false,"indisponible":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indisponible").value(false));

        mvc.perform(get("/api/chambres")).andExpect(status().isOk());
    }

    @Test
    void indisponibleLaisseLeJournalAccessible() throws Exception {
        etat.appliquer(false, false, true);

        mvc.perform(get("/api/admin/erreurs")).andExpect(status().isOk());
    }

    @Test
    void lenteurRetardeLaReponseDePlusDeTroisSecondes() throws Exception {
        etat.appliquer(false, true, false);

        long debut = System.nanoTime();
        mvc.perform(get("/api/chambres")).andExpect(status().isOk());
        long dureeMs = (System.nanoTime() - debut) / 1_000_000L;

        assertTrue(dureeMs >= 3000, "durée observée = " + dureeMs + " ms");
    }

    @Test
    void pannesAleatoiresMelangentSuccesEt503() throws Exception {
        etat.appliquer(true, false, false);

        int succes = 0;
        int erreurs503 = 0;
        for (int i = 0; i < 20; i++) {
            MvcResult result = mvc.perform(get("/api/chambres")).andReturn();
            int status = result.getResponse().getStatus();
            if (status == 200) {
                succes++;
            } else if (status == 503) {
                erreurs503++;
            }
        }

        assertTrue(succes >= 1, "aucun succès sur 20 appels (503 = " + erreurs503 + ")");
        assertTrue(erreurs503 >= 1, "aucun 503 sur 20 appels (succès = " + succes + ")");
    }

    @Test
    void panneSimuleeEstJournalisee() throws Exception {
        mvc.perform(delete("/api/admin/erreurs")).andExpect(status().isNoContent());
        etat.appliquer(false, false, true);

        mvc.perform(get("/api/chambres")).andExpect(status().isServiceUnavailable());

        mvc.perform(get("/api/admin/erreurs").param("codeHttp", "503"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.content[0].codeHttp").value(503))
                .andExpect(jsonPath("$.content[0].message").value(containsString("GET /api/chambres")));
    }
}
