package in.medmate.pharmacy.feature.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.riders.RiderAdminService;
import in.medmate.pharmacy.application.riders.RiderBankHold;
import in.medmate.pharmacy.application.riders.RiderCashReader;
import in.medmate.pharmacy.application.riders.RiderCashService;
import in.medmate.pharmacy.application.riders.RiderCashouts;
import in.medmate.pharmacy.application.riders.RiderFile;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AdminRiderControllerTest {

  private final RiderAdminService riders = mock(RiderAdminService.class);
  private final RiderCashouts cashouts = mock(RiderCashouts.class);
  private final RiderCashService cash = mock(RiderCashService.class);
  private final RiderCashReader cashReader = mock(RiderCashReader.class);
  private final RiderBankHold hold = mock(RiderBankHold.class);
  private final AdminRiderController controller =
      new AdminRiderController(riders, cashouts, cash, cashReader, hold);

  @Test
  void routesDelegate() throws Exception {
    UUID id = UUID.randomUUID();
    when(riders.document(id, "pan")).thenReturn(new RiderFile(new byte[] {1}, "application/pdf"));
    when(riders.photo(id, id)).thenReturn(new RiderFile(new byte[] {2}, "image/jpeg"));
    var body = new ObjectMapper().readTree("{\"decision\":\"approve\"}");
    var sent = new RiderCashouts.Decision("sent", null, null, null, null);
    assertThat(controller.list("pending", "1", "25").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.detail(id).getBody().success()).isTrue();
    assertThat(controller.review(id, body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.document(id, "pan").getHeaders().getCacheControl()).contains("no-store");
    assertThat(controller.photo(id, id).getBody()).containsExactly(2);
    assertThat(controller.rates().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.askForRates(body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.cashouts("paid", "asha", "2", "20").getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(controller.decide(id, sent).getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(riders).list("pending", "1", "25");
    verify(riders).detail(id);
    verify(riders).review(id, body);
    verify(riders).adminRates();
    verify(riders).askForRates(body);
    verify(cashouts).list("paid", "asha", "2", "20");
    verify(cashouts).decide(id, sent);
  }
}
