package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.approvals.Approvals.Receipt;
import in.medmate.pharmacy.application.identity.OutletService.Download;
import in.medmate.pharmacy.application.identity.PharmacistRegistrations;
import in.medmate.pharmacy.application.identity.RecoveryCodes;
import in.medmate.pharmacy.application.identity.StaffAccess;
import in.medmate.pharmacy.application.identity.StaffPeople;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The people of MedMate and their access. */
@RestController
public class StaffPeopleController {

  public record Create(String phone, String displayName, String email, List<String> subtypes) {}

  public record AdminCreate(String phone, String displayName, String email, String reason) {}

  /** The reason is needed when the roles change. */
  public record Change(String displayName, List<String> subtypes, String reason) {}

  /** The code is one of the list "staff_removal". */
  public record Removal(String reasonCode, String note) {}

  public record Why(String reason) {}

  private final StaffPeople people;
  private final StaffAccess access;
  private final PharmacistRegistrations registrations;
  private final RecoveryCodes codes;

  public StaffPeopleController(
      StaffPeople people,
      StaffAccess access,
      PharmacistRegistrations registrations,
      RecoveryCodes codes) {
    this.people = people;
    this.access = access;
    this.registrations = registrations;
    this.codes = codes;
  }

  @GetMapping("/staff")
  public ResponseEntity<ApiResponse<StaffPeople.Rows>> list(
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String role,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(people.list(state, role, page, size)));
  }

  @PostMapping("/staff")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> create(@RequestBody Create body) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            ApiResponse.ok(
                people.create(body.phone(), body.displayName(), body.email(), body.subtypes())));
  }

  /** Asks for a new admin. Another admin approves it. */
  @PostMapping("/staff/admins")
  public ResponseEntity<ApiResponse<Receipt>> askAdmin(@RequestBody AdminCreate body) {
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(
            ApiResponse.ok(
                access.askAdmin(body.phone(), body.displayName(), body.email(), body.reason())));
  }

  @GetMapping("/staff/{id}")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> person(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(people.person(uuid(id))));
  }

  @PatchMapping("/staff/{id}")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> change(
      @PathVariable String id, @RequestBody Change body) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            people.change(uuid(id), body.displayName(), body.subtypes(), body.reason())));
  }

  @PostMapping("/staff/{id}/phone")
  public ResponseEntity<ApiResponse<StaffPeople.FullNumber>> phone(
      @PathVariable String id, @RequestBody Why body) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(people.number(uuid(id), body.reason())));
  }

  @PostMapping("/staff/requests/{id}/phone")
  public ResponseEntity<ApiResponse<StaffPeople.FullNumber>> askedPhone(
      @PathVariable String id, @RequestBody Why body) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(people.askedNumber(uuid(id), body.reason())));
  }

  @PostMapping("/staff/{id}/disable")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> disable(
      @PathVariable String id, @RequestBody Removal body) {
    access.disable(uuid(id), body.reasonCode(), body.note());
    return person(id);
  }

  @PostMapping("/staff/{id}/removal-request")
  public ResponseEntity<ApiResponse<Receipt>> askRemoval(
      @PathVariable String id, @RequestBody Removal body) {
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(ApiResponse.ok(access.askRemoval(uuid(id), body.reasonCode(), body.note())));
  }

  @PostMapping("/staff/{id}/enable")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> enable(
      @PathVariable String id, @RequestBody Why body) {
    access.enable(uuid(id), body.reason());
    return person(id);
  }

  /** Asks to enable an admin again. Another admin approves it. */
  @PostMapping("/staff/{id}/enable-request")
  public ResponseEntity<ApiResponse<Receipt>> askEnable(
      @PathVariable String id, @RequestBody Why body) {
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .body(ApiResponse.ok(access.askEnable(uuid(id), body.reason())));
  }

  /** No person in the answer: an admin can end the own session with it. */
  @PostMapping("/staff/{id}/sessions/end")
  public ResponseEntity<ApiResponse<Void>> endSessions(
      @PathVariable String id, @RequestBody Why body) {
    access.endSessions(uuid(id), body.reason());
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/staff/{id}/suspend")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> suspend(
      @PathVariable String id, @RequestBody Removal body) {
    access.suspend(uuid(id), body.reasonCode(), body.note());
    return person(id);
  }

  @PostMapping("/staff/{id}/suspend/lift")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> lift(
      @PathVariable String id, @RequestBody Why body) {
    access.lift(uuid(id), body.reason());
    return person(id);
  }

  @PostMapping("/staff/{id}/suspend/confirm")
  public ResponseEntity<ApiResponse<StaffPeople.Person>> confirmSuspension(
      @PathVariable String id) {
    access.confirmSuspension(uuid(id));
    return person(id);
  }

  @PostMapping(value = "/staff/{id}/registration", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<StaffPeople.Person>> register(
      @PathVariable String id,
      @RequestParam(required = false) String number,
      @RequestParam(required = false) String council,
      @RequestParam(required = false) String validUntil,
      @RequestPart(required = false) MultipartFile proof) {
    registrations.record(uuid(id), number, council, validUntil, Uploads.read(proof));
    return person(id);
  }

  @GetMapping("/staff/{id}/registration/proof")
  public ResponseEntity<byte[]> proof(@PathVariable String id) {
    Download file = registrations.proof(uuid(id));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(file.contentType()))
        .body(file.body());
  }

  @GetMapping("/staff/me/recovery-codes")
  public ResponseEntity<ApiResponse<RecoveryCodes.View>> recoveryCodes() {
    return ResponseEntity.ok(ApiResponse.ok(codes.view()));
  }

  @PostMapping("/staff/me/recovery-codes")
  public ResponseEntity<ApiResponse<RecoveryCodes.Fresh>> newRecoveryCodes() {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(ApiResponse.ok(codes.create()));
  }

  private static UUID uuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.badRequest("Must be a valid UUID");
    }
  }
}
