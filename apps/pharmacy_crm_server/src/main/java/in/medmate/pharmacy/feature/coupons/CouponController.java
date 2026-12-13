package in.medmate.pharmacy.feature.coupons;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.coupons.CouponService.BannerUpload;
import in.medmate.pharmacy.application.coupons.CouponService.CustomerList;
import in.medmate.pharmacy.application.coupons.CouponService.PharmacyBody;
import in.medmate.pharmacy.application.coupons.CouponService.PharmacyList;
import in.medmate.pharmacy.application.coupons.CouponService.PlatformBody;
import in.medmate.pharmacy.application.coupons.CouponService.PlatformPage;
import in.medmate.pharmacy.application.coupons.CouponService.Preview;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class CouponController {

  private final CouponService coupons;

  public CouponController(CouponService coupons) {
    this.coupons = coupons;
  }

  @GetMapping("/api/v1/coupons")
  public ResponseEntity<ApiResponse<PlatformPage>> list(
      @RequestParam(required = false) String page, @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.listPlatform(page, size)));
  }

  @GetMapping("/api/v1/coupons/{id}")
  public ResponseEntity<ApiResponse<PlatformBody>> get(@PathVariable UUID id) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.getPlatform(id)));
  }

  @PostMapping(value = "/api/v1/coupons", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<PlatformBody>> create(
      @RequestPart(value = "coupon", required = false) JsonNode coupon,
      @RequestPart(value = "banner", required = false) MultipartFile banner) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(coupons.createPlatform(coupon, upload(banner))));
  }

  @PutMapping(value = "/api/v1/coupons/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<PlatformBody>> update(
      @PathVariable UUID id,
      @RequestPart(value = "coupon", required = false) JsonNode coupon,
      @RequestPart(value = "banner", required = false) MultipartFile banner) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.updatePlatform(id, coupon, upload(banner))));
  }

  @GetMapping("/pharmacy/coupons")
  public ResponseEntity<ApiResponse<PharmacyList>> pharmacyList() {
    return ResponseEntity.ok(ApiResponse.ok(coupons.listPharmacy()));
  }

  @PostMapping(value = "/pharmacy/coupons", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<PharmacyBody>> pharmacyCreate(
      @RequestPart(value = "coupon", required = false) JsonNode coupon,
      @RequestPart(value = "banner", required = false) MultipartFile banner) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(coupons.createPharmacy(coupon, upload(banner))));
  }

  @PatchMapping(value = "/pharmacy/coupons/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<PharmacyBody>> pharmacyUpdate(
      @PathVariable UUID id,
      @RequestPart(value = "coupon", required = false) JsonNode coupon,
      @RequestPart(value = "banner", required = false) MultipartFile banner) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.updatePharmacy(id, coupon, upload(banner))));
  }

  @GetMapping("/api/v1/customer/pharmacies/{id}/coupons")
  public ResponseEntity<ApiResponse<CustomerList>> customerList(@PathVariable String id) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.listForCustomer(id)));
  }

  @PostMapping("/api/v1/customer/coupons/preview")
  public ResponseEntity<ApiResponse<Preview>> preview(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(coupons.preview(body)));
  }

  private static BannerUpload upload(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    try {
      return new BannerUpload(file.getContentType(), file.getBytes());
    } catch (IOException exception) {
      throw ApiException.badRequest("Banner must be an image");
    }
  }
}
