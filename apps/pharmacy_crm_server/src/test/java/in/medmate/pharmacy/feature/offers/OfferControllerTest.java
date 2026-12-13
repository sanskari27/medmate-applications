package in.medmate.pharmacy.feature.offers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.offers.OfferService;
import in.medmate.pharmacy.application.offers.OfferService.OfferBody;
import in.medmate.pharmacy.application.offers.OfferService.OfferList;
import in.medmate.pharmacy.application.offers.OfferService.OfferView;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class OfferControllerTest {

  private final OfferService offers = mock(OfferService.class);
  private final OfferController controller = new OfferController(offers);

  @Test
  void routesDelegate() throws Exception {
    OfferView view =
        new OfferView("OFR-001", "Monsoon", "NAMMA25", "pct", "10.00", "all", null, true, 2);
    OfferList page = new OfferList(List.of(view));
    OfferBody body = new OfferBody(view);
    JsonNode node = new ObjectMapper().readTree("{\"value\":\"10.00\"}");
    when(offers.list()).thenReturn(page);
    when(offers.create(node)).thenReturn(body);
    when(offers.update("OFR-001", node)).thenReturn(body);

    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list().getBody().success()).isTrue();
    assertThat(controller.list().getBody().data()).isEqualTo(page);
    assertThat(controller.create(node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create(node).getBody().data().offer().value()).isEqualTo("10.00");
    assertThat(controller.create(node).getBody().data().offer().code()).isEqualTo("NAMMA25");
    assertThat(controller.update("OFR-001", node).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.update("OFR-001", node).getBody().data().offer().id())
        .isEqualTo("OFR-001");
    var deleted = controller.delete("OFR-001");
    assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(deleted.getBody()).isNull();
    verify(offers).delete("OFR-001");

    String json = new ObjectMapper().writeValueAsString(view);
    assertThat(json).contains("\"value\":\"10.00\"", "\"id\":\"OFR-001\"", "\"target\":null");
  }
}
