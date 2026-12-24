package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.StaffEmailService;
import in.medmate.pharmacy.application.identity.StaffEmailService.View;
import in.medmate.pharmacy.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StaffEmailController {

  public record Address(String email) {}

  public record Code(String code) {}

  private final StaffEmailService emails;

  public StaffEmailController(StaffEmailService emails) {
    this.emails = emails;
  }

  @GetMapping("/staff/me/email")
  public ResponseEntity<ApiResponse<View>> view() {
    return ResponseEntity.ok(ApiResponse.ok(emails.view()));
  }

  @PostMapping("/staff/me/email")
  public ResponseEntity<ApiResponse<View>> ask(@RequestBody Address body) {
    return ResponseEntity.ok(ApiResponse.ok(emails.ask(body.email())));
  }

  @PostMapping("/staff/me/email/confirm")
  public ResponseEntity<ApiResponse<View>> confirm(@RequestBody Code body) {
    return ResponseEntity.ok(ApiResponse.ok(emails.confirm(body.code())));
  }
}
