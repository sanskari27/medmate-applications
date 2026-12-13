package in.medmate.pharmacy.feature.distributors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import in.medmate.pharmacy.application.distributors.DistributorService;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorBody;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorCard;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorList;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorView;
import in.medmate.pharmacy.application.distributors.DistributorService.LineView;
import in.medmate.pharmacy.application.distributors.DistributorService.Statement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class DistributorControllerTest {

  private final DistributorService distributors = mock(DistributorService.class);
  private final DistributorController controller = new DistributorController(distributors);

  @Test
  void routesDelegateAndNameWholeRupees() throws Exception {
    DistributorCard card =
        new DistributorCard(
            "DST-001",
            "North Wind",
            null,
            "9000000000",
            null,
            null,
            null,
            null,
            "Bengaluru",
            "Karnataka",
            "30 days credit",
            10000,
            8000,
            true,
            true);
    LineView line =
        new LineView(
            "TXN-001",
            "payment",
            2000,
            null,
            null,
            "upi",
            Instant.parse("2026-05-13T04:30:00Z"),
            8000);
    DistributorView view = new DistributorView(card, List.of(line));
    DistributorBody body = new DistributorBody(view);
    DistributorList list = new DistributorList(List.of(card));
    Statement statement = new Statement(List.of(line), 1, 25, 1, 10000, 0, 2000, 0);
    JsonNode node = new ObjectMapper().readTree("{\"name\":\"North Wind\"}");
    when(distributors.list()).thenReturn(list);
    when(distributors.get("DST-001")).thenReturn(body);
    when(distributors.create(node)).thenReturn(body);
    when(distributors.update("DST-001", node)).thenReturn(body);
    when(distributors.payments("DST-001", "1", "25", "2026-05-01", "2026-05-31"))
        .thenReturn(statement);
    when(distributors.pay("DST-001", "pay-1", node)).thenReturn(body);

    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list().getBody().success()).isTrue();
    assertThat(controller.list().getBody().data()).isEqualTo(list);
    assertThat(controller.one("DST-001").getBody().data()).isEqualTo(body);
    assertThat(controller.create(node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.update("DST-001", node).getBody().data().distributor().id())
        .isEqualTo("DST-001");
    assertThat(
            controller.payments("DST-001", "1", "25", "2026-05-01", "2026-05-31").getBody().data())
        .isEqualTo(statement);
    assertThat(controller.pay("DST-001", "pay-1", node).getStatusCode()).isEqualTo(HttpStatus.OK);

    ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    String listed = mapper.writeValueAsString(card);
    String detail = mapper.writeValueAsString(view);
    assertThat(listed).contains("openingBalanceRupees", "outstandingRupees");
    assertThat(listed).doesNotContain("transactions", "paise");
    assertThat(detail).contains("runningBalanceRupees", "amountRupees");
  }
}
