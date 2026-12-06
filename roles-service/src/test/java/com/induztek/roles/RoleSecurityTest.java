package com.induztek.roles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/**
 * Reglas de acceso reales de roles-service (SecurityConfiguration): qué rutas son públicas,
 * cuáles piden token y que solo ADMIN puede crear roles.
 */
@WebMvcTest(RoleController.class)
@Import(SecurityConfiguration.class)
class RoleSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RoleRepository roles;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    static Jwt token(String value, String role) {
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
        when(jwtDecoder.decode("tecnico")).thenReturn(token("tecnico", "FIELD_TECHNICIAN"));
        when(jwtDecoder.decode("sin-rol")).thenReturn(token("sin-rol", null));
        when(roles.findAll()).thenReturn(List.of(new RoleEntity("1", "ADMIN", "Admin", "d")));
    }

    @Test
    void listWithoutTokenReturns401() throws Exception {
        mvc.perform(get("/api/roles")).andExpect(status().isUnauthorized());
    }

    @Test
    void listWithAnyValidTokenReturnsRoles() throws Exception {
        mvc.perform(get("/api/roles").header("Authorization", "Bearer tecnico"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("ADMIN"));
    }

    @Test
    void tokenWithoutRoleClaimIsStillAuthenticated() throws Exception {
        mvc.perform(get("/api/roles").header("Authorization", "Bearer sin-rol")).andExpect(status().isOk());
    }

    @Test
    void internalEndpointIsPublicInsideTheDockerNetwork() throws Exception {
        when(roles.findByCode("CLIENT")).thenReturn(Optional.of(new RoleEntity("4", "CLIENT", "Cliente", "ro")));

        mvc.perform(get("/api/roles/internal/CLIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cliente"));
    }

    @Test
    void onlyAdminCanCreateRoles() throws Exception {
        String body = "{\"id\":\"9\",\"code\":\"AUDITOR\",\"name\":\"Auditor\",\"description\":\"ro\"}";
        when(roles.findByCode("AUDITOR")).thenReturn(Optional.empty());
        when(roles.save(any(RoleEntity.class))).thenAnswer(call -> call.getArgument(0));

        mvc.perform(post("/api/roles").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/roles").header("Authorization", "Bearer tecnico")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/roles").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("AUDITOR"));
    }

    @Test
    void roleClaimBecomesSpringAuthority() {
        var converter = new SecurityConfiguration().jwtAuthenticationConverter();

        var withRole = converter.convert(token("t", "ADMIN"));
        var withoutRole = converter.convert(token("t", null));

        assertEquals("ROLE_ADMIN", withRole.getAuthorities().iterator().next().getAuthority());
        assertTrue(withoutRole.getAuthorities().isEmpty());
    }
}
