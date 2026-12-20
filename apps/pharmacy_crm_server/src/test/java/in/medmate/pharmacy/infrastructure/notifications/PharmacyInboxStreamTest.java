package in.medmate.pharmacy.infrastructure.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.notifications.InboxItem;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class PharmacyInboxStreamTest {

  @Test
  void opensSendsAndClears() throws Exception {
    PharmacyInboxStream stream = new PharmacyInboxStream(new ObjectMapper());
    UUID pharmacyId = UUID.randomUUID();
    Principal owner = principal(AccountKind.PHARMACY_OWNER, pharmacyId, List.of());
    SseEmitter emitter = stream.open(owner);
    assertThat(emitter).isNotNull();
    InboxItem item = item(pharmacyId, InboxRules.ORDER_NEW);
    stream.created(item);
    stream.cleared(pharmacyId, List.of(item.id()), false);
    stream.cleared(pharmacyId, List.of(), true);
    stream.heartbeat();
    new PharmacyInboxHeartbeat(stream).ping();

    Principal other = principal(AccountKind.PHARMACY_OWNER, UUID.randomUUID(), List.of());
    stream.open(other);
    Principal stockless = principal(AccountKind.PHARMACY_STAFF, pharmacyId, List.of());
    stream.open(stockless);
    stream.created(item(pharmacyId, InboxRules.STOCK_LOW));

    fire(emitter, "timeoutCallback");
    SseEmitter failing = stream.open(owner);
    fireError(failing);
    SseEmitter done = stream.open(owner);
    fire(done, "completionCallback");
    stream.heartbeat();
    stream.created(item);
  }

  @Test
  void dropsABrokenEmitterAndIgnoresABadPayload() throws Exception {
    ObjectMapper json = mock(ObjectMapper.class);
    when(json.writeValueAsString(any())).thenThrow(new JsonProcessingException("bad") {});
    PharmacyInboxStream stream = new PharmacyInboxStream(json);
    UUID pharmacyId = UUID.randomUUID();
    stream.open(principal(AccountKind.PHARMACY_OWNER, pharmacyId, List.of()));
    stream.created(item(pharmacyId, InboxRules.ORDER_NEW));

    PharmacyInboxStream broken =
        new PharmacyInboxStream(new ObjectMapper()) {
          @Override
          SseEmitter createEmitter() {
            return new SseEmitter() {
              private int sends;

              @Override
              public void send(SseEventBuilder builder) throws IOException {
                if (sends++ == 0) {
                  return;
                }
                throw new IOException("closed");
              }
            };
          }
        };
    broken.open(principal(AccountKind.PHARMACY_OWNER, pharmacyId, List.of()));
    broken.created(item(pharmacyId, InboxRules.ORDER_NEW));
    broken.open(principal(AccountKind.PHARMACY_OWNER, pharmacyId, List.of()));
    broken.heartbeat();

    PharmacyInboxStream closed =
        new PharmacyInboxStream(new ObjectMapper()) {
          @Override
          SseEmitter createEmitter() {
            return new SseEmitter() {
              @Override
              public void send(SseEventBuilder builder) throws IOException {
                throw new IOException("closed");
              }
            };
          }
        };
    assertThat(closed.open(principal(AccountKind.PHARMACY_OWNER, pharmacyId, List.of())))
        .isNotNull();
    closed.heartbeat();
  }

  private static void fire(SseEmitter emitter, String field) throws Exception {
    Field callback = ResponseBodyEmitter.class.getDeclaredField(field);
    callback.setAccessible(true);
    Runnable handler = (Runnable) callback.get(emitter);
    handler.run();
  }

  @SuppressWarnings("unchecked")
  private static void fireError(SseEmitter emitter) throws Exception {
    Field callback = ResponseBodyEmitter.class.getDeclaredField("errorCallback");
    callback.setAccessible(true);
    Consumer<Throwable> handler = (Consumer<Throwable>) callback.get(emitter);
    handler.accept(new IOException("gone"));
  }

  private static Principal principal(AccountKind kind, UUID pharmacyId, List<String> permissions) {
    return new Principal(
        UUID.randomUUID(), kind, pharmacyId, false, false, "approved", permissions, List.of());
  }

  private static InboxItem item(UUID pharmacyId, String type) {
    return new InboxItem(
        UUID.randomUUID(),
        pharmacyId,
        type,
        "New order to accept",
        "Asha",
        UUID.randomUUID().toString(),
        "/online-orders/1",
        Instant.parse("2026-12-21T04:00:00Z"));
  }
}
