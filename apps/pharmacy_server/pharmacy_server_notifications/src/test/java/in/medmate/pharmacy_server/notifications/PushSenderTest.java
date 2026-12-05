package in.medmate.pharmacy_server.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy_server.notifications.store.PushTokenStore;
import in.medmate.pharmacy_server.shared.push.PushAudience;
import in.medmate.pharmacy_server.shared.push.PushNotice;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class PushSenderTest {

    private static final UUID CUSTOMER = UUID.fromString("00000000-0000-4000-8000-0000000000c1");
    private static final UUID RIDER = UUID.fromString("00000000-0000-4000-8000-0000000000a1");

    private final PushTokenStore tokens = Mockito.mock(PushTokenStore.class);
    private final FcmClient fcm = Mockito.mock(FcmClient.class);
    private final PushSender sender = new PushSender(tokens, fcm);

    @Test
    void loggingClientIsUsedWhenCredentialsAreBlank() {
        assertThat(FcmClients.create("  ")).isInstanceOf(LoggingFcmClient.class);
        assertThat(FcmClients.create(null)).isInstanceOf(LoggingFcmClient.class);
    }

    @Test
    void customerPushRequiresThePrivacyFlag() {
        when(tokens.customerNotifications(CUSTOMER)).thenReturn(false);
        sender.send(notice(CUSTOMER, PushAudience.CUSTOMER));
        verify(fcm, never()).send(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());

        when(tokens.customerNotifications(CUSTOMER)).thenReturn(true);
        when(tokens.tokens(CUSTOMER, "CUSTOMER")).thenReturn(List.of("token-1"));
        sender.send(notice(CUSTOMER, PushAudience.CUSTOMER));
        verify(fcm).send("token-1", "Title", "Body", "order", "subject");
    }

    @Test
    void staleTokenIsRemoved() {
        when(tokens.customerNotifications(CUSTOMER)).thenReturn(true);
        when(tokens.tokens(CUSTOMER, "CUSTOMER")).thenReturn(List.of("gone"));
        Mockito.doThrow(new StalePushToken()).when(fcm).send("gone", "Title", "Body", "order", "subject");
        sender.send(notice(CUSTOMER, PushAudience.CUSTOMER));
        verify(tokens).deleteToken("gone");
    }

    @Test
    void onlineRidersEachReceiveTheNotice() {
        when(tokens.onlineRiderIds()).thenReturn(List.of(RIDER));
        when(tokens.tokens(RIDER, "RIDER")).thenReturn(List.of("rider-token"));
        sender.send(
                new PushNotice(null, PushAudience.ONLINE_RIDERS, "New delivery", "Ready", "order_available", "order"));
        verify(fcm).send("rider-token", "New delivery", "Ready", "order_available", "order", java.util.Map.of(), true);
    }

    private static PushNotice notice(UUID accountId, PushAudience audience) {
        return new PushNotice(accountId, audience, "Title", "Body", "order", "subject");
    }
}
