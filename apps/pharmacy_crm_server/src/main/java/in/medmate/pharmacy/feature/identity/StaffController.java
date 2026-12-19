package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.identity.AccountViews.StaffView;
import in.medmate.pharmacy.application.identity.StaffService;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StaffController {

  public record PlatformCreate(String phone, String displayName, List<String> subtypes) {}

  public record PlatformPatch(String displayName, List<String> subtypes, Boolean disabled) {}

  public record PharmacyCreate(
      String phone, String displayName, String pin, List<String> permissions) {}

  public record PharmacyPatch(
      String phone, String displayName, String pin, List<String> permissions, Boolean disabled) {}

  private final StaffService staff;

  public StaffController(StaffService staff) {
    this.staff = staff;
  }

  @GetMapping("/staff")
  public ResponseEntity<ApiResponse<List<StaffView>>> platform() {
    return ResponseEntity.ok(ApiResponse.ok(staff.platformStaff(CurrentPrincipal.require())));
  }

  @PostMapping("/staff")
  public ResponseEntity<ApiResponse<StaffView>> createPlatform(@RequestBody PlatformCreate body) {
    StaffView created =
        staff.createPlatformStaff(
            CurrentPrincipal.require(), body.phone(), body.displayName(), body.subtypes());
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
  }

  @PatchMapping("/staff/{id}")
  public ResponseEntity<ApiResponse<StaffView>> updatePlatform(
      @PathVariable String id, @RequestBody PlatformPatch body) {
    StaffView updated =
        staff.updatePlatformStaff(
            CurrentPrincipal.require(),
            uuid(id),
            body.displayName(),
            body.subtypes(),
            body.disabled());
    return ResponseEntity.ok(ApiResponse.ok(updated));
  }

  @GetMapping("/pharmacy/staff")
  public ResponseEntity<ApiResponse<List<StaffView>>> pharmacy() {
    return ResponseEntity.ok(ApiResponse.ok(staff.pharmacyStaff(CurrentPrincipal.require())));
  }

  @GetMapping(value = "/pharmacy/staff/export", produces = "text/csv")
  public ResponseEntity<String> exportPharmacy() {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(staff.exportPharmacyStaff(CurrentPrincipal.require()));
  }

  @PostMapping("/pharmacy/staff")
  public ResponseEntity<ApiResponse<StaffView>> createPharmacy(@RequestBody PharmacyCreate body) {
    StaffView created =
        staff.createPharmacyStaff(
            CurrentPrincipal.require(),
            body.phone(),
            body.displayName(),
            body.pin(),
            body.permissions());
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
  }

  @PatchMapping("/pharmacy/staff/{id}")
  public ResponseEntity<ApiResponse<StaffView>> updatePharmacy(
      @PathVariable String id, @RequestBody PharmacyPatch body) {
    StaffView updated =
        staff.updatePharmacyStaff(
            CurrentPrincipal.require(),
            uuid(id),
            body.phone(),
            body.displayName(),
            body.pin(),
            body.permissions(),
            body.disabled());
    return ResponseEntity.ok(ApiResponse.ok(updated));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.badRequest("Must be a valid UUID");
    }
  }
}
