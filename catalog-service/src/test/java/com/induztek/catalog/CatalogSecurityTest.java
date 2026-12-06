package com.induztek.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Reglas de acceso reales de catalog-service (CatalogSecurityConfiguration + @PreAuthorize). */
@WebMvcTest(CatalogController.class)
@Import(CatalogSecurityConfiguration.class)
class CatalogSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EquipoRepository equipos;

    @MockitoBean
    private InstrumentoRepository instrumentos;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static Jwt token(String value, String role) {
        Jwt.Builder builder = Jwt.withTokenValue(value).header("alg", "HS256").subject("user-1")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        if (role != null) {
            builder.claim("role", role);
        }
        return builder.build();
    }

    @BeforeEach
    void setUp() {
        when(jwtDecoder.decode("admin")).thenReturn(token("admin", "ADMIN"));
        when(jwtDecoder.decode("ingeniero")).thenReturn(token("ingeniero", "TEST_ENGINEER"));
        when(jwtDecoder.decode("tecnico")).thenReturn(token("tecnico", "FIELD_TECHNICIAN"));
        when(equipos.findAll()).thenReturn(List.of());
    }

    @Test
    void equipmentListRequiresToken() throws Exception {
        mvc.perform(get("/api/equipos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/equipos").header("Authorization", "Bearer tecnico")).andExpect(status().isOk());
    }

    @Test
    void internalEquipmentLookupIsPublicForOtherServices() throws Exception {
        when(equipos.findByCodigo("EQ-1")).thenReturn(Optional.empty());

        mvc.perform(get("/api/equipos/internal/EQ-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(false));
    }

    @Test
    void onlyAdminCanActivateOrDeactivateInstruments() throws Exception {
        InstrumentoEntity instrumento = new InstrumentoEntity("i-1", "Megóhmetro", "Megger", "MIT515", "SN-1", "2027-01-01", true);
        when(instrumentos.findById("i-1")).thenReturn(Optional.of(instrumento));
        when(instrumentos.save(any(InstrumentoEntity.class))).thenAnswer(call -> call.getArgument(0));
        String body = "{\"activo\":false}";

        mvc.perform(put("/api/instrumentos/i-1/estado").header("Authorization", "Bearer ingeniero")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/instrumentos/i-1/estado").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void fieldTechnicianCannotRenewCalibration() throws Exception {
        mvc.perform(put("/api/instrumentos/i-1/calibracion").header("Authorization", "Bearer tecnico")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"vencimientoCalibracion\":\"2027-06-30\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleClaimBecomesSpringAuthority() {
        var converter = new CatalogSecurityConfiguration().jwtAuthenticationConverter();

        assertEquals("ROLE_ADMIN", converter.convert(token("t", "ADMIN")).getAuthorities().iterator().next().getAuthority());
        assertTrue(converter.convert(token("t", null)).getAuthorities().isEmpty());
    }
}
