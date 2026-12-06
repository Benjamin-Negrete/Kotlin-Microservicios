package com.induztek.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.NoOpPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Cuenta administradora inicial y cuentas demo que se crean al arrancar identity-service. */
class BootstrapAdminTest {
    private static final String GOOD = "clave-segura-123";

    private UserRepository users;
    @SuppressWarnings("deprecation")
    private final PasswordEncoder encoder = NoOpPasswordEncoder.getInstance();

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
    }

    private ApplicationRunner runner(String email, String password, String demoPassword, boolean reset) {
        return new BootstrapAdmin().bootstrapAdminRunner(users, encoder, email, password,
                demoPassword, demoPassword, demoPassword, demoPassword, demoPassword, reset);
    }

    private static UserEntity existing(String email, String role, boolean active) {
        return new UserEntity("u-1", email, "hash-viejo", "Existente", role, null, Instant.now(), active);
    }

    @Test
    void createsAdminAndTheFiveDemoAccountsOnEmptyDatabase() throws Exception {
        runner(" Admin@Empresa.CL ", GOOD, GOOD, false).run(null);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(users, times(6)).save(saved.capture());
        UserEntity admin = saved.getAllValues().get(0);
        assertEquals("admin@empresa.cl", admin.getEmail());
        assertEquals("ADMIN", admin.getRoleCode());
        assertTrue(admin.isActive());
        assertEquals(GOOD, admin.getPasswordHash());
        UserEntity lampa = saved.getAllValues().get(3);
        assertEquals("cliente.lampa@induztek.cl", lampa.getEmail());
        assertEquals("Planta Lampa", lampa.getCompany());
        assertEquals("CLIENT", lampa.getRoleCode());
    }

    @Test
    void skipsEverythingWhenNoPasswordsAreConfigured() throws Exception {
        runner("", "", "", false).run(null);
        runner("admin@empresa.cl", "", "", false).run(null);

        verify(users, never()).save(any());
    }

    @Test
    void skipsAccountsWhosePasswordIsShorterThan10Characters() throws Exception {
        runner("admin@empresa.cl", "corta", "corta", false).run(null);

        verify(users, never()).save(any());
    }

    @Test
    void leavesExistingAccountsUntouchedByDefault() throws Exception {
        UserEntity admin = existing("admin@empresa.cl", "CLIENT", false);
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.of(admin));

        runner("admin@empresa.cl", GOOD, GOOD, false).run(null);

        verify(users, never()).save(any());
        assertEquals("hash-viejo", admin.getPasswordHash());
        assertFalse(admin.isActive());
    }

    @Test
    void resetExistingRestoresPasswordRoleAndActiveFlag() throws Exception {
        UserEntity admin = existing("admin@empresa.cl", "CLIENT", false);
        UserEntity tecnico = existing("tecnico@induztek.cl", "FIELD_TECHNICIAN", false);
        when(users.findByEmailIgnoreCase("admin@empresa.cl")).thenReturn(Optional.of(admin));
        when(users.findByEmailIgnoreCase("tecnico@induztek.cl")).thenReturn(Optional.of(tecnico));

        runner("admin@empresa.cl", GOOD, GOOD, true).run(null);

        assertEquals("ADMIN", admin.getRoleCode());
        assertTrue(admin.isActive());
        assertEquals(GOOD, admin.getPasswordHash());
        assertTrue(tecnico.isActive());
        assertEquals("FIELD_TECHNICIAN", tecnico.getRoleCode());
        verify(users).save(admin);
        verify(users).save(tecnico);
    }
}
