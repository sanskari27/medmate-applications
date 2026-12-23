package in.medmate.pharmacy.feature.reports;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.reports.ReportService;
import in.medmate.pharmacy.application.reports.ReportSheet;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {

  private final ReportService reports;

  public ReportController(ReportService reports) {
    this.reports = reports;
  }

  @PostMapping("/pharmacy/opening-cash")
  public ResponseEntity<ApiResponse<Void>> countCash(@RequestBody(required = false) JsonNode body) {
    reports.countCash(body);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @GetMapping("/pharmacy/reports/{id}")
  public ResponseEntity<ApiResponse<ReportSheet>> read(
      @PathVariable String id,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String channel,
      @RequestParam(required = false) String tender,
      @RequestParam(required = false) String productId,
      @RequestParam(required = false) String party) {
    return ResponseEntity.ok(
        ApiResponse.ok(reports.read(id, from, to, channel, tender, productId, party)));
  }

  @GetMapping(value = "/pharmacy/reports/{id}/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @PathVariable String id,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String channel,
      @RequestParam(required = false) String tender,
      @RequestParam(required = false) String productId,
      @RequestParam(required = false) String party) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + id + ".csv\"")
        .body(reports.export(id, from, to, channel, tender, productId, party));
  }
}
