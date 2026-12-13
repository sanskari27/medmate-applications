package in.medmate.pharmacy.feature.prescriptions;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.RequestDetail;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.RequestList;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.UploadDetail;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.UploadList;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class PrescriptionController {

  private final PrescriptionService prescriptions;

  public PrescriptionController(PrescriptionService prescriptions) {
    this.prescriptions = prescriptions;
  }

  @PostMapping(
      value = "/api/v1/customer/prescription-uploads",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<UploadDetail>> upload(
      @RequestPart(value = "file", required = false) MultipartFile file) {
    byte[] body = bytes(file);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(prescriptions.upload(body, file.getOriginalFilename())));
  }

  @GetMapping("/api/v1/customer/prescription-uploads")
  public ResponseEntity<ApiResponse<UploadList>> ownUploads() {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.listOwnUploads()));
  }

  @GetMapping("/api/v1/customer/prescription-uploads/{id}")
  public ResponseEntity<ApiResponse<UploadDetail>> ownUpload(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.ownUpload(id)));
  }

  @GetMapping("/api/v1/customer/prescription-uploads/{id}/file")
  public ResponseEntity<byte[]> ownFile(@PathVariable UUID id) {
    return open(id);
  }

  @PostMapping("/api/v1/customer/prescription-uploads/{id}/cart")
  public ResponseEntity<ApiResponse<Cart>> addUpload(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.addUpload(id)));
  }

  @GetMapping("/api/v1/prescription-uploads")
  public ResponseEntity<ApiResponse<UploadList>> uploads(
      @RequestParam(required = false) String status) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.listUploads(status)));
  }

  @GetMapping("/api/v1/prescription-uploads/{id}/file")
  public ResponseEntity<byte[]> file(@PathVariable UUID id) {
    return open(id);
  }

  @PostMapping("/api/v1/prescription-uploads/{id}/decision")
  public ResponseEntity<ApiResponse<UploadDetail>> decideUpload(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.decideUpload(id, body)));
  }

  @PostMapping("/api/v1/customer/medicine-requests")
  public ResponseEntity<ApiResponse<RequestDetail>> createRequest(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(prescriptions.createRequest(body)));
  }

  @GetMapping("/api/v1/customer/medicine-requests")
  public ResponseEntity<ApiResponse<RequestList>> ownRequests() {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.listOwnRequests()));
  }

  @PostMapping("/api/v1/customer/medicine-requests/{id}/cancel")
  public ResponseEntity<ApiResponse<RequestDetail>> cancel(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.cancelRequest(id)));
  }

  @PostMapping("/api/v1/customer/medicine-requests/{id}/cart")
  public ResponseEntity<ApiResponse<Cart>> addRequest(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.addRequest(id)));
  }

  @GetMapping("/api/v1/medicine-requests")
  public ResponseEntity<ApiResponse<RequestList>> requests(
      @RequestParam(required = false) String status) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.listRequests(status)));
  }

  @PostMapping("/api/v1/medicine-requests/{id}/decision")
  public ResponseEntity<ApiResponse<RequestDetail>> decideRequest(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(prescriptions.decideRequest(id, body)));
  }

  private ResponseEntity<byte[]> open(UUID id) {
    FileDownload file = prescriptions.file(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(file.body());
  }

  private static byte[] bytes(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw ApiException.badRequest(PrescriptionRules.CHOOSE);
    }
    try {
      return file.getBytes();
    } catch (IOException ex) {
      throw ApiException.badRequest(PrescriptionRules.CHOOSE);
    }
  }
}
