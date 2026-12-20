package in.medmate.pharmacy.application.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.notifications.ports.InboxStream;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.domain.notifications.PharmacyNotification;
import in.medmate.pharmacy.persistence.notifications.PharmacyNotificationRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class PharmacyInboxServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-21T04:00:00Z");
  private static final UUID PHARMACY = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID OWNER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private static final UUID STAFF = UUID.fromString("00000000-0000-4000-8000-0000000000bb");

  private final PharmacyNotificationRepository notifications =
      mock(PharmacyNotificationRepository.class);
  private final InboxStream stream = mock(InboxStream.class);
  private final PharmacyInboxService inbox =
      new PharmacyInboxService(
          notifications, stream, new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)));

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void skipsADuplicateOpenNotice() {
    when(notifications.existsByPharmacyIdAndDedupeKeyAndClearedAtIsNull(PHARMACY, "order-new:1"))
        .thenReturn(true);
    inbox.record(
        PHARMACY, InboxRules.ORDER_NEW, "New", "Body", "1", "/online-orders/1", "order-new:1");
    verify(notifications, never()).saveAndFlush(any());
    inbox.record(null, InboxRules.ORDER_NEW, "New", "Body", "1", "/x", "k");
    inbox.record(PHARMACY, null, "New", "Body", "1", "/x", "k");
    inbox.record(PHARMACY, InboxRules.ORDER_NEW, "New", "Body", "1", "/x", null);
  }

  @Test
  void recordsAndIgnoresARace() {
    when(notifications.existsByPharmacyIdAndDedupeKeyAndClearedAtIsNull(PHARMACY, "k"))
        .thenReturn(false);
    when(notifications.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    inbox.record(PHARMACY, InboxRules.ORDER_NEW, "New", "Body", "1", "/x", "k");
    verify(stream).created(any());

    when(notifications.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
    inbox.record(PHARMACY, InboxRules.ORDER_NEW, "New", "Body", "1", "/x", "k2");
  }

  @Test
  void listsAndClearsByViewer() {
    PharmacyNotification order = row(InboxRules.ORDER_NEW, "order-new:1");
    PharmacyNotification support = row(InboxRules.SUPPORT_REPLY, "support-reply:1");
    when(notifications.findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(PHARMACY))
        .thenReturn(List.of(order, support));

    CurrentPrincipal.set(owner());
    assertThat(inbox.list().notifications()).hasSize(2);

    CurrentPrincipal.set(staff(List.of("online-orders:read")));
    assertThat(inbox.list().notifications())
        .extracting(InboxItem::type)
        .containsExactly(InboxRules.ORDER_NEW);

    when(notifications.findByIdAndPharmacyIdAndClearedAtIsNull(support.getId(), PHARMACY))
        .thenReturn(Optional.of(support));
    assertThatThrownBy(() -> inbox.clear(support.getId()))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getStatus())
        .isEqualTo(HttpStatus.NOT_FOUND);

    when(notifications.findByIdAndPharmacyIdAndClearedAtIsNull(order.getId(), PHARMACY))
        .thenReturn(Optional.of(order));
    inbox.clear(order.getId());
    assertThat(order.getClearedAt()).isEqualTo(NOW);
    assertThat(order.getDedupeKey()).isEqualTo("order-new:1");

    when(notifications.findByIdAndPharmacyIdAndClearedAtIsNull(order.getId(), PHARMACY))
        .thenReturn(Optional.empty());
    assertThatThrownBy(() -> inbox.clear(order.getId())).isInstanceOf(ApiException.class);
  }

  @Test
  void staffClearAllLeavesSupportRows() {
    PharmacyNotification order = row(InboxRules.ORDER_NEW, "order-new:1");
    PharmacyNotification support = row(InboxRules.SUPPORT_REPLY, "support-reply:1");
    when(notifications.findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(PHARMACY))
        .thenReturn(List.of(order, support), List.of(support));
    CurrentPrincipal.set(staff(List.of("online-orders:read")));
    inbox.clearAll();
    assertThat(order.getClearedAt()).isEqualTo(NOW);
    assertThat(support.getClearedAt()).isNull();
    verify(stream).cleared(PHARMACY, List.of(order.getId()), false);
  }

  @Test
  void ownerClearAllMarksTheInboxEmpty() {
    PharmacyNotification order = row(InboxRules.ORDER_NEW, "order-new:1");
    when(notifications.findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(PHARMACY))
        .thenReturn(List.of(order), List.of());
    CurrentPrincipal.set(owner());
    inbox.clearAll();
    verify(stream).cleared(PHARMACY, List.of(order.getId()), true);
  }

  @Test
  void opensTheStreamForAMember() {
    CurrentPrincipal.set(owner());
    SseEmitter emitter = new SseEmitter();
    when(stream.open(any())).thenReturn(emitter);
    assertThat(inbox.open()).isSameAs(emitter);
  }

  @Test
  void rejectsACustomer() {
    CurrentPrincipal.set(
        new Principal(OWNER, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
    assertThatThrownBy(inbox::list).isInstanceOf(ApiException.class);
  }

  private static PharmacyNotification row(String type, String key) {
    return PharmacyNotification.open(PHARMACY, type, "Title", "Body", "1", "/x", key, NOW);
  }

  private static Principal owner() {
    return new Principal(
        OWNER,
        AccountKind.PHARMACY_OWNER,
        PHARMACY,
        false,
        false,
        "approved",
        List.of(),
        List.of());
  }

  private static Principal staff(List<String> permissions) {
    return new Principal(
        STAFF,
        AccountKind.PHARMACY_STAFF,
        PHARMACY,
        false,
        false,
        "approved",
        permissions,
        List.of());
  }
}
