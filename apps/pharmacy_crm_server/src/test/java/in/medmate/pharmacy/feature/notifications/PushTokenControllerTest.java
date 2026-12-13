package in.medmate.pharmacy.feature.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.notifications.PushTokenService;
import in.medmate.pharmacy.shared.security.AccountKind;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PushTokenControllerTest {

  private final PushTokenService tokens = mock(PushTokenService.class);
  private final PushTokenController controller = new PushTokenController(tokens);

  @Test
  void routesDelegateToTheService() throws Exception {
    var body =
        new ObjectMapper().readTree("{\"token\":\"12345678901234567890\",\"platform\":\"ios\"}");
    var saved = controller.saveCustomer(body);
    assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(saved.getBody().success()).isTrue();
    assertThat(controller.deleteCustomer(body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.saveRider(body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.deleteRider(body).getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(tokens).save(AccountKind.CUSTOMER, body);
    verify(tokens).delete(AccountKind.CUSTOMER, body);
    verify(tokens).save(AccountKind.RIDER, body);
    verify(tokens).delete(AccountKind.RIDER, body);
  }
}
