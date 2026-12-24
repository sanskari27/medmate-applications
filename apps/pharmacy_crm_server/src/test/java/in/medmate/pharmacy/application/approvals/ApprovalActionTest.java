package in.medmate.pharmacy.application.approvals;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApprovalActionTest {

  @Test
  void aNewPaymentCannotForgetWhatCounts() {
    ApprovalAction action = mock(ApprovalAction.class, CALLS_REAL_METHODS);
    doReturn("gift.pay").when(action).type();
    assertThatThrownBy(() -> action.counted(UUID.randomUUID(), Instant.EPOCH))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("gift.pay");
  }
}
