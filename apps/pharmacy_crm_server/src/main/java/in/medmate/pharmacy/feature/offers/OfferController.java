package in.medmate.pharmacy.feature.offers;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.offers.OfferService;
import in.medmate.pharmacy.application.offers.OfferService.OfferBody;
import in.medmate.pharmacy.application.offers.OfferService.OfferList;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OfferController {

  private final OfferService offers;

  public OfferController(OfferService offers) {
    this.offers = offers;
  }

  @GetMapping("/pharmacy/offers")
  public ResponseEntity<ApiResponse<OfferList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(offers.list()));
  }

  @GetMapping(value = "/pharmacy/offers/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String q, @RequestParam(required = false) String status) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(offers.export(q, status));
  }

  @PostMapping("/pharmacy/offers")
  public ResponseEntity<ApiResponse<OfferBody>> create(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(offers.create(body)));
  }

  @PatchMapping("/pharmacy/offers/{code}")
  public ResponseEntity<ApiResponse<OfferBody>> update(
      @PathVariable String code, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(offers.update(code, body)));
  }

  @DeleteMapping("/pharmacy/offers/{code}")
  public ResponseEntity<Void> delete(@PathVariable String code) {
    offers.delete(code);
    return ResponseEntity.noContent().build();
  }
}
