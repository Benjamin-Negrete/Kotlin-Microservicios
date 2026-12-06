package com.induztek.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

/** Caminos exitosos del catálogo (los casos de error están en CatalogControllerTest). */
class CatalogControllerSuccessTest {
    private EquipoRepository equipos;
    private InstrumentoRepository instrumentos;
    private CatalogController controller;

    private final EquipoEntity equipoA = new EquipoEntity("id-a", "EQ-A", "TAG-A", "Transformador", "Cliente A",
            "Planta", "WEG", "TP-500", "SN-A", "500 kVA", "2020", "23 kV", "3", "Dyn11", "Registrado");
    private final InstrumentoEntity megger = new InstrumentoEntity("i-1", "Megóhmetro", "Megger", "MIT515",
            "SN-MEG", "2026-12-31", true);

    @BeforeEach
    void setUp() {
        equipos = mock(EquipoRepository.class);
        instrumentos = mock(InstrumentoRepository.class);
        controller = new CatalogController(equipos, instrumentos);
        when(equipos.findAll()).thenReturn(List.of(equipoA));
        when(equipos.findByCodigo("EQ-A")).thenReturn(Optional.of(equipoA));
        when(equipos.save(any(EquipoEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(instrumentos.findById("i-1")).thenReturn(Optional.of(megger));
        when(instrumentos.save(any(InstrumentoEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static Jwt jwt(String role, String company) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "none").claim("role", role);
        if (company != null) {
            builder.claim("company", company);
        }
        return builder.build();
    }

    @Test
    void staffAndOwnerClientCanReadEquipmentWithAllItsFields() {
        CatalogController.EquipoResponse staff = controller.getEquipment("EQ-A", jwt("ADMIN", null));
        CatalogController.EquipoResponse owner = controller.getEquipment("EQ-A", jwt("CLIENT", "Cliente A"));

        assertEquals("TAG-A", staff.tagCliente());
        assertEquals("Dyn11", staff.conexion());
        assertEquals("EQ-A", owner.codigo());
    }

    @Test
    void internalLookupTellsIfEquipmentExists() {
        when(equipos.findByCodigo("NOPE")).thenReturn(Optional.empty());

        assertTrue(controller.findEquipmentInternal("EQ-A").exists());
        assertFalse(controller.findEquipmentInternal("NOPE").exists());
    }

    @Test
    void updateEquipmentKeepsCodeAndChangesData() {
        CatalogController.EquipoRequest cambios = new CatalogController.EquipoRequest("EQ-A", "TAG-NUEVO",
                "Transformador", "Cliente A", "Planta Sur", "ABB", "X1", "SN-A", "1 MVA", "2021", "13.8 kV", "2",
                "YNd11", "Mantenido");

        CatalogController.EquipoResponse actualizado = controller.updateEquipment("EQ-A", cambios);

        assertEquals("TAG-NUEVO", actualizado.tagCliente());
        assertEquals("Planta Sur", actualizado.ubicacion());
        assertEquals("Mantenido", actualizado.ultimoEstado());
    }

    @Test
    void duplicateCheckAlsoMatchesByTagOrCode() {
        Jwt admin = jwt("ADMIN", null);

        assertTrue(controller.duplicateCheck("Planta", "tag-a", "", "", admin).duplicate());
        assertTrue(controller.duplicateCheck("Planta", "", "", "eq-a", admin).duplicate());
        assertFalse(controller.duplicateCheck("Planta", "", "", "", admin).duplicate());
    }

    @Test
    void staffCanListAllOrOnlyActiveInstruments() {
        when(instrumentos.findAll()).thenReturn(List.of(megger));
        when(instrumentos.findByActivoTrue()).thenReturn(List.of());

        assertEquals(1, controller.listInstruments(false, jwt("FIELD_TECHNICIAN", null)).size());
        assertTrue(controller.listInstruments(true, jwt("FIELD_TECHNICIAN", null)).isEmpty());
        assertEquals("MIT515", controller.getInstrument("i-1", jwt("TEST_ENGINEER", null)).modelo());
    }

    @Test
    void createInstrumentGeneratesIdWhenMissing() {
        CatalogController.InstrumentoResponse creado = controller.createInstrument(new CatalogController.InstrumentoRequest(
                " ", "TTR", "Megger", "TTR300", "SN-TTR", "2027-01-01", false));

        assertFalse(creado.id().isBlank());
        assertFalse(creado.activo());
    }

    @Test
    void renewCalibrationAndDeactivateInstrument() {
        assertEquals("2027-06-30", controller.updateCalibration("i-1",
                new CatalogController.CalibrationRequest("2027-06-30")).vencimientoCalibracion());
        assertFalse(controller.setInstrumentActive("i-1", new CatalogController.ActiveRequest(false)).activo());
    }

    @Test
    void setInstrumentActiveReturns404WhenMissing() {
        when(instrumentos.findById("i-9")).thenReturn(Optional.empty());

        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.setInstrumentActive("i-9", new CatalogController.ActiveRequest(true))).getStatusCode().value());
    }
}
