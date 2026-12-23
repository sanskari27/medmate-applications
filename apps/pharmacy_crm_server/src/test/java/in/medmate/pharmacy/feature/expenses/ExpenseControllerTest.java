package in.medmate.pharmacy.feature.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import in.medmate.pharmacy.application.expenses.ExpenseService;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpenseBody;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpensePage;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpenseRow;
import in.medmate.pharmacy.application.expenses.ExpenseService.Summary;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ExpenseControllerTest {

  private final ExpenseService expenses = mock(ExpenseService.class);
  private final ExpenseController controller = new ExpenseController(expenses);

  @Test
  void routesDelegateAndExportIsCsv() throws Exception {
    ExpenseRow row =
        new ExpenseRow(
            "EXP-1001",
            LocalDate.of(2026, 11, 13),
            "Example Vendor",
            "Rent Expense",
            "cash",
            "118.00",
            18,
            null,
            null);
    ExpensePage page =
        new ExpensePage(
            List.of(row), new Summary(1, "118.00", "18.00"), List.of("Rent Expense"), 1, 25, 1);
    ExpenseBody body = new ExpenseBody(row);
    String csv =
        "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note,voidReason\n"
            + "EXP-1001,2026-11-13,Example Vendor,Rent Expense,cash,118.00,18,18.00,,\n";
    JsonNode node = new ObjectMapper().readTree("{\"amount\":\"118.00\"}");
    when(expenses.list("1", "25", "2026-11-01", "2026-11-13", "Rent Expense", "vendor"))
        .thenReturn(page);
    when(expenses.export("2026-11-01", "2026-11-13", "Rent Expense", "vendor")).thenReturn(csv);
    when(expenses.create("exp-1", node)).thenReturn(body);

    assertThat(
            controller
                .list("1", "25", "2026-11-01", "2026-11-13", "Rent Expense", "vendor")
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .list("1", "25", "2026-11-01", "2026-11-13", "Rent Expense", "vendor")
                .getBody()
                .success())
        .isTrue();
    assertThat(
            controller
                .list("1", "25", "2026-11-01", "2026-11-13", "Rent Expense", "vendor")
                .getBody()
                .data())
        .isEqualTo(page);
    var exported = controller.export("2026-11-01", "2026-11-13", "Rent Expense", "vendor");
    assertThat(exported.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(exported.getHeaders().getContentType().toString()).contains("text/csv");
    assertThat(exported.getBody()).isEqualTo(csv).doesNotContain("{");
    assertThat(controller.create("exp-1", node).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create("exp-1", node).getBody().data().expense().amount())
        .isEqualTo("118.00");

    ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    String json = mapper.writeValueAsString(row);
    assertThat(json).contains("\"amount\":\"118.00\"", "\"gst\":18", "\"note\":null");
  }
}
