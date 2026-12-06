package com.induztek.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Reglas de acceso reales de identity-service (IdentitySecurityConfiguration + @PreAuthorize):
 * autenticación y recuperación son públicas, el perfil exige token y la administración de usuarios exige ADMIN.
 */
@WebMvcTest(value = {IdentityController.class, ImageController.class},
        properties = "identity.jwt.secret=una-clave-de-prueba-de-al-menos-32-bytes!!")
@Import(IdentitySecurityConfiguration.class)
class IdentitySecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private IdentityService identity;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final IdentityService.UserResponse usuario = new IdentityService.UserResponse("u-1", "tech@example.com",
            "Tech", "FIELD_TECHNICIAN", "P-01", null, true, Instant.now(), true, null, null, null);

    private static Jwt token(String value, String role) {
        Jwt.Builder builder = Jwt.withTokenValue(value).header("alg", "HS256").subject("u-1")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        if (role != null) {
            builder.claim("role", role);
        }
        return builder.build();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @BeforeEach
    void setUp() {
        when(jwtDecoder.decode("admin")).thenReturn(token("admin", "ADMIN"));
        when(jwtDecoder.decode("tecnico")).thenReturn(token("tecnico", "FIELD_TECHNICIAN"));
    }

    @Test
    void loginAndPasswordRecoveryArePublic() throws Exception {
        when(identity.login(any())).thenReturn(new IdentityService.LoginResponse("u-1", "jwt", "Tech",
                "tech@example.com", "P-01", null, "FIELD_TECHNICIAN", true, null, null));

        mvc.perform(json(post("/api/auth/login"), "{\"email\":\"tech@example.com\",\"password\":\"A-strong-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt"));
        mvc.perform(json(post("/api/auth/password/recovery"), "{\"email\":\"tech@example.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("If the account is active, a recovery code has been sent."));
        mvc.perform(json(post("/api/auth/password/verify"), "{\"email\":\"tech@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(json(post("/api/auth/password/reset"),
                        "{\"email\":\"tech@example.com\",\"code\":\"123456\",\"newPassword\":\"Nueva-clave-segura\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password updated."));

        verify(identity).requestPasswordReset("tech@example.com");
        verify(identity).verifyPasswordResetCode("tech@example.com", "123456");
        verify(identity).resetPassword(any());
    }

    @Test
    void ownProfileRequiresTokenAndUsesTheTokenSubject() throws Exception {
        when(identity.getCurrentUser("u-1")).thenReturn(usuario);
        when(identity.updateProfile(eq("u-1"), any())).thenReturn(usuario);

        mvc.perform(get("/api/usuarios/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usuarios/me").header("Authorization", "Bearer tecnico"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("tech@example.com"));
        mvc.perform(json(patch("/api/usuarios/me/perfil").header("Authorization", "Bearer tecnico"),
                        "{\"name\":\"Nuevo nombre\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void userAdministrationIsOnlyForAdmins() throws Exception {
        when(identity.listUsers()).thenReturn(List.of(usuario));
        when(identity.setActive("u-1", false)).thenReturn(usuario);
        when(identity.setRole("u-1", "TEST_ENGINEER")).thenReturn(usuario);

        mvc.perform(get("/api/usuarios").header("Authorization", "Bearer tecnico")).andExpect(status().isForbidden());
        mvc.perform(get("/api/usuarios").header("Authorization", "Bearer admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("u-1"));
        mvc.perform(json(patch("/api/usuarios/u-1/estado").header("Authorization", "Bearer admin"), "{\"active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(json(patch("/api/usuarios/u-1/rol").header("Authorization", "Bearer admin"),
                        "{\"roleCode\":\"TEST_ENGINEER\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/usuarios/u-1").header("Authorization", "Bearer tecnico")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/usuarios/u-1").header("Authorization", "Bearer admin")).andExpect(status().isNoContent());

        verify(identity).deleteUser("u-1");
    }

    @Test
    void profilePicturesCanBeDownloadedWithoutToken() throws Exception {
        mvc.perform(get("/api/usuarios/imagenes/no-es-uuid.png")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/imagenes")).andExpect(status().isUnauthorized());
    }

    @Test
    void roleClaimBecomesSpringAuthority() {
        var converter = new IdentitySecurityConfiguration().jwtAuthenticationConverter();

        assertEquals("ROLE_ADMIN", converter.convert(token("t", "ADMIN")).getAuthorities().iterator().next().getAuthority());
        assertTrue(converter.convert(token("t", null)).getAuthorities().isEmpty());
    }

    @Test
    void jwtSecretShorterThan32BytesIsRejectedAtStartup() {
        Environment environment = mock(Environment.class);
        when(environment.getRequiredProperty("identity.jwt.secret")).thenReturn("corta");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new IdentitySecurityConfiguration().jwtEncoder(environment));

        assertEquals("JWT_SECRET must contain at least 32 bytes", error.getMessage());
    }

    @Test
    void passwordsAreHashedWithBcrypt() {
        var encoder = new IdentitySecurityConfiguration().passwordEncoder();
        String hash = encoder.encode("A-strong-password");

        assertTrue(hash.startsWith("$2"));
        assertTrue(encoder.matches("A-strong-password", hash));
    }
}
