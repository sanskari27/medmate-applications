package in.medmate.pharmacy.feature.orders;

import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.payouts.PayoutCorrections;
import in.medmate.pharmacy.application.payouts.PayoutHolds;
import in.medmate.pharmacy.application.payouts.PayoutReader;
import in.medmate.pharmacy.application.payouts.PayoutReader.DuePage;
import in.medmate.pharmacy.application.payouts.PayoutReader.OrderDetail;
import in.medmate.pharmacy.application.payouts.PayoutReader.OrderPage;
import in.medmate.pharmacy.application.payouts.PayoutReader.PaymentDetail;
import in.medmate.pharmacy.application.payouts.PayoutReader.PaymentPage;
import in.medmate.pharmacy.application.payouts.PayoutReader.Shop;
import in.medmate.pharmacy.application.payouts.PayoutReader.Statement;
import in.medmate.pharmacy.application.payouts.PharmacyBanks;
import in.medmate.pharmacy.application.payouts.PharmacyBanks.Details;
import in.medmate.pharmacy.application.payouts.PharmacyBanks.FullNumber;
import in.medmate.pharmacy.application.payouts.PharmacyBanks.Proof;
import in.medmate.pharmacy.application.payouts.PharmacyPayments;
import in.medmate.pharmacy.application.payouts.PharmacyPayments.Prepared;
import in.medmate.pharmacy.feature.identity.Uploads;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Payouts for finance and admins. An answer with data after a step is the request to a second
 * person. Without data the step is done.
 */
@RestController
@RequestMapping("/api/v1/admin/payouts")
public class AdminPayoutController {

  /**
   * @param amounts what the person saw for each shop. May be missing
   */
  public record Shops(List<UUID> pharmacyIds, Map<UUID, String> amounts) {}

  public record Why(String reason) {}

  public record Paid(String amount, String reference, String paidOn) {}

  public record Failed(String reasonCode, String note) {}

  public record Stop(UUID payoutId, String reasonCode, String note) {}

  public record Correction(
      UUID payoutId, UUID correctsId, String amount, String reasonCode, String note) {}

  private final PayoutReader reader;
  private final PharmacyPayments payments;
  private final PayoutHolds holds;
  private final PayoutCorrections corrections;
  private final PharmacyBanks banks;

  public AdminPayoutController(
      PayoutReader reader,
      PharmacyPayments payments,
      PayoutHolds holds,
      PayoutCorrections corrections,
      PharmacyBanks banks) {
    this.reader = reader;
    this.payments = payments;
    this.holds = holds;
    this.corrections = corrections;
    this.banks = banks;
  }

  @GetMapping
  public ResponseEntity<ApiResponse<DuePage>> due(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String show,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(reader.due(q, show, page, size)));
  }

  @GetMapping("/orders")
  public ResponseEntity<ApiResponse<OrderPage>> orders(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(
        ApiResponse.ok(reader.orders(pharmacyId, status, from, to, page, size)));
  }

  @GetMapping(value = "/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return csv(reader.ordersCsv(pharmacyId, status, from, to));
  }

  @GetMapping("/payments")
  public ResponseEntity<ApiResponse<PaymentPage>> payments(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String reference,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(
        ApiResponse.ok(reader.payments(pharmacyId, status, reference, from, to, page, size)));
  }

  @GetMapping(value = "/payments/export", produces = "text/csv")
  public ResponseEntity<String> exportPayments(
      @RequestParam(required = false) UUID pharmacyId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String reference,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return csv(reader.paymentsCsv(pharmacyId, status, reference, from, to));
  }

  @GetMapping("/payments/{id}")
  public ResponseEntity<ApiResponse<PaymentDetail>> payment(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(reader.payment(id)));
  }

  @PostMapping("/payments")
  public ResponseEntity<ApiResponse<List<Prepared>>> prepare(@RequestBody Shops body) {
    Map<UUID, String> amounts = body.amounts() == null ? Map.of() : body.amounts();
    return ResponseEntity.ok(ApiResponse.ok(payments.prepare(body.pharmacyIds(), amounts)));
  }

  @PostMapping("/payments/{id}/approval")
  public ResponseEntity<ApiResponse<Receipt>> ask(@PathVariable UUID id, @RequestBody Why body) {
    return ResponseEntity.ok(ApiResponse.ok(payments.askAgain(id, body.reason())));
  }

  @PostMapping("/payments/{id}/withdraw")
  public ResponseEntity<ApiResponse<Void>> withdraw(@PathVariable UUID id, @RequestBody Why body) {
    payments.withdraw(id, body.reason());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/payments/{id}/sent")
  public ResponseEntity<ApiResponse<Void>> sent(@PathVariable UUID id) {
    payments.send(id);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/payments/{id}/paid")
  public ResponseEntity<ApiResponse<Void>> paid(@PathVariable UUID id, @RequestBody Paid body) {
    payments.pay(id, body.amount(), body.reference(), body.paidOn());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/payments/{id}/failed")
  public ResponseEntity<ApiResponse<Receipt>> failed(
      @PathVariable UUID id, @RequestBody Failed body) {
    return ResponseEntity.ok(ApiResponse.ok(payments.fail(id, body.reasonCode(), body.note())));
  }

  @GetMapping("/shops/{pharmacyId}")
  public ResponseEntity<ApiResponse<Shop>> shop(@PathVariable UUID pharmacyId) {
    return ResponseEntity.ok(ApiResponse.ok(reader.shop(pharmacyId)));
  }

  @GetMapping("/shops/{pharmacyId}/orders/{id}")
  public ResponseEntity<ApiResponse<OrderDetail>> order(
      @PathVariable UUID pharmacyId, @PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(reader.order(pharmacyId, id)));
  }

  @GetMapping("/shops/{pharmacyId}/statement")
  public ResponseEntity<ApiResponse<Statement>> statement(
      @PathVariable UUID pharmacyId,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return ResponseEntity.ok(ApiResponse.ok(reader.statement(pharmacyId, from, to)));
  }

  @GetMapping(value = "/shops/{pharmacyId}/statement/export", produces = "text/csv")
  public ResponseEntity<String> exportStatement(
      @PathVariable UUID pharmacyId,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to) {
    return csv(reader.statementCsv(pharmacyId, from, to));
  }

  @PostMapping("/shops/{pharmacyId}/holds")
  public ResponseEntity<ApiResponse<Void>> hold(
      @PathVariable UUID pharmacyId, @RequestBody Stop body) {
    holds.hold(pharmacyId, body.payoutId(), body.reasonCode(), body.note());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/holds/{id}/release")
  public ResponseEntity<ApiResponse<Receipt>> release(
      @PathVariable UUID id, @RequestBody Why body) {
    return ResponseEntity.ok(ApiResponse.ok(holds.release(id, body.reason())));
  }

  @PostMapping("/shops/{pharmacyId}/corrections")
  public ResponseEntity<ApiResponse<Receipt>> correct(
      @PathVariable UUID pharmacyId, @RequestBody Correction body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            corrections.ask(
                pharmacyId,
                body.payoutId(),
                body.correctsId(),
                body.amount(),
                body.reasonCode(),
                body.note())));
  }

  @PostMapping(value = "/shops/{pharmacyId}/bank", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<Void>> bank(
      @PathVariable UUID pharmacyId,
      @RequestParam(required = false) String kind,
      @RequestParam(required = false) String holder,
      @RequestParam(required = false) String number,
      @RequestParam(required = false) String ifsc,
      @RequestPart(required = false) MultipartFile proof) {
    banks.record(pharmacyId, new Details(kind, holder, number, ifsc), Uploads.read(proof));
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/shops/{pharmacyId}/bank/{id}/confirm")
  public ResponseEntity<ApiResponse<Receipt>> confirm(
      @PathVariable UUID pharmacyId, @PathVariable UUID id, @RequestBody Why body) {
    return ResponseEntity.ok(ApiResponse.ok(banks.confirm(pharmacyId, id, body.reason())));
  }

  @PostMapping("/shops/{pharmacyId}/bank/{id}/refuse")
  public ResponseEntity<ApiResponse<Void>> refuse(
      @PathVariable UUID pharmacyId, @PathVariable UUID id, @RequestBody Why body) {
    banks.refuse(pharmacyId, id, body.reason());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/shops/{pharmacyId}/bank/{id}/number")
  public ResponseEntity<ApiResponse<FullNumber>> number(
      @PathVariable UUID pharmacyId, @PathVariable UUID id, @RequestBody Why body) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(banks.number(pharmacyId, id, body.reason())));
  }

  @GetMapping("/shops/{pharmacyId}/bank/{id}/proof")
  public ResponseEntity<byte[]> proof(@PathVariable UUID pharmacyId, @PathVariable UUID id) {
    Proof file = banks.proof(pharmacyId, id);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(file.contentType()))
        .body(file.body());
  }

  private static ResponseEntity<String> csv(String body) {
    return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv")).body(body);
  }
}
