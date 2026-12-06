package com.induztek.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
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

/** Reglas de acceso reales de operations-service (OperationsSecurityConfiguration + @PreAuthorize). */
@WebMvcTest({OperationsController.class, ImageController.class})
@Import(OperationsSecurityConfiguration.class)
class OperationsSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VisitRepository visits;
    @MockitoBean
    private ProtocolRepository protocols;
    @MockitoBean
    private TestRepository tests;
    @MockitoBean
    private ActaRepository actas;
    @MockitoBean
    private CatalogClient catalog;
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
        when(jwtDecoder.decode("tecnico")).thenReturn(token("tecnico", "FIELD_TECHNICIAN"));
        when(jwtDecoder.decode("cliente")).thenReturn(token("cliente", "CLIENT"));
        when(visits.findAll()).thenReturn(List.of());
    }

    @Test
    void visitsRequireToken() throws Exception {
        mvc.perform(get("/api/visitas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/visitas").header("Authorization", "Bearer tecnico")).andExpect(status().isOk());
    }

    @Test
    void fieldTechnicianCannotFormalizeProtocols() throws Exception {
        mvc.perform(post("/api/protocolos/P-1/formalizar").header("Authorization", "Bearer tecnico")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"usuario\":\"Carlos\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientCannotCreateVisits() throws Exception {
        mvc.perform(post("/api/visitas").header("Authorization", "Bearer cliente")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ordenTrabajo\":\"OT-1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void imagesCanBeDownloadedWithoutTokenButNotUploaded() throws Exception {
        // Sin token se llega al controlador: el nombre inválido da 400 y uno válido inexistente da 404.
        mvc.perform(get("/api/imagenes/../../etc/passwd.jpg")).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/imagenes/no-es-uuid.jpg")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/pruebas/imagenes/0f06ef70-4cef-43fe-a124-b10cdd70c250.png")).andExpect(status().isNotFound());
        mvc.perform(post("/api/imagenes")).andExpect(status().isUnauthorized());
    }

    @Test
    void roleClaimBecomesSpringAuthority() {
        var converter = new OperationsSecurityConfiguration().jwtAuthenticationConverter();

        assertEquals("ROLE_CLIENT", converter.convert(token("t", "CLIENT")).getAuthorities().iterator().next().getAuthority());
        assertTrue(converter.convert(token("t", null)).getAuthorities().isEmpty());
    }
}
