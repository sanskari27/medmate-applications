package in.medmate.pharmacy.application.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import in.medmate.pharmacy.domain.privacy.HealthAccess;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class HealthAccessLogTest {

  private final HealthAccessRepository rows = mock(HealthAccessRepository.class);
  private final HealthAccessLog access = new HealthAccessLog(rows, new AppClock(Clock.systemUTC()));
  private final UUID actor = UUID.randomUUID();

  @AfterEach
  void signOut() {
    CurrentPrincipal.clear();
  }

  private void refuse(ApiException refusal) {
    assertThatThrownBy(
            () ->
                access.guard(
                    HealthAccess.PRESCRIPTION,
                    null,
                    "7",
                    "page 1",
                    () -> {
                      throw refusal;
                    }))
        .isSameAs(refusal);
  }

  @Test
  void remembersARefusalOfStaffOnly() {
    CurrentPrincipal.set(new Principal(actor, AccountKind.CUSTOMER, null));
    refuse(ApiException.forbidden("no"));
    CurrentPrincipal.set(new Principal(actor, AccountKind.PLATFORM_STAFF, null));
    refuse(ApiException.notFound("gone"));
    assertThat(access.<String>guard("patient", null, "7", null, () -> "open")).isEqualTo("open");
    verify(rows, never()).save(any());

    refuse(ApiException.forbidden("no"));
    ArgumentCaptor<HealthAccess> saved = ArgumentCaptor.forClass(HealthAccess.class);
    verify(rows).save(saved.capture());
    assertThat(saved.getValue().isRefused()).isTrue();
    assertThat(saved.getValue().getDetail()).isEqualTo("page 1");
  }

  @Test
  void peopleMayReadTheirOwnRecordUnseen() {
    CurrentPrincipal.set(new Principal(actor, AccountKind.CUSTOMER, null));
    access.viewed(HealthAccess.PRESCRIPTION, actor, "7");
    verify(rows, never()).save(any());
    access.viewed(HealthAccess.PRESCRIPTION, UUID.randomUUID(), "7");
    verify(rows).save(any());
  }
}
