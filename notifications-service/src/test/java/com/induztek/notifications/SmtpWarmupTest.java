package com.induztek.notifications;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.MessagingException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class SmtpWarmupTest {
    @Test
    void verifiesTheSmtpConnectionWhenCredentialsAreConfigured() throws Exception {
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(sender.getUsername()).thenReturn("usuario@example.com");

        new SmtpWarmup(sender, true).warmUp();

        verify(sender, timeout(3000)).testConnection();
    }

    @Test
    void failedConnectionTestIsOnlyLoggedAndNeverPropagated() throws Exception {
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(sender.getUsername()).thenReturn("usuario@example.com");
        org.mockito.Mockito.doThrow(new MessagingException("rechazado")).when(sender).testConnection();

        new SmtpWarmup(sender, true).warmUp();

        verify(sender, timeout(3000)).testConnection();
    }

    @Test
    void doesNothingWhenWarmupIsDisabled() throws Exception {
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(sender.getUsername()).thenReturn("usuario@example.com");

        new SmtpWarmup(sender, false).warmUp();

        verify(sender, never()).testConnection();
    }

    @Test
    void doesNothingWithoutUsername() throws Exception {
        JavaMailSenderImpl sender = mock(JavaMailSenderImpl.class);
        when(sender.getUsername()).thenReturn("  ");

        new SmtpWarmup(sender, true).warmUp();

        verify(sender, never()).testConnection();
    }

    @Test
    void ignoresMailSendersThatAreNotJavaMailSenderImpl() {
        JavaMailSender other = mock(JavaMailSender.class);

        new SmtpWarmup(other, true).warmUp();
    }
}
