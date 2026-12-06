package com.induztek.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

/**
 * Caminos exitosos y filtros por empresa de operations-service
 * (los casos de error principales están en OperationsControllerTest).
 */
class OperationsControllerSuccessTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private VisitRepository visits;
    private ProtocolRepository protocols;
    private TestRepository tests;
    private ActaRepository actas;
    private OperationsController controller;

    private VisitEntity visitaA;
    private VisitEntity visitaB;
    private ProtocolEntity protocoloA;
    private ProtocolEntity protocoloB;
    private TestEntity pruebaA;
    private TestEntity pruebaB;
    private ActaEntity actaA;
    private ActaEntity actaB;

    private final Jwt admin = jwt("ADMIN", null);
    private final Jwt clienteA = jwt("CLIENT", "Cliente A");

    @BeforeEach
    void setUp() {
        visits = mock(VisitRepository.class);
        protocols = mock(ProtocolRepository.class);
        tests = mock(TestRepository.class);
        actas = mock(ActaRepository.class);
        controller = new OperationsController(visits, protocols, tests, actas, mock(CatalogClient.class), mapper);

        visitaA = new VisitEntity(visit("V-A", "Cliente A"));
        visitaB = new VisitEntity(visit("V-B", "Cliente B"));
        protocoloA = new ProtocolEntity(protocol("P-A", "V-A", "EQ-A"), mapper);
        protocoloB = new ProtocolEntity(protocol("P-B", "V-B", "EQ-B"), mapper);
        pruebaA = new TestEntity(test("T-A", "P-A", "EQ-A"), mapper);
        pruebaB = new TestEntity(test("T-B", "P-B", "EQ-B"), mapper);
        actaA = new ActaEntity(acta("A-A", "V-A", "Cliente A"));
        actaB = new ActaEntity(acta("A-B", "V-B", "Cliente B"));

        when(visits.findAll()).thenReturn(List.of(visitaA, visitaB));
        when(visits.findById("V-A")).thenReturn(Optional.of(visitaA));
        when(visits.findById("V-B")).thenReturn(Optional.of(visitaB));
        when(visits.findByClienteIgnoreCase("Cliente A")).thenReturn(List.of(visitaA));
        when(visits.save(any(VisitEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(protocols.findAll()).thenReturn(List.of(protocoloA, protocoloB));
        when(protocols.findById("P-A")).thenReturn(Optional.of(protocoloA));
        when(protocols.findById("P-B")).thenReturn(Optional.of(protocoloB));
        when(protocols.findByVisitaIdIn(List.of("V-A"))).thenReturn(List.of(protocoloA));
        when(protocols.save(any(ProtocolEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(tests.findAll()).thenReturn(List.of(pruebaA, pruebaB));
        when(tests.save(any(TestEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(actas.findAll()).thenReturn(List.of(actaA, actaB));
        when(actas.save(any(ActaEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static Jwt jwt(String role, String company) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "none").claim("role", role);
        if (company != null) {
            builder.claim("company", company);
        }
        return builder.build();
    }

    private static OperationsController.VisitRequest visit(String id, String cliente) {
        return new OperationsController.VisitRequest(id, "OT-" + id, "2026-12-01", "08:30", cliente, "Subestación",
                "PRESENCIAL", "Ingeniero", "[\"Técnico\"]", "20 °C", "40%", null);
    }

    private static OperationsController.ProtocolRequest protocol(String id, String visitaId, String equipo) {
        return new OperationsController.ProtocolRequest(id, "COD-" + id, visitaId, "OT", equipo, "Transformador",
                "2026-12-01 09:00", null, "CONFORME", "Técnico", "Técnico", "Mantención", "Megger", true,
                "20 °C", "40%", false, null, null, null, "Sin observaciones",
                List.of(Map.of("tipo", "Aislamiento")),
                List.of(new OperationsController.Measurement("R1min", "2500", "MΩ")),
                List.of("http://localhost:8080/api/imagenes/foto.jpg"));
    }

    private static OperationsController.TestRequest test(String id, String protocoloId, String equipo) {
        return new OperationsController.TestRequest(id, protocoloId, "OT", equipo, "Aislamiento", "Subestación",
                "2026-12-01 09:30", "REALIZADA", null, "CONFORME", "INS-1", "Megger MIT515", "SN-1", "2027-01-01",
                true, "20 °C", "40%", List.of(new OperationsController.Measurement("PI", "2.1", "")),
                "OK", 3.5, false);
    }

    private static OperationsController.ActaRequest acta(String id, String visitaId, String cliente) {
        return new OperationsController.ActaRequest(id, visitaId, "OT", cliente, "Subestación", "2026-12-01",
                "Técnico", "Encargado", false, "Resumen", "ENVIADO");
    }

    private static int statusOf(org.junit.jupiter.api.function.Executable action) {
        return assertThrows(ResponseStatusException.class, action).getStatusCode().value();
    }

    // ── visitas ───────────────────────────────────────────────────────────

    @Test
    void staffSeesAllVisitsAndClientOnlyItsCompany() {
        assertEquals(2, controller.listVisits(admin).size());
        List<OperationsController.VisitResponse> propias = controller.listVisits(clienteA);
        assertEquals(1, propias.size());
        assertEquals("Cliente A", propias.get(0).cliente());
    }

    @Test
    void createVisitGeneratesIdAndStartsOpenAndPending() {
        OperationsController.VisitResponse creada = controller.createVisit(visit(null, "Cliente C"));

        assertNotNull(creada.id());
        assertFalse(creada.cerrada());
        assertEquals("PENDIENTE", creada.syncStatus());
        assertEquals("[\"Técnico\"]", creada.tecnicos());
    }

    @Test
    void createVisitRejectsExistingId() {
        when(visits.existsById("V-A")).thenReturn(true);

        assertEquals(409, statusOf(() -> controller.createVisit(visit("V-A", "Cliente A"))));
    }

    @Test
    void closeVisitMarksItAsClosed() {
        assertTrue(controller.closeVisit("V-A").cerrada());
    }

    // ── protocolos ────────────────────────────────────────────────────────

    @Test
    void staffCanListProtocolsByVisitByEquipmentOrAll() {
        when(protocols.findByVisitaId("V-B")).thenReturn(List.of(protocoloB));
        when(protocols.findByEquipoCodigo("EQ-A")).thenReturn(List.of(protocoloA));

        assertEquals(2, controller.listProtocols(null, null, admin).size());
        assertEquals("P-B", controller.listProtocols("V-B", null, admin).get(0).id());
        assertEquals("P-A", controller.listProtocols(null, "EQ-A", admin).get(0).id());
    }

    @Test
    void clientOnlyListsProtocolsOfItsVisitsAndCanFilterThem() {
        assertEquals(List.of("P-A"), controller.listProtocols(null, null, clienteA).stream()
                .map(OperationsController.ProtocolResponse::id).toList());
        assertEquals(1, controller.listProtocols("V-A", "EQ-A", clienteA).size());
        assertTrue(controller.listProtocols("V-B", null, clienteA).isEmpty());
        assertTrue(controller.listProtocols(null, "EQ-B", clienteA).isEmpty());
    }

    @Test
    void clientWithoutVisitsGetsNoProtocols() {
        when(visits.findByClienteIgnoreCase("Cliente Z")).thenReturn(List.of());

        assertTrue(controller.listProtocols(null, null, jwt("CLIENT", "Cliente Z")).isEmpty());
    }

    @Test
    void protocolResponseIncludesStoredTestsMeasurementsAndPhotos() {
        OperationsController.ProtocolResponse protocolo = controller.getProtocol("P-A", admin);

        assertEquals("Aislamiento", protocolo.pruebas().get(0).get("tipo"));
        assertEquals("2500", protocolo.mediciones().get(0).get("valorNumerico"));
        assertEquals(List.of("http://localhost:8080/api/imagenes/foto.jpg"), protocolo.fotos());
        assertEquals("REGISTRADO_TERRENO", protocolo.estado());
    }

    @Test
    void clientCanReadOwnProtocolButNotOneOfAnotherCompany() {
        assertEquals("P-A", controller.getProtocol("P-A", clienteA).id());
        assertEquals(404, statusOf(() -> controller.getProtocol("P-B", clienteA)));
    }

    @Test
    void clientGets404WhenTheProtocolVisitNoLongerExists() {
        ProtocolEntity huerfano = new ProtocolEntity(protocol("P-X", "V-BORRADA", "EQ-X"), mapper);
        when(protocols.findById("P-X")).thenReturn(Optional.of(huerfano));
        when(visits.findById("V-BORRADA")).thenReturn(Optional.empty());

        assertEquals(404, statusOf(() -> controller.getProtocol("P-X", clienteA)));
    }

    @Test
    void createProtocolStoresItAsRegisteredInTheField() {
        when(visits.existsById("V-A")).thenReturn(true);

        OperationsController.ProtocolResponse creado = controller.createProtocol(protocol(null, "V-A", "EQ-N"));

        assertNotNull(creado.id());
        assertEquals("REGISTRADO_TERRENO", creado.estado());
        assertEquals("PENDIENTE", creado.syncStatus());
    }

    @Test
    void formalizeProtocolRecordsUserAndDate() {
        OperationsController.ProtocolResponse formalizado = controller.formalizeProtocol("P-A",
                new OperationsController.FormalizeRequest("Ingeniero Jefe"));

        assertEquals("FORMALIZADO", formalizado.estado());
        assertEquals("Ingeniero Jefe", formalizado.formalizadoPor());
        assertTrue(formalizado.fechaFormalizacion().matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"));
    }

    @Test
    void corruptStoredJsonIsReportedAs500() {
        ProtocolEntity datosMalos = mock(ProtocolEntity.class);
        when(datosMalos.getPruebasJson()).thenReturn("esto no es json");
        when(protocols.findById("P-MALO")).thenReturn(Optional.of(datosMalos));

        ProtocolEntity fotosMalas = mock(ProtocolEntity.class);
        when(fotosMalas.getPruebasJson()).thenReturn("[]");
        when(fotosMalas.getMedicionesJson()).thenReturn("[]");
        when(fotosMalas.getFotosJson()).thenReturn("{roto");
        when(protocols.findById("P-FOTOS")).thenReturn(Optional.of(fotosMalas));

        assertEquals(500, statusOf(() -> controller.getProtocol("P-MALO", admin)));
        assertEquals(500, statusOf(() -> controller.getProtocol("P-FOTOS", admin)));
    }

    @Test
    void serializeFailureIsReportedAsInvalidArgument() throws Exception {
        ObjectMapper roto = mock(ObjectMapper.class);
        when(roto.writeValueAsString(any())).thenThrow(new JsonProcessingException("fallo") { });

        assertThrows(IllegalArgumentException.class, () -> ProtocolEntity.serialize(roto, List.of("x")));
    }

    // ── pruebas ───────────────────────────────────────────────────────────

    @Test
    void listTestsByProtocolByEquipmentPathOrParamOrAll() {
        when(tests.findByProtocoloId("P-A")).thenReturn(List.of(pruebaA));
        when(tests.findByEquipoCodigo("EQ-B")).thenReturn(List.of(pruebaB));

        assertEquals(2, controller.listTests(null, null, null, admin).size());
        assertEquals("T-A", controller.listTests(null, "P-A", null, admin).get(0).id());
        assertEquals("T-B", controller.listTests("EQ-B", null, null, admin).get(0).id());
        assertEquals("T-B", controller.listTests(null, null, "EQ-B", admin).get(0).id());
    }

    @Test
    void clientOnlySeesTestsOfItsOwnProtocols() {
        TestEntity sinProtocolo = new TestEntity(test("T-SUELTA", " ", "EQ-A"), mapper);
        TestEntity protocoloBorrado = new TestEntity(test("T-HUERFANA", "P-BORRADO", "EQ-A"), mapper);
        when(protocols.findById("P-BORRADO")).thenReturn(Optional.empty());
        when(tests.findAll()).thenReturn(List.of(pruebaA, pruebaB, sinProtocolo, protocoloBorrado));

        assertEquals(List.of("T-A"), controller.listTests(null, null, null, clienteA).stream()
                .map(OperationsController.TestResponse::id).toList());
    }

    @Test
    void getTestReturnsMeasurementsAndHidesOtherCompanies() {
        when(tests.findById("T-A")).thenReturn(Optional.of(pruebaA));
        when(tests.findById("T-B")).thenReturn(Optional.of(pruebaB));

        OperationsController.TestResponse prueba = controller.getTest("T-A", clienteA);

        assertEquals("PI", prueba.mediciones().get(0).get("campo"));
        assertEquals(3.5, prueba.variacionHistoricaPorcentaje());
        assertEquals("T-B", controller.getTest("T-B", admin).id());
        assertEquals(404, statusOf(() -> controller.getTest("T-B", clienteA)));
    }

    @Test
    void createTestWithoutProtocolIsAccepted() {
        OperationsController.TestResponse creada = controller.createTest(test(null, null, "EQ-A"));

        assertNotNull(creada.id());
        assertEquals("REALIZADA", creada.estadoPrueba());
    }

    @Test
    void createTestRejectsExistingId() {
        when(protocols.existsById("P-A")).thenReturn(true);
        when(tests.existsById("T-A")).thenReturn(true);

        assertEquals(409, statusOf(() -> controller.createTest(test("T-A", "P-A", "EQ-A"))));
    }

    // ── actas ─────────────────────────────────────────────────────────────

    @Test
    void listActsByVisitOrAllIsFilteredByCompanyForClients() {
        when(actas.findByVisitaId("V-A")).thenReturn(List.of(actaA));
        when(actas.findByVisitaId("V-B")).thenReturn(List.of(actaB));

        assertEquals(2, controller.listActs(null, admin).size());
        assertEquals(1, controller.listActs("V-B", admin).size());
        assertEquals(List.of("A-A"), controller.listActs(null, clienteA).stream()
                .map(OperationsController.ActaResponse::id).toList());
        assertEquals(1, controller.listActs("V-A", clienteA).size());
        assertTrue(controller.listActs("V-B", clienteA).isEmpty());
        assertTrue(controller.listActs(null, jwt("CLIENT", null)).isEmpty());
    }

    @Test
    void getActReturnsItForStaffAndOwnerClient() {
        when(actas.findById("A-A")).thenReturn(Optional.of(actaA));

        assertEquals("Encargado", controller.getAct("A-A", admin).recibidoPor());
        assertEquals("A-A", controller.getAct("A-A", clienteA).id());
    }

    @Test
    void createActStoresTheDeliveryRecord() {
        when(visits.existsById("V-A")).thenReturn(true);

        OperationsController.ActaResponse creada = controller.createAct(acta(null, "V-A", "Cliente A"));

        assertNotNull(creada.id());
        assertEquals("Resumen", creada.resumenProtocolos());
        assertEquals("ENVIADO", creada.syncStatus());
    }
}
