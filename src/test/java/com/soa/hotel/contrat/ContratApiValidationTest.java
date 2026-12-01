package com.soa.hotel.contrat;

import com.soa.hotel.chambre.TypeChambre;
import com.soa.hotel.chambre.dto.ChambreRequest;
import com.soa.hotel.reservation.dto.ReservationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.xpath;

@SpringBootTest
@AutoConfigureMockMvc
class ContratApiValidationTest {

    private static Validator validator;

    @Autowired
    private MockMvc mvc;

    @BeforeAll
    static void initValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    void reservationRequestRefuseDepartAvantArrivee() {
        LocalDate arrivee = LocalDate.now().plusDays(5);
        LocalDate depart = LocalDate.now().plusDays(2);
        ReservationRequest request = new ReservationRequest(
                UUID.randomUUID(),
                "Dupont",
                1,
                arrivee,
                depart
        );

        Set<ConstraintViolation<ReservationRequest>> violations = validator.validate(request);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> "Dates invalides".equals(v.getMessage())));
    }

    @Test
    void chambreRequestRefusePrixNuitZero() {
        ChambreRequest request = new ChambreRequest(
                "101",
                TypeChambre.SIMPLE,
                BigDecimal.ZERO,
                5
        );

        Set<ConstraintViolation<ChambreRequest>> violations = validator.validate(request);

        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> "prixNuit".equals(v.getPropertyPath().toString())));
    }

    @Test
    void allerRetourJsonEtXmlSurChambres() throws Exception {
        List<String> creees = new ArrayList<>();
        try {
            // 1. JSON -> JSON
            String num1 = numeroUnique();
            MvcResult r1 = mvc.perform(post("/api/chambres")
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON)
                            .content(chambreJson(num1)))
                    .andExpect(status().isCreated())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.numeroChambre").value(num1))
                    .andReturn();
            creees.add(extraireIdJson(r1.getResponse().getContentAsString()));

            mvc.perform(get("/api/chambres")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.content").isArray())
                    .andExpect(jsonPath("$.page").value(0));

            // 2. XML -> JSON
            String num2 = numeroUnique();
            MvcResult r2 = mvc.perform(post("/api/chambres")
                            .contentType(MediaType.APPLICATION_XML)
                            .accept(MediaType.APPLICATION_JSON)
                            .content(chambreXml(num2)))
                    .andExpect(status().isCreated())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.numeroChambre").value(num2))
                    .andReturn();
            creees.add(extraireIdJson(r2.getResponse().getContentAsString()));

            mvc.perform(get("/api/chambres")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.content").isArray());

            // 3. JSON -> XML
            String num3 = numeroUnique();
            MvcResult r3 = mvc.perform(post("/api/chambres")
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_XML)
                            .content(chambreJson(num3)))
                    .andExpect(status().isCreated())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                    .andExpect(xpath("/chambre/numeroChambre").string(num3))
                    .andReturn();
            Document docPost3 = parserXml(r3.getResponse().getContentAsString());
            assertEquals("chambre", docPost3.getDocumentElement().getTagName());
            creees.add(extraireTexteTag(docPost3, "id"));

            MvcResult g3 = mvc.perform(get("/api/chambres")
                            .accept(MediaType.APPLICATION_XML))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                    .andExpect(xpath("/page/page").number(0.0))
                    .andReturn();
            verifierPageXmlBienFormeeEtEnveloppee(g3.getResponse().getContentAsString());

            // 4. XML -> XML
            String num4 = numeroUnique();
            MvcResult r4 = mvc.perform(post("/api/chambres")
                            .contentType(MediaType.APPLICATION_XML)
                            .accept(MediaType.APPLICATION_XML)
                            .content(chambreXml(num4)))
                    .andExpect(status().isCreated())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                    .andExpect(xpath("/chambre/numeroChambre").string(num4))
                    .andReturn();
            Document docPost4 = parserXml(r4.getResponse().getContentAsString());
            assertEquals("chambre", docPost4.getDocumentElement().getTagName());
            creees.add(extraireTexteTag(docPost4, "id"));

            MvcResult g4 = mvc.perform(get("/api/chambres")
                            .accept(MediaType.APPLICATION_XML))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                    .andExpect(xpath("/page/page").number(0.0))
                    .andReturn();
            verifierPageXmlBienFormeeEtEnveloppee(g4.getResponse().getContentAsString());
        } finally {
            for (String id : creees) {
                mvc.perform(delete("/api/chambres/{id}", id)).andExpect(status().isNoContent());
            }
        }
    }

    @Test
    void tailleDePageEstBorneeACent() throws Exception {
        mvc.perform(get("/api/chambres")
                        .param("size", "1000000")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void nomClientDeDixMilleCaracteresRenvoie400AuFormatCommun() throws Exception {
        String chambresJson = mvc.perform(get("/api/chambres").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String chambreId = extraireIdJson(chambresJson);

        String nomTropLong = "A".repeat(10_000);
        String body = """
                {"chambreId":"%s","nomClient":"%s","quantite":1,"dateArrivee":"%s","dateDepart":"%s"}
                """.formatted(chambreId, nomTropLong, LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));

        mvc.perform(post("/api/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(containsString("nomClient")))
                .andExpect(jsonPath("$.path").value("/api/reservations"));
    }

    private static String numeroUnique() {
        return "X" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String chambreJson(String numero) {
        return """
                {"numeroChambre":"%s","typeChambre":"SIMPLE","prixNuit":85.00,"quantite":2}
                """.formatted(numero);
    }

    private static String chambreXml(String numero) {
        return """
                <chambre>
                    <numeroChambre>%s</numeroChambre>
                    <typeChambre>SIMPLE</typeChambre>
                    <prixNuit>85.00</prixNuit>
                    <quantite>2</quantite>
                </chambre>
                """.formatted(numero);
    }

    private static String extraireIdJson(String json) {
        return json.replaceFirst(".*?\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }

    private static Document parserXml(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private static String extraireTexteTag(Document doc, String tag) {
        NodeList nodes = doc.getElementsByTagName(tag);
        assertTrue(nodes.getLength() > 0, "Balise absente : " + tag);
        return nodes.item(0).getTextContent();
    }

    private static void verifierPageXmlBienFormeeEtEnveloppee(String xml) throws Exception {
        Document doc = parserXml(xml);
        Element root = doc.getDocumentElement();
        assertEquals("page", root.getTagName());

        List<Element> enfantsDirectsContent = new ArrayList<>();
        NodeList enfants = root.getChildNodes();
        for (int i = 0; i < enfants.getLength(); i++) {
            Node n = enfants.item(i);
            if (n instanceof Element e && "content".equals(e.getTagName())) {
                enfantsDirectsContent.add(e);
            }
        }
        assertEquals(1, enfantsDirectsContent.size(),
                "La liste content doit être enveloppée dans un unique élément <content> sous <page>");

        Element wrapper = enfantsDirectsContent.get(0);
        int nbItems = 0;
        NodeList items = wrapper.getChildNodes();
        for (int i = 0; i < items.getLength(); i++) {
            if (items.item(i) instanceof Element item) {
                nbItems++;
                assertNotNull(item.getElementsByTagName("numeroChambre").item(0));
            }
        }
        assertTrue(nbItems >= 1, "Le wrapper <content> doit contenir au moins une chambre");
    }
}
