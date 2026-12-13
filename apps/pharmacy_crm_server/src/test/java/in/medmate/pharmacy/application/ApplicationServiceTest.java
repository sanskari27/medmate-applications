package in.medmate.pharmacy.application;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.session.SessionService;
import in.medmate.pharmacy.application.system.SystemService;
import in.medmate.pharmacy.feature.session.dto.SessionResponse;
import in.medmate.pharmacy.feature.system.dto.SystemResponse;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ApplicationServiceTest {

  @Test
  void systemAndSessionMapToResponses() {
    assertThat(new SystemService().describe().name()).isEqualTo("pharmacy-crm-server");
    assertThat(SystemResponse.from(new SystemService().describe()).name())
        .isEqualTo("pharmacy-crm-server");
    UUID accountId = UUID.randomUUID();
    var output = new SessionService().current(new Principal(accountId, AccountKind.RIDER, null));
    assertThat(output.accountId()).isEqualTo(accountId);
    assertThat(SessionResponse.from(output).accountId()).isEqualTo(accountId);
  }
}
