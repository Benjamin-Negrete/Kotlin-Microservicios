package com.induztek.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.web.server.ResponseStatusException;

/** Recuperación de contraseña completa, perfil propio y administración de cuentas. */
class IdentityAccountServiceTest {
    private UserRepository users;
    private PasswordResetRepository resets;
    private NotificationClient notifications;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private IdentityService service;
    private UserEntity tech;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        resets = mock(PasswordResetRepository.class);
        notifications = mock(NotificationClient.class);
        service = new IdentityService(users, resets, encoder, mock(JwtEncoder.class), mock(RoleClient.class),
                notifications, 480, 10, true);
        tech = new UserEntity("u-1", "tech@example.com", encoder.encode("Clave-antigua-123"), "Tech",
                "FIELD_TECHNICIAN", "Induztek", Instant.now(), true);
        when(users.findById("u-1")).thenReturn(Optional.of(tech));
        when(users.findByEmailIgnoreCase("tech@example.com")).thenReturn(Optional.of(tech));
        when(users.save(any(UserEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    private static int statusOf(Executable action) {
        return assertThrows(ResponseStatusException.class, action).getStatusCode().value();
    }

    // ── recuperación de contraseña ────────────────────────────────────────

    @Test
    void recoveryRequestEmailsASixDigitCodeAndStoresOnlyItsHash() {
        service.requestPasswordReset(" TECH@example.com ");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PasswordResetEntity> saved = ArgumentCaptor.forClass(PasswordResetEntity.class);
        verify(notifications).sendPasswordReset(eq("tech@example.com"), code.capture());
        verify(resets).save(saved.capture());
        assertTrue(code.getValue().matches("\\d{6}"));
        assertTrue(encoder.matches(code.getValue(), saved.getValue().getCodeHash()));
        assertFalse(saved.getValue().isUsed());
        assertEquals("tech@example.com", saved.getValue().getEmail());
        assertTrue(saved.getValue().getExpiresAt().isAfter(Instant.now()));
    }

    @Test
    void recoveryRequestForInactiveAccountSendsNothing() {
        tech.setActive(false);

        service.requestPasswordReset("tech@example.com");

        verify(notifications, org.mockito.Mockito.never()).sendPasswordReset(anyString(), anyString());
    }

    @Test
    void resetPasswordChangesHashAndInvalidatesEveryPendingCode() {
        PasswordResetEntity valid = new PasswordResetEntity("r-1", "tech@example.com", encoder.encode("123456"),
                Instant.now().plusSeconds(300));
        PasswordResetEntity older = new PasswordResetEntity("r-0", "tech@example.com", encoder.encode("654321"),
                Instant.now().plusSeconds(100));
        when(resets.findFirstByEmailIgnoreCaseAndUsedFalseOrderByExpiresAtDesc("tech@example.com")).thenReturn(Optional.of(valid));
        when(resets.findByEmailIgnoreCaseAndUsedFalseOrderByExpiresAtDesc("tech@example.com")).thenReturn(List.of(older));

        service.resetPassword(new IdentityService.ResetPasswordRequest("tech@example.com", "123456", "Clave-nueva-456"));

        assertTrue(encoder.matches("Clave-nueva-456", tech.getPasswordHash()));
        assertTrue(valid.isUsed());
        assertTrue(older.isUsed());
        verify(resets).saveAll(List.of(older));
    }

    @Test
    void resetPasswordFailsWhenAccountWasDeletedMeanwhile() {
        PasswordResetEntity valid = new PasswordResetEntity("r-1", "ghost@example.com", encoder.encode("123456"),
                Instant.now().plusSeconds(300));
        when(resets.findFirstByEmailIgnoreCaseAndUsedFalseOrderByExpiresAtDesc("ghost@example.com")).thenReturn(Optional.of(valid));
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        assertEquals(404, statusOf(() -> service.resetPassword(
                new IdentityService.ResetPasswordRequest("ghost@example.com", "123456", "Clave-nueva-456"))));
    }

    // ── perfil propio ─────────────────────────────────────────────────────

    @Test
    void currentUserIsReturnedOr404() {
        when(users.findById("ghost")).thenReturn(Optional.empty());

        assertEquals("tech@example.com", service.getCurrentUser("u-1").email());
        assertEquals(404, statusOf(() -> service.getCurrentUser("ghost")));
    }

    @Test
    void updateProfileChangesEveryProvidedField() {
        IdentityService.UserResponse updated = service.updateProfile("u-1", new IdentityService.ProfileUpdateRequest(
                "  Carlos Tech ", "Nuevo@Example.com", "  ", null, "http://img/1.png", "  Técnico senior  "));

        assertEquals("Carlos Tech", updated.name());
        assertEquals("nuevo@example.com", updated.email());
        assertNull(updated.company());
        assertEquals("http://img/1.png", updated.fotoPerfil());
        assertEquals("http://img/1.png", updated.photoUrl());
        assertEquals("Técnico senior", updated.biography());
    }

    @Test
    void updateProfileKeepsFieldsThatAreNotSent() {
        IdentityService.UserResponse updated = service.updateProfile("u-1",
                new IdentityService.ProfileUpdateRequest(null, "TECH@example.com", "Otra Empresa", "http://img/2.jpg", null, null));

        assertEquals("Tech", updated.name());
        assertEquals("tech@example.com", updated.email());
        assertEquals("Otra Empresa", updated.company());
        assertEquals("http://img/2.jpg", updated.photoUrl());
    }

    @Test
    void updateProfileOfMissingAccountIs404() {
        when(users.findById("ghost")).thenReturn(Optional.empty());

        assertEquals(404, statusOf(() -> service.updateProfile("ghost",
                new IdentityService.ProfileUpdateRequest("x", null, null, null, null, null))));
    }

    // ── administración ────────────────────────────────────────────────────

    @Test
    void adminCanListApproveAndDeleteAccounts() {
        when(users.findAll()).thenReturn(List.of(tech));

        assertEquals(List.of("u-1"), service.listUsers().stream().map(IdentityService.UserResponse::id).toList());
        assertFalse(service.setActive("u-1", false).active());
        service.deleteUser("u-1");

        verify(users).delete(tech);
    }

    @Test
    void approvingMissingAccountIs404() {
        when(users.findById("ghost")).thenReturn(Optional.empty());

        assertEquals(404, statusOf(() -> service.setActive("ghost", true)));
    }

    @Test
    void accountsWithoutRoleGetTheDefaultProfileCode() {
        assertEquals("P-01", IdentityService.profileCode(null));
    }
}
