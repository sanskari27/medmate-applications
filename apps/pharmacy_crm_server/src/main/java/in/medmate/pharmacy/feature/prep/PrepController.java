package in.medmate.pharmacy.feature.prep;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.prep.PrepService;
import in.medmate.pharmacy.application.prep.PrepService.Created;
import in.medmate.pharmacy.application.prep.PrepService.ExportFile;
import in.medmate.pharmacy.application.prep.PrepService.Sheet;
import in.medmate.pharmacy.application.prep.PrepService.SheetList;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PrepController {

  private final PrepService prep;

  public PrepController(PrepService prep) {
    this.prep = prep;
  }

  @PostMapping("/api/v1/inventory-prep")
  public ResponseEntity<ApiResponse<Created>> create(@RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(prep.create(body)));
  }

  @GetMapping("/api/v1/inventory-prep")
  public ResponseEntity<ApiResponse<SheetList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(prep.list()));
  }

  @GetMapping("/api/v1/inventory-prep/{id}")
  public ResponseEntity<ApiResponse<Sheet>> get(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(prep.get(id)));
  }

  @PatchMapping("/api/v1/inventory-prep/{id}")
  public ResponseEntity<ApiResponse<Created>> rename(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(prep.rename(id, body)));
  }

  @PutMapping("/api/v1/inventory-prep/{id}/lines")
  public ResponseEntity<ApiResponse<Sheet>> replace(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(prep.replace(id, body)));
  }

  @DeleteMapping("/api/v1/inventory-prep/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    prep.delete(id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping(value = "/api/v1/inventory-prep/{id}/export", produces = "text/csv")
  public ResponseEntity<String> export(@PathVariable UUID id) {
    ExportFile file = prep.export(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
        .body(file.body());
  }
}
