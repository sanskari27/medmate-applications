package in.medmate.pharmacy.feature.identity;

import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.identity.OutletService;
import in.medmate.pharmacy.application.identity.OutletService.ApplicationForm;
import in.medmate.pharmacy.application.identity.OutletService.InvoiceForm;
import in.medmate.pharmacy.application.identity.OutletService.ProfileForm;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class OutletController {

  private final OutletService outlets;
  private final CouponService coupons;

  public OutletController(OutletService outlets, CouponService coupons) {
    this.outlets = outlets;
    this.coupons = coupons;
  }

  @PostMapping(value = "/pharmacy/application", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<OutletService.Verification>> submit(
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String tagline,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) String address,
      @RequestParam(required = false) String city,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String pincode,
      @RequestParam(required = false) Double latitude,
      @RequestParam(required = false) Double longitude,
      @RequestParam(required = false) List<String> businessTypes,
      @RequestParam(required = false) String industry,
      @RequestParam(required = false) String registrationType,
      @RequestParam(required = false) String pharmacyType,
      @RequestParam(required = false) String gstin,
      @RequestParam(required = false) MultipartFile gstCertificate,
      @RequestParam(required = false) String pan,
      @RequestParam(required = false) MultipartFile panCard,
      @RequestParam(required = false) String drugLicenceNo,
      @RequestParam(required = false) MultipartFile drugLicence,
      @RequestParam(required = false) String fssaiNo,
      @RequestParam(required = false) MultipartFile fssaiLicence,
      @RequestParam(required = false) String tradeLicenceNo,
      @RequestParam(required = false) MultipartFile tradeLicence,
      @RequestParam(required = false) Boolean enableTds,
      @RequestParam(required = false) Boolean enableTcs,
      @RequestParam(required = false) String pharmacistName,
      @RequestParam(required = false) MultipartFile pharmacistCertificate,
      @RequestParam(required = false) String invoicePrefix,
      @RequestParam(required = false) MultipartFile signature,
      @RequestParam(required = false) String terms,
      @RequestParam(required = false) Boolean acceptOnlineOrders,
      @RequestParam(required = false) Boolean selfOrderKiosk,
      @RequestParam(required = false) Boolean eInvoicing,
      @RequestParam(required = false) Boolean looseSelling,
      @RequestParam(required = false) Boolean lowStockAlerts,
      @RequestParam(required = false) MultipartFile logo,
      @RequestParam(required = false) String phone,
      @RequestParam(required = false) String openingHours) {
    ApplicationForm form =
        new ApplicationForm(
            name,
            tagline,
            email,
            address,
            city,
            state,
            pincode,
            latitude,
            longitude,
            Uploads.values(businessTypes),
            industry,
            registrationType,
            pharmacyType,
            gstin,
            Uploads.read(gstCertificate),
            pan,
            Uploads.read(panCard),
            drugLicenceNo,
            Uploads.read(drugLicence),
            fssaiNo,
            Uploads.read(fssaiLicence),
            tradeLicenceNo,
            Uploads.read(tradeLicence),
            enableTds,
            enableTcs,
            pharmacistName,
            Uploads.read(pharmacistCertificate),
            invoicePrefix,
            Uploads.read(signature),
            terms,
            acceptOnlineOrders,
            selfOrderKiosk,
            eInvoicing,
            looseSelling,
            lowStockAlerts,
            Uploads.read(logo),
            phone,
            openingHours);
    return ResponseEntity.ok(ApiResponse.ok(outlets.submit(CurrentPrincipal.require(), form)));
  }

  @GetMapping("/pharmacy/application")
  public ResponseEntity<ApiResponse<OutletService.ApplicationDetail>> application() {
    return ResponseEntity.ok(ApiResponse.ok(outlets.application(CurrentPrincipal.require())));
  }

  @GetMapping("/pharmacy/verification")
  public ResponseEntity<ApiResponse<OutletService.Verification>> verification() {
    return ResponseEntity.ok(ApiResponse.ok(outlets.verification(CurrentPrincipal.require())));
  }

  @PostMapping(value = "/pharmacy/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<OutletService.Verification>> profile(
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String tagline,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) String address,
      @RequestParam(required = false) String city,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String pincode,
      @RequestParam(required = false) Double latitude,
      @RequestParam(required = false) Double longitude,
      @RequestParam(required = false) List<String> businessTypes,
      @RequestParam(required = false) String industry,
      @RequestParam(required = false) String registrationType,
      @RequestParam(required = false) String gstin,
      @RequestParam(required = false) MultipartFile gstCertificate,
      @RequestParam(required = false) String pan,
      @RequestParam(required = false) MultipartFile panCard,
      @RequestParam(required = false) String drugLicenceNo,
      @RequestParam(required = false) MultipartFile drugLicence,
      @RequestParam(required = false) String fssaiNo,
      @RequestParam(required = false) MultipartFile fssaiLicence,
      @RequestParam(required = false) String tradeLicenceNo,
      @RequestParam(required = false) MultipartFile tradeLicence,
      @RequestParam(required = false) Boolean enableTds,
      @RequestParam(required = false) Boolean enableTcs,
      @RequestParam(required = false) Boolean eInvoicing,
      @RequestParam(required = false) String pharmacistName,
      @RequestParam(required = false) MultipartFile pharmacistCertificate,
      @RequestParam(required = false) MultipartFile logo,
      @RequestParam(required = false) MultipartFile banner,
      @RequestParam(required = false) String phone,
      @RequestParam(required = false) String openingHours,
      @RequestParam(required = false) String extraDetails,
      @RequestParam(defaultValue = "false") boolean removeLogo,
      @RequestParam(defaultValue = "false") boolean removeBanner) {
    ProfileForm form =
        new ProfileForm(
            name,
            tagline,
            email,
            address,
            city,
            state,
            pincode,
            latitude,
            longitude,
            Uploads.values(businessTypes),
            industry,
            registrationType,
            gstin,
            Uploads.read(gstCertificate),
            pan,
            Uploads.read(panCard),
            drugLicenceNo,
            Uploads.read(drugLicence),
            fssaiNo,
            Uploads.read(fssaiLicence),
            tradeLicenceNo,
            Uploads.read(tradeLicence),
            enableTds,
            enableTcs,
            eInvoicing,
            pharmacistName,
            Uploads.read(pharmacistCertificate),
            Uploads.read(logo),
            Uploads.read(banner),
            phone,
            openingHours,
            extraDetails,
            removeLogo,
            removeBanner);
    return ResponseEntity.ok(
        ApiResponse.ok(outlets.updateProfile(CurrentPrincipal.require(), form)));
  }

  @GetMapping("/pharmacy/invoice-settings")
  public ResponseEntity<ApiResponse<OutletService.InvoiceView>> invoice() {
    return ResponseEntity.ok(ApiResponse.ok(outlets.invoice(CurrentPrincipal.require())));
  }

  @PostMapping(value = "/pharmacy/invoice-settings", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<OutletService.InvoiceSaved>> saveInvoice(
      @RequestParam(required = false) String template,
      @RequestParam(required = false) String accent,
      @RequestParam(required = false) String title,
      @RequestParam(required = false) String prefix,
      @RequestParam(required = false) String signatory,
      @RequestParam(required = false) String bankLine,
      @RequestParam(required = false) Boolean showBank,
      @RequestParam(required = false) String terms,
      @RequestParam(required = false) Boolean showLogo,
      @RequestParam(required = false) Boolean showStamp,
      @RequestParam(required = false) MultipartFile logo,
      @RequestParam(required = false) MultipartFile signature) {
    InvoiceForm form =
        new InvoiceForm(
            template,
            accent,
            title,
            prefix,
            signatory,
            bankLine,
            showBank,
            terms,
            showLogo,
            showStamp,
            Uploads.read(logo),
            Uploads.read(signature));
    return ResponseEntity.ok(
        ApiResponse.ok(outlets.updateInvoice(CurrentPrincipal.require(), form)));
  }

  @GetMapping("/pharmacies/{pharmacyId}/documents/{slot}")
  public ResponseEntity<byte[]> document(
      @PathVariable String pharmacyId, @PathVariable String slot) {
    UUID id = parse(pharmacyId);
    CouponService.BannerFile banner = coupons.bannerFile(id, slot);
    if (banner != null) {
      return inline(banner.body(), banner.contentType());
    }
    OutletService.Download download = outlets.download(CurrentPrincipal.require(), id, slot);
    return inline(download.body(), download.contentType());
  }

  private static ResponseEntity<byte[]> inline(byte[] body, String contentType) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(contentType))
        .cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
        .body(body);
  }

  private static UUID parse(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.badRequest("Must be a valid UUID");
    }
  }
}
