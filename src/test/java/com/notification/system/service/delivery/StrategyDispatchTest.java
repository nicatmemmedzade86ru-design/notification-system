package com.notification.system.service.delivery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link NotificationProviderRegistry} — strategy dispatch only.
 * <p>
 * Does NOT require Spring context — pure Mockito mocks.
 */
class StrategyDispatchTest {

    private NotificationSender emailSender;
    private NotificationSender telegramSender;
    private NotificationSender smsSender;
    private NotificationProviderRegistry registry;

    @BeforeEach
    void setUp() {
        emailSender = mock(NotificationSender.class);
        telegramSender = mock(NotificationSender.class);
        smsSender = mock(NotificationSender.class);

        when(emailSender.supportedType()).thenReturn(NotificationType.EMAIL);
        when(telegramSender.supportedType()).thenReturn(NotificationType.TELEGRAM);
        when(smsSender.supportedType()).thenReturn(NotificationType.SMS);

        registry = new NotificationProviderRegistry(
                List.of(emailSender, telegramSender, smsSender));
        registry.init();
    }

    @Test
    @DisplayName("getSender(EMAIL) → EmailNotificationSender")
    void emailTypeReturnsEmailSender() {
        assertThat(registry.getSender(NotificationType.EMAIL))
                .isSameAs(emailSender);
    }

    @Test
    @DisplayName("getSender(TELEGRAM) → TelegramNotificationSender")
    void telegramTypeReturnsTelegramSender() {
        assertThat(registry.getSender(NotificationType.TELEGRAM))
                .isSameAs(telegramSender);
    }

    @Test
    @DisplayName("getSender(SMS) → SmsNotificationSender")
    void smsTypeReturnsSmsSender() {
        assertThat(registry.getSender(NotificationType.SMS))
                .isSameAs(smsSender);
    }

    @Test
    @DisplayName("getSender(unknown) → IllegalArgumentException")
    void unknownTypeThrowsException() {
        assertThatThrownBy(() -> registry.getSender(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Duplicate sender type → IllegalStateException on init")
    void duplicateSenderThrowsException() {
        var duplicate = mock(NotificationSender.class);
        when(duplicate.supportedType()).thenReturn(NotificationType.EMAIL);

        var badRegistry = new NotificationProviderRegistry(
                List.of(emailSender, duplicate));

        assertThatThrownBy(badRegistry::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate NotificationSender for type: EMAIL");
    }
}
