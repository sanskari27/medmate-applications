package in.medmate.pharmacy.feature.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import in.medmate.pharmacy.application.billing.BillingService;
import in.medmate.pharmacy.application.billing.BillingService.BillBody;
import in.medmate.pharmacy.application.billing.BillingService.BillList;
import in.medmate.pharmacy.application.billing.BillingService.BillSummary;
import in.medmate.pharmacy.application.billing.BillingService.BillView;
import in.medmate.pharmacy.application.billing.BillingService.CustomerBody;
import in.medmate.pharmacy.application.billing.BillingService.LineView;
import in.medmate.pharmacy.application.billing.BillingService.ReturnBody;
import in.medmate.pharmacy.application.billing.BillingService.ReturnLineView;
import in.medmate.pharmacy.application.billing.BillingService.ReturnView;
import in.medmate.pharmacy.application.crm.PatientService.CounterCustomer;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BillingControllerTest {

  private final BillingService billing = mock(BillingService.class);
  private final BillingController controller = new BillingController(billing);

  @Test
  void routesDelegateAndMoneyStaysAString() throws Exception {
    LineView line =
        new LineView(
            0, "med-a", "Para", null, "B1", "2027-06", 2, 0, "30.00", "30.00", "10.00", 12, "0.00",
            null, null, "60.00", "300490");
    BillView bill =
        new BillView(
            "INV-0001",
            "counter",
            "Ada",
            "9999999999",
            null,
            null,
            "cash",
            null,
            Instant.parse("2026-12-13T04:30:00Z"),
            "60.00",
            "0.00",
            "0.00",
            "60.00",
            "none",
            "0.00",
            "0.00",
            "Ada",
            List.of(line));
    BillSummary summary =
        new BillSummary(
            "sale",
            "INV-0001",
            "Ada",
            "9999999999",
            "cash",
            null,
            "counter",
            Instant.parse("2026-12-13T04:30:00Z"),
            2,
            "60.00");
    ReturnView saleReturn =
        new ReturnView(
            "SRT-001",
            "INV-0001",
            "Ada",
            "9999999999",
            "30.00",
            List.of(new ReturnLineView(0, 0, "med-a", "Para", "B1", 1, "30.00")));
    JsonNode node = new ObjectMapper().readTree("{\"tender\":\"cash\"}");
    when(billing.list(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null))
        .thenReturn(new BillList(List.of(summary), "60.00", "0.00", "60.00", 1, 25, 1));
    when(billing.customer("9999999999"))
        .thenReturn(
            new CustomerBody(new CounterCustomer(true, "9999999999", "Ada", "500.00", "60.00")));
    when(billing.get("INV-0001")).thenReturn(new BillBody(bill));
    when(billing.get("SRT-001")).thenReturn(new BillBody(null, saleReturn));
    when(billing.create("bill-1", node)).thenReturn(new BillBody(bill));
    when(billing.refund("INV-0001", node)).thenReturn(new ReturnBody(saleReturn));

    assertThat(
            controller
                .list(
                    null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null)
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .list(
                    null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null)
                .getBody()
                .success())
        .isTrue();
    assertThat(
            controller
                .list(
                    null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null)
                .getBody()
                .data()
                .bills())
        .containsExactly(summary);
    assertThat(controller.customer("9999999999").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.customer("9999999999").getBody().data().customer().creditLimit())
        .isEqualTo("500.00");
    assertThat(controller.get("INV-0001").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.get("INV-0001").getBody().data().bill().payable()).isEqualTo("60.00");
    assertThat(controller.get("SRT-001").getBody().data().saleReturn().number())
        .isEqualTo("SRT-001");
    assertThat(controller.create("bill-1", node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create("bill-1", node).getBody().data().bill().tender())
        .isEqualTo("cash");
    assertThat(controller.refund("INV-0001", node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.refund("INV-0001", node).getBody().data().saleReturn().number())
        .isEqualTo("SRT-001");

    ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    String json = mapper.writeValueAsString(bill);
    assertThat(json)
        .contains(
            "\"payable\":\"60.00\"",
            "\"tender\":\"cash\"",
            "\"tenderReference\":null",
            "\"hsn\":\"300490\"",
            "\"rate\":\"10.00\"");
    assertThat(
            mapper.writeValueAsString(
                controller
                    .list(
                        null, null, null, null, null, null, null, null, null, null, null, null,
                        null, null)
                    .getBody()
                    .data()))
        .contains(
            "\"type\":\"sale\"",
            "\"items\":2",
            "\"salesThisMonth\":\"60.00\"",
            "\"returnsThisMonth\":\"0.00\"",
            "\"netThisMonth\":\"60.00\"");
    assertThat(mapper.writeValueAsString(saleReturn))
        .contains("\"billPosition\":0", "\"amount\":\"30.00\"");
    assertThat(mapper.writeValueAsString(summary)).contains("\"payable\":\"60.00\"");
  }
}
