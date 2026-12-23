package in.medmate.pharmacy.feature.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.customer.AccountErasure;
import in.medmate.pharmacy.application.customer.CustomerAddressService;
import in.medmate.pharmacy.application.customer.CustomerAddressService.AddressBody;
import in.medmate.pharmacy.application.customer.CustomerAddressService.AddressList;
import in.medmate.pharmacy.application.customer.CustomerProfileService;
import in.medmate.pharmacy.application.customer.CustomerProfileService.PartnerBody;
import in.medmate.pharmacy.application.customer.CustomerProfileService.PrivacyBody;
import in.medmate.pharmacy.application.customer.CustomerProfileService.ProfileBody;
import in.medmate.pharmacy.application.customer.CustomerShopService;
import in.medmate.pharmacy.application.customer.CustomerShopService.NearbyList;
import in.medmate.pharmacy.application.customer.CustomerShopService.Shelf;
import in.medmate.pharmacy.application.customer.CustomerWalletService;
import in.medmate.pharmacy.application.customer.CustomerWalletService.WalletBody;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CustomerController {

  private final CustomerProfileService profiles;
  private final AccountErasure erasure;
  private final CustomerAddressService addresses;
  private final CustomerWalletService wallets;
  private final CustomerShopService shop;

  public CustomerController(
      CustomerProfileService profiles,
      AccountErasure erasure,
      CustomerAddressService addresses,
      CustomerWalletService wallets,
      CustomerShopService shop) {
    this.profiles = profiles;
    this.erasure = erasure;
    this.addresses = addresses;
    this.wallets = wallets;
    this.shop = shop;
  }

  @GetMapping("/api/v1/customer/profile")
  public ResponseEntity<ApiResponse<ProfileBody>> profile() {
    return ResponseEntity.ok(ApiResponse.ok(profiles.get()));
  }

  @PutMapping("/api/v1/customer/profile")
  public ResponseEntity<ApiResponse<ProfileBody>> saveProfile(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(profiles.save(body)));
  }

  @DeleteMapping("/api/v1/customer/profile")
  public ResponseEntity<ApiResponse<Void>> erase() {
    erasure.erase();
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @PostMapping("/api/v1/customer/partner-interest")
  public ResponseEntity<ApiResponse<PartnerBody>> partner(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(profiles.partner(body)));
  }

  @GetMapping("/api/v1/customer/privacy")
  public ResponseEntity<ApiResponse<PrivacyBody>> privacy() {
    return ResponseEntity.ok(ApiResponse.ok(profiles.privacy()));
  }

  @PutMapping("/api/v1/customer/privacy")
  public ResponseEntity<ApiResponse<PrivacyBody>> savePrivacy(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(profiles.savePrivacy(body)));
  }

  @GetMapping("/api/v1/customer/addresses")
  public ResponseEntity<ApiResponse<AddressList>> addresses() {
    return ResponseEntity.ok(ApiResponse.ok(addresses.list()));
  }

  @PostMapping("/api/v1/customer/addresses")
  public ResponseEntity<ApiResponse<AddressBody>> createAddress(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(addresses.create(body)));
  }

  @PatchMapping("/api/v1/customer/addresses/{id}")
  public ResponseEntity<ApiResponse<AddressBody>> updateAddress(
      @PathVariable UUID id, @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(addresses.update(id, body)));
  }

  @DeleteMapping("/api/v1/customer/addresses/{id}")
  public ResponseEntity<ApiResponse<Void>> deleteAddress(@PathVariable UUID id) {
    addresses.delete(id);
    return ResponseEntity.ok(ApiResponse.ok(null));
  }

  @GetMapping("/api/v1/customer/wallet")
  public ResponseEntity<ApiResponse<WalletBody>> wallet() {
    return ResponseEntity.ok(ApiResponse.ok(wallets.get()));
  }

  @PostMapping("/api/v1/customer/wallet/referral")
  public ResponseEntity<ApiResponse<WalletBody>> refer(
      @RequestBody(required = false) JsonNode body) {
    return ResponseEntity.ok(ApiResponse.ok(wallets.refer(body)));
  }

  @GetMapping("/api/v1/customer/pharmacies/nearby")
  public ResponseEntity<ApiResponse<NearbyList>> nearby() {
    return ResponseEntity.ok(ApiResponse.ok(shop.nearby()));
  }

  @GetMapping("/api/v1/customer/pharmacies/{pharmacyId}/catalog")
  public ResponseEntity<ApiResponse<Shelf>> shelf(
      @PathVariable UUID pharmacyId,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return ResponseEntity.ok(ApiResponse.ok(shop.shelf(pharmacyId, page, size)));
  }
}
