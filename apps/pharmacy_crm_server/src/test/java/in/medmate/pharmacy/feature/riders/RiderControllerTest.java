package in.medmate.pharmacy.feature.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.riders.RiderAdminService;
import in.medmate.pharmacy.application.riders.RiderCashService;
import in.medmate.pharmacy.application.riders.RiderFile;
import in.medmate.pharmacy.application.riders.RiderProfileService;
import in.medmate.pharmacy.application.riders.RiderWalletService;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class RiderControllerTest {

  private final RiderProfileService profiles = mock(RiderProfileService.class);
  private final RiderWalletService wallets = mock(RiderWalletService.class);
  private final RiderCashService cash = mock(RiderCashService.class);
  private final RiderAdminService admin = mock(RiderAdminService.class);
  private final RiderController controller = new RiderController(profiles, wallets, cash, admin);

  @Test
  void routesDelegate() throws Exception {
    when(profiles.document("pan")).thenReturn(new RiderFile(new byte[] {1}, "image/jpeg"));
    when(profiles.photo(any())).thenReturn(new RiderFile(new byte[] {2}, "image/png"));
    assertThat(controller.profile().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .presence(new ObjectMapper().readTree("{\"online\":true}"))
                .getBody()
                .success())
        .isTrue();
    assertThat(controller.document("pan").getHeaders().getCacheControl()).contains("no-store");
    assertThat(controller.photo(UUID.randomUUID()).getBody()).containsExactly(2);
    assertThat(controller.location(null).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.rates().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.wallet().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.entries().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.cashout(null).getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(profiles).view();
    verify(admin).riderRates();
    verify(wallets).view();
    verify(wallets).ledger();
    verify(wallets).cashout(null);
    MockMultipartFile empty = new MockMultipartFile("aadhaarDocument", new byte[0]);
    MockMultipartFile photo =
        new MockMultipartFile("photos", "a.jpg", "image/jpeg", new byte[] {1});
    controller.save(
        null, "Asha", null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, empty, null, null, null, null, null, null, null);
    controller.save(
        "DELIVERY_PARTNER",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        photo,
        null,
        null,
        null,
        null,
        Arrays.asList(photo, null),
        List.of("1"),
        List.of("2"));
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getBytes()).thenThrow(new IOException("disk"));
    assertThatThrownBy(
            () ->
                controller.save(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    broken,
                    null,
                    null,
                    null,
                    null,
                    Arrays.asList(broken, null),
                    null,
                    null))
        .isInstanceOf(ApiException.class)
        .hasMessage("File type is not allowed");
    verify(profiles, org.mockito.Mockito.atLeastOnce()).save(any());
  }
}
