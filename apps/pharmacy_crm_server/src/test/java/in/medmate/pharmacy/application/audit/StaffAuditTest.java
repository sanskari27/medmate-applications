package in.medmate.pharmacy.application.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import in.medmate.pharmacy.persistence.audit.StaffAuditRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class StaffAuditTest {

  private static final Instant NOW = Instant.parse("2026-12-24T05:00:00Z");
  private final StaffAuditRepository rows = mock(StaffAuditRepository.class);
  private final StaffAudit audit =
      new StaffAudit(
          rows,
          mock(AccountRepository.class),
          new AppClock(Clock.fixed(NOW, ZoneOffset.UTC)),
          mock(PlatformTransactionManager.class));

  @AfterEach
  void signOut() {
    CurrentPrincipal.clear();
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  private static void as(AccountKind kind, String... roles) {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(), kind, null, false, false, null, List.of(), List.of(roles)));
  }

  private static AuditEntry stage(String to) {
    return AuditEntry.of("lead.stage", "lead", 1).change("status", "new", to);
  }

  @Test
  void onlyStaffWhoChangeSomethingLeaveARow() {
    for (AccountKind kind :
        List.of(
            AccountKind.PHARMACY_OWNER,
            AccountKind.PHARMACY_STAFF,
            AccountKind.CUSTOMER,
            AccountKind.RIDER)) {
      as(kind);
      audit.write(stage("won"));
    }
    as(AccountKind.PLATFORM_STAFF, "sales", "support");
    audit.write(stage("new"));
    verify(rows, never()).saveAndFlush(any());

    audit.write(stage("won"));
    ArgumentCaptor<StaffAuditRow> saved = ArgumentCaptor.forClass(StaffAuditRow.class);
    verify(rows).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getActorRoles()).isEqualTo("sales,support");
    assertThat(saved.getValue().getAt()).isEqualTo(NOW);
  }

  @Test
  void aCatalogueChangeSaysHowItEnded() {
    as(AccountKind.ADMIN);
    TransactionSynchronizationManager.initSynchronization();
    audit.catalogue(stage("new"));
    assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    audit.catalogue(stage("won"));
    end(TransactionSynchronization.STATUS_COMMITTED);
    end(TransactionSynchronization.STATUS_ROLLED_BACK);
    // Nobody knows how this one ended, so the row stays open.
    end(TransactionSynchronization.STATUS_UNKNOWN);
    ArgumentCaptor<StaffAuditRow> saved = ArgumentCaptor.forClass(StaffAuditRow.class);
    verify(rows, times(3)).saveAndFlush(saved.capture());
    assertThat(saved.getAllValues())
        .extracting(StaffAuditRow::getPhase)
        .containsExactly("started", "done", "failed");

    // The product is already saved, so a failure here must not reach the person.
    when(rows.saveAndFlush(any())).thenThrow(new IllegalStateException("down"));
    end(TransactionSynchronization.STATUS_COMMITTED);
    verify(rows, times(4)).saveAndFlush(any());
  }

  private static void end(int status) {
    TransactionSynchronizationManager.getSynchronizations()
        .forEach(change -> change.afterCompletion(status));
  }

  @Test
  void aCatalogueChangeNeedsATransaction() {
    as(AccountKind.ADMIN);
    assertThatThrownBy(() -> audit.catalogue(stage("won")))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aTimerHasNoRequest() {
    assertThat(new RequestOrigin()).isNotNull();
    assertThat(RequestOrigin.current().networkAddress()).isNull();
  }
}
