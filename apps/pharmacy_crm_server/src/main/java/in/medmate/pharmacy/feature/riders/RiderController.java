package in.medmate.pharmacy.feature.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.riders.RiderAdminService;
import in.medmate.pharmacy.application.riders.RiderAdminService.Rates;
import in.medmate.pharmacy.application.riders.RiderCashService;
import in.medmate.pharmacy.application.riders.RiderCashService.Cash;
import in.medmate.pharmacy.application.riders.RiderFile;
import in.medmate.pharmacy.application.riders.RiderForm;
import in.medmate.pharmacy.application.riders.RiderForm.Named;
import in.medmate.pharmacy.application.riders.RiderProfileService;
import in.medmate.pharmacy.application.riders.RiderProfileService.Ping;
import in.medmate.pharmacy.application.riders.RiderProfileService.Presence;
import in.medmate.pharmacy.application.riders.RiderProfileService.Profile;
import in.medmate.pharmacy.application.riders.RiderWalletService;
import in.medmate.pharmacy.application.riders.RiderWalletService.Cashout;
import in.medmate.pharmacy.application.riders.RiderWalletService.Ledger;
import in.medmate.pharmacy.application.riders.RiderWalletService.Wallet;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class RiderController {

  private final RiderProfileService profiles;
  private final RiderWalletService wallets;
  private final RiderCashService cash;
  private final RiderAdminService admin;

  public RiderController(
      RiderProfileService profiles,
      RiderWalletService wallets,
      RiderCashService cash,
      RiderAdminService admin) {
    this.profiles = profiles;
    this.wallets = wallets;
    this.cash = cash;
    this.admin = admin;
  }

  @GetMapping("/api/v1/rider/profile")
  public ResponseEntity<ApiResponse<Profile>> profile() {
    return ResponseEntity.ok(ApiResponse.ok(profiles.view()));
  }

  @PutMapping(value = "/api/v1/rider/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<Profile>> save(
      @RequestParam(required = false) String partnerType,
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String whatsappNumber,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) String aadhaarNumber,
      @RequestParam(required = false) String panNumber,
      @RequestParam(required = false) String drivingLicenceNumber,
      @RequestParam(required = false) String registrationCertificateNumber,
      @RequestParam(required = false) String dateOfBirth,
      @RequestParam(required = false) String emergencyPhone,
      @RequestParam(required = false) String referralCode,
      @RequestParam(required = false) String policeConsent,
      @RequestParam(required = false) String payoutKind,
      @RequestParam(required = false) String accountHolder,
      @RequestParam(required = false) String accountNumber,
      @RequestParam(required = false) String ifsc,
      @RequestParam(required = false) String upiId,
      @RequestParam(required = false) String payoutAccepted,
      @RequestParam(required = false) MultipartFile aadhaarDocument,
      @RequestParam(required = false) MultipartFile panDocument,
      @RequestParam(required = false) MultipartFile drivingLicenceDocument,
      @RequestParam(required = false) MultipartFile registrationCertificateDocument,
      @RequestParam(required = false) MultipartFile insuranceDocument,
      @RequestParam(required = false) List<MultipartFile> photos,
      @RequestParam(required = false) List<String> photoLatitudes,
      @RequestParam(required = false) List<String> photoLongitudes) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            profiles.save(
                form(
                    partnerType,
                    name,
                    whatsappNumber,
                    email,
                    aadhaarNumber,
                    panNumber,
                    drivingLicenceNumber,
                    registrationCertificateNumber,
                    dateOfBirth,
                    emergencyPhone,
                    referralCode,
                    policeConsent,
                    payoutKind,
                    accountHolder,
                    accountNumber,
                    ifsc,
                    upiId,
                    payoutAccepted,
                    aadhaarDocument,
                    panDocument,
                    drivingLicenceDocument,
                    registrationCertificateDocument,
                    insuranceDocument,
                    photos,
                    photoLatitudes,
                    photoLongitudes))));
  }

  @PostMapping("/api/v1/rider/presence")
  public ResponseEntity<ApiResponse<Presence>> presence(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(profiles.presence(body)));
  }

  @GetMapping("/api/v1/rider/documents/{slot}")
  public ResponseEntity<byte[]> document(@PathVariable String slot) {
    return bytes(profiles.document(slot));
  }

  @GetMapping("/api/v1/rider/photos/{photoId}")
  public ResponseEntity<byte[]> photo(@PathVariable UUID photoId) {
    return bytes(profiles.photo(photoId));
  }

  @PostMapping("/api/v1/rider/location")
  public ResponseEntity<ApiResponse<Ping>> location(@RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(profiles.locate(body)));
  }

  @GetMapping("/api/v1/rider/work-rates")
  public ResponseEntity<ApiResponse<Rates>> rates() {
    return ResponseEntity.ok(ApiResponse.ok(admin.riderRates()));
  }

  @GetMapping("/api/v1/rider/wallet")
  public ResponseEntity<ApiResponse<Wallet>> wallet() {
    return ResponseEntity.ok(ApiResponse.ok(wallets.view()));
  }

  @GetMapping("/api/v1/rider/wallet/entries")
  public ResponseEntity<ApiResponse<Ledger>> entries() {
    return ResponseEntity.ok(ApiResponse.ok(wallets.ledger()));
  }

  @GetMapping("/api/v1/rider/cash")
  public ResponseEntity<ApiResponse<Cash>> cash() {
    return ResponseEntity.ok(ApiResponse.ok(cash.mine()));
  }

  @PostMapping("/api/v1/rider/wallet/cashout")
  public ResponseEntity<ApiResponse<Cashout>> cashout(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(wallets.cashout(body)));
  }

  private static RiderForm form(
      String partnerType,
      String name,
      String whatsappNumber,
      String email,
      String aadhaarNumber,
      String panNumber,
      String drivingLicenceNumber,
      String registrationCertificateNumber,
      String dateOfBirth,
      String emergencyPhone,
      String referralCode,
      String policeConsent,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId,
      String payoutAccepted,
      MultipartFile aadhaarDocument,
      MultipartFile panDocument,
      MultipartFile drivingLicenceDocument,
      MultipartFile registrationCertificateDocument,
      MultipartFile insuranceDocument,
      List<MultipartFile> photos,
      List<String> photoLatitudes,
      List<String> photoLongitudes) {
    Map<String, String> text = new LinkedHashMap<>();
    text(text, "partnerType", partnerType);
    text(text, "name", name);
    text(text, "whatsappNumber", whatsappNumber);
    text(text, "email", email);
    text(text, "aadhaarNumber", aadhaarNumber);
    text(text, "panNumber", panNumber);
    text(text, "drivingLicenceNumber", drivingLicenceNumber);
    text(text, "registrationCertificateNumber", registrationCertificateNumber);
    text(text, "dateOfBirth", dateOfBirth);
    text(text, "emergencyPhone", emergencyPhone);
    text(text, "referralCode", referralCode);
    text(text, "policeConsent", policeConsent);
    text(text, "payoutKind", payoutKind);
    text(text, "accountHolder", accountHolder);
    text(text, "accountNumber", accountNumber);
    text(text, "ifsc", ifsc);
    text(text, "upiId", upiId);
    text(text, "payoutAccepted", payoutAccepted);
    Map<String, Named> documents = new LinkedHashMap<>();
    file(documents, "aadhaar", aadhaarDocument);
    file(documents, "pan", panDocument);
    file(documents, "driving_licence", drivingLicenceDocument);
    file(documents, "registration_certificate", registrationCertificateDocument);
    file(documents, "insurance", insuranceDocument);
    return new RiderForm(text, documents, photos(photos), photoLatitudes, photoLongitudes);
  }

  private static void text(Map<String, String> fields, String key, String value) {
    if (value != null) {
      fields.put(key, value);
    }
  }

  private static void file(Map<String, Named> files, String slot, MultipartFile upload) {
    byte[] body = bytes(upload);
    if (body == null) {
      return;
    }
    files.put(slot, new Named(upload.getOriginalFilename(), body));
  }

  private static List<Named> photos(List<MultipartFile> files) {
    if (files == null) {
      return List.of();
    }
    List<Named> named = new ArrayList<>();
    for (MultipartFile file : files) {
      String name = file == null ? null : file.getOriginalFilename();
      named.add(new Named(name, bytes(file)));
    }
    return named;
  }

  private static byte[] bytes(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    try {
      return file.getBytes();
    } catch (IOException ex) {
      throw ApiException.badRequest("File type is not allowed");
    }
  }

  private static ResponseEntity<byte[]> bytes(RiderFile file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .cacheControl(CacheControl.noStore())
        .body(file.body());
  }
}
