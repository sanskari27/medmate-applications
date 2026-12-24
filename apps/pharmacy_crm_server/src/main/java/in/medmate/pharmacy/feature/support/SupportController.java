package in.medmate.pharmacy.feature.support;

import in.medmate.pharmacy.application.support.SupportService;
import in.medmate.pharmacy.application.support.SupportService.CaseDetail;
import in.medmate.pharmacy.application.support.SupportService.CasePage;
import in.medmate.pharmacy.application.support.SupportService.FaqView;
import in.medmate.pharmacy.application.support.SupportService.MessageView;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SupportController {

  private final SupportService support;

  public SupportController(SupportService support) {
    this.support = support;
  }

  @GetMapping("/api/v1/support/faqs")
  public ResponseEntity<ApiResponse<List<FaqView>>> faqs() {
    return ResponseEntity.ok(ApiResponse.ok(support.faqs()));
  }

  @PostMapping("/api/v1/support/faqs")
  public ResponseEntity<ApiResponse<FaqView>> createFaq(
      @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(support.createFaq(body)));
  }

  @PatchMapping("/api/v1/support/faqs/{id}")
  public ResponseEntity<ApiResponse<FaqView>> updateFaq(
      @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(support.updateFaq(id, body)));
  }

  @PostMapping("/api/v1/support/faqs/order")
  public ResponseEntity<ApiResponse<List<FaqView>>> reorder(
      @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(support.reorder(body)));
  }

  @PostMapping("/api/v1/support/cases")
  public ResponseEntity<ApiResponse<CaseDetail>> create(
      @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(support.create(body)));
  }

  @GetMapping("/api/v1/support/cases")
  public ResponseEntity<ApiResponse<CasePage>> list(
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size,
      @RequestParam(required = false) String status) {
    return ResponseEntity.ok(ApiResponse.ok(support.list(page, size, status)));
  }

  @GetMapping("/api/v1/support/cases/{id}")
  public ResponseEntity<ApiResponse<CaseDetail>> one(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(support.get(id)));
  }

  @PostMapping(
      value = "/api/v1/support/cases/{id}/messages",
      consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<MessageView>> reply(
      @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
    return ResponseEntity.ok(ApiResponse.ok(support.reply(id, body)));
  }

  @PostMapping(
      value = "/api/v1/support/cases/{id}/messages",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<MessageView>> replyFile(
      @PathVariable UUID id,
      @RequestParam(value = "text", required = false) String text,
      @RequestParam(value = "image", required = false) MultipartFile image) {
    return ResponseEntity.ok(ApiResponse.ok(support.reply(id, text, image)));
  }

  @PostMapping("/api/v1/support/cases/{id}/claim")
  public ResponseEntity<ApiResponse<CaseDetail>> claim(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(support.claim(id)));
  }

  @PostMapping("/api/v1/support/cases/{id}/resolve")
  public ResponseEntity<ApiResponse<CaseDetail>> resolve(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(support.resolve(id)));
  }

  @GetMapping("/api/v1/support/messages/{messageId}/image")
  public ResponseEntity<byte[]> image(@PathVariable UUID messageId) {
    SupportService.ImageFile image = support.image(messageId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(image.contentType()))
        .body(image.body());
  }
}
