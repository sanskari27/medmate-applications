package in.medmate.pharmacy.feature.coupons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.coupons.CouponService.BannerUpload;
import in.medmate.pharmacy.application.coupons.CouponService.CustomerList;
import in.medmate.pharmacy.application.coupons.CouponService.PharmacyBody;
import in.medmate.pharmacy.application.coupons.CouponService.PharmacyCoupon;
import in.medmate.pharmacy.application.coupons.CouponService.PharmacyList;
import in.medmate.pharmacy.application.coupons.CouponService.PlatformBody;
import in.medmate.pharmacy.application.coupons.CouponService.PlatformPage;
import in.medmate.pharmacy.application.coupons.CouponService.Preview;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class CouponControllerTest {

  private final CouponService coupons = mock(CouponService.class);
  private final CouponController controller = new CouponController(coupons);
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void routesDelegate() throws Exception {
    PlatformPage page = new PlatformPage(List.of(), 1, 25, 0);
    PlatformBody platform = new PlatformBody(null);
    PharmacyList pharmacyList = new PharmacyList(List.of());
    PharmacyBody pharmacy = new PharmacyBody((PharmacyCoupon) null);
    CustomerList customers = new CustomerList(List.of());
    Preview preview =
        new Preview("WELCOME10", "Welcome", "pct", "10.00", "500.00", "50.00", "450.00", null);
    UUID id = UUID.randomUUID();
    var node = json.readTree("{\"code\":\"welcome10\"}");
    when(coupons.listPlatform("1", "25")).thenReturn(page);
    when(coupons.getPlatform(id)).thenReturn(platform);
    when(coupons.createPlatform(eq(node), any())).thenReturn(platform);
    when(coupons.updatePlatform(eq(id), eq(node), any())).thenReturn(platform);
    when(coupons.listPharmacy()).thenReturn(pharmacyList);
    when(coupons.createPharmacy(eq(node), any())).thenReturn(pharmacy);
    when(coupons.updatePharmacy(eq(id), eq(node), any())).thenReturn(pharmacy);
    when(coupons.listForCustomer("pharmacy")).thenReturn(customers);
    when(coupons.preview(node)).thenReturn(preview);

    MultipartFile banner = new MockMultipartFile("banner", "a.png", "image/png", new byte[] {1});
    assertThat(controller.list("1", "25").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list("1", "25").getBody().success()).isTrue();
    assertThat(controller.list("1", "25").getBody().data()).isEqualTo(page);
    assertThat(controller.get(id).getBody().data()).isEqualTo(platform);
    assertThat(controller.create(node, banner).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.update(id, node, banner).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.pharmacyList().getBody().data()).isEqualTo(pharmacyList);
    assertThat(controller.pharmacyCreate(node, banner).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.pharmacyUpdate(id, node, banner).getBody().data()).isEqualTo(pharmacy);
    assertThat(controller.customerList("pharmacy").getBody().data()).isEqualTo(customers);
    assertThat(controller.preview(node).getBody().data().discount()).isEqualTo("50.00");
    assertThat(controller.preview(node).getBody().data().payable()).isEqualTo("450.00");

    ArgumentCaptor<BannerUpload> upload = ArgumentCaptor.forClass(BannerUpload.class);
    verify(coupons).createPlatform(eq(node), upload.capture());
    assertThat(upload.getValue().contentType()).isEqualTo("image/png");
    assertThat(upload.getValue().body()).containsExactly(1);
  }

  @Test
  void emptyAndUnreadableBanners() throws Exception {
    var node = json.readTree("{}");
    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(true);
    controller.create(node, null);
    controller.update(UUID.randomUUID(), node, empty);
    verify(coupons).createPlatform(eq(node), isNull());
    verify(coupons).updatePlatform(any(), eq(node), isNull());

    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getBytes()).thenThrow(new IOException("closed"));
    assertThatThrownBy(() -> controller.pharmacyCreate(node, broken))
        .isInstanceOf(ApiException.class)
        .hasMessage("Banner must be an image");
    verify(coupons, never()).createPharmacy(any(), any());
  }
}
