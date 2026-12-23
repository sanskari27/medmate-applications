package in.medmate.pharmacy.feature.expenses;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.expenses.ExpenseService;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpenseBody;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpensePage;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ExpenseController {

  static final String IDEMPOTENCY_KEY = "Idempotency-Key";

  private final ExpenseService expenses;

  public ExpenseController(ExpenseService expenses) {
    this.expenses = expenses;
  }

  @GetMapping("/pharmacy/expenses")
  public ResponseEntity<ApiResponse<ExpensePage>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String q) {
    return ResponseEntity.ok(ApiResponse.ok(expenses.list(page, size, from, to, category, q)));
  }

  @GetMapping(value = "/pharmacy/expenses/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String q) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(expenses.export(from, to, category, q));
  }

  @PostMapping("/pharmacy/expenses")
  public ResponseEntity<ApiResponse<ExpenseBody>> create(
      @RequestHeader(value = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(expenses.create(idempotencyKey, body)));
  }

  @PostMapping("/pharmacy/expenses/{number}/void")
  public ResponseEntity<ApiResponse<ExpenseBody>> cancel(
      @PathVariable String number, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(expenses.cancel(number, body)));
  }
}
