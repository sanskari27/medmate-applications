package in.medmate.pharmacy.feature.orders;

import in.medmate.pharmacy.application.payouts.PayoutReader;
import in.medmate.pharmacy.application.payouts.PayoutReader.MyPage;
import in.medmate.pharmacy.application.payouts.PayoutReader.Statement;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What a pharmacy reads about its own payouts. */
@RestController
@RequestMapping("/api/v1/pharmacy/payouts")
public class PayoutController {

  private final PayoutReader payouts;

  public PayoutController(PayoutReader payouts) {
    this.payouts = payouts;
  }

  @GetMapping
  public ResponseEntity<ApiResponse<MyPage>> mine(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(payouts.mine(status, from, to, page, size)));
  }

  @GetMapping("/statement")
  public ResponseEntity<ApiResponse<Statement>> statement(
      @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
    return ResponseEntity.ok(ApiResponse.ok(payouts.myStatement(from, to)));
  }

  @GetMapping(value = "/statement/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(payouts.myStatementCsv(from, to));
  }
}
