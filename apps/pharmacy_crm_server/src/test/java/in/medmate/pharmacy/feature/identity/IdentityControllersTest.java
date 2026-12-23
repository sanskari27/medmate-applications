package in.medmate.pharmacy.feature.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.coupons.CouponService;
import in.medmate.pharmacy.application.identity.AccountViews.AccountView;
import in.medmate.pharmacy.application.identity.AccountViews.StaffView;
import in.medmate.pharmacy.application.identity.AuthService;
import in.medmate.pharmacy.application.identity.AuthService.BootstrapResult;
import in.medmate.pharmacy.application.identity.AuthService.OtpMode;
import in.medmate.pharmacy.application.identity.AuthService.Session;
import in.medmate.pharmacy.application.identity.OutletService;
import in.medmate.pharmacy.application.identity.OutletService.Download;
import in.medmate.pharmacy.application.identity.OutletService.InvoicePharmacy;
import in.medmate.pharmacy.application.identity.OutletService.InvoiceSaved;
import in.medmate.pharmacy.application.identity.OutletService.InvoiceView;
import in.medmate.pharmacy.application.identity.OutletService.Verification;
import in.medmate.pharmacy.application.identity.OwnerService;
import in.medmate.pharmacy.application.identity.ReviewService;
import in.medmate.pharmacy.application.identity.StaffService;
import in.medmate.pharmacy.feature.identity.AuthController.Bootstrap;
import in.medmate.pharmacy.feature.identity.AuthController.OtpSend;
import in.medmate.pharmacy.feature.identity.AuthController.OtpVerify;
import in.medmate.pharmacy.feature.identity.AuthController.PinLogin;
import in.medmate.pharmacy.feature.identity.AuthController.PinSet;
import in.medmate.pharmacy.feature.identity.AuthController.Refresh;
import in.medmate.pharmacy.feature.identity.OwnerController.Decision;
import in.medmate.pharmacy.feature.identity.OwnerController.Reason;
import in.medmate.pharmacy.feature.identity.StaffController.PharmacyCreate;
import in.medmate.pharmacy.feature.identity.StaffController.PharmacyPatch;
import in.medmate.pharmacy.feature.identity.StaffController.PlatformCreate;
import in.medmate.pharmacy.feature.identity.StaffController.PlatformPatch;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

class IdentityControllersTest {

  private final AuthService auth = mock(AuthService.class);
  private final StaffService staff = mock(StaffService.class);
  private final OutletService outlets = mock(OutletService.class);
  private final ReviewService reviews = mock(ReviewService.class);
  private final OwnerService owners = mock(OwnerService.class);

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void authRoutesDelegate() {
    AuthController controller = new AuthController(auth);
    when(auth.send(any(), any(), any(), any())).thenReturn(new OtpMode("login"));
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRemoteAddr("127.0.0.1");
    assertThat(
            controller
                .send(new OtpSend("9800000001", "pharmacy", "login"), request)
                .getBody()
                .data()
                .mode())
        .isEqualTo("login");
    AccountView account = account();
    Session session = new Session("access", "refresh", 900, account);
    when(auth.verify(any(), any(), any(), any())).thenReturn(session);
    when(auth.pin(any(), any(), any(), any())).thenReturn(session);
    when(auth.refresh(any())).thenReturn(session);
    when(auth.setPin(any(), any(), any())).thenReturn(account);
    when(auth.bootstrap(any(), any())).thenReturn(new BootstrapResult(account.id(), true));
    assertThat(
            controller
                .verify(new OtpVerify("9800000001", "pharmacy", "login", "123456"))
                .getBody()
                .data())
        .isEqualTo(session);
    assertThat(
            controller
                .pin(new PinLogin("9800000001", "pharmacy", "1234"), request)
                .getBody()
                .data()
                .accessToken())
        .isEqualTo("access");
    CurrentPrincipal.set(
        new Principal(account.id(), AccountKind.PHARMACY_OWNER, UUID.randomUUID()));
    assertThat(controller.setPin(new PinSet("1234", "refresh")).getBody().data().displayName())
        .isEqualTo("Ada");
    assertThat(controller.refresh(new Refresh("refresh")).getBody().data().refreshToken())
        .isEqualTo("refresh");
    assertThat(controller.signOut(new Refresh("refresh")).getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(auth).signOut("refresh");
    assertThat(
            controller
                .bootstrap("Bearer secret", new Bootstrap("9800000001"))
                .getBody()
                .data()
                .created())
        .isTrue();
  }

  @Test
  void staffRoutesDelegateAndRejectABadId() {
    StaffController controller = new StaffController(staff);
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.ADMIN, null));
    StaffView view =
        new StaffView(
            UUID.randomUUID(),
            "+919800000001",
            "Ada",
            "staff",
            null,
            List.of("compliance"),
            List.of(),
            false,
            false);
    when(staff.platformStaff(any())).thenReturn(List.of(view));
    when(staff.createPlatformStaff(any(), any(), any(), any())).thenReturn(view);
    when(staff.updatePlatformStaff(any(), any(), any(), any(), any())).thenReturn(view);
    when(staff.pharmacyStaff(any())).thenReturn(List.of(view));
    when(staff.createPharmacyStaff(any(), any(), any(), any(), any())).thenReturn(view);
    when(staff.updatePharmacyStaff(any(), any(), any(), any(), any(), any(), any()))
        .thenReturn(view);
    assertThat(controller.platform().getBody().data()).containsExactly(view);
    assertThat(
            controller
                .createPlatform(new PlatformCreate("9800000001", "Ada", List.of("compliance")))
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(
            controller
                .updatePlatform(view.id().toString(), new PlatformPatch("Ada", null, false))
                .getBody()
                .data())
        .isEqualTo(view);
    assertThatThrownBy(() -> controller.updatePlatform("bad", new PlatformPatch(null, null, null)))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
    assertThat(controller.pharmacy().getBody().data()).containsExactly(view);
    assertThat(
            controller
                .createPharmacy(new PharmacyCreate("9800000001", "Ada", "1234", List.of()))
                .getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(
            controller
                .updatePharmacy(
                    view.id().toString(), new PharmacyPatch(null, "Ada", null, List.of(), false))
                .getBody()
                .data()
                .displayName())
        .isEqualTo("Ada");
    assertThatThrownBy(
            () -> controller.updatePharmacy("bad", new PharmacyPatch(null, null, null, null, null)))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
  }

  @Test
  void outletRoutesDelegateAndRejectABadPharmacyId() {
    CouponService coupons = mock(CouponService.class);
    OutletController controller = new OutletController(outlets, coupons);
    CurrentPrincipal.set(
        new Principal(UUID.randomUUID(), AccountKind.PHARMACY_OWNER, UUID.randomUUID()));
    Verification verification = new Verification(UUID.randomUUID(), "approved", null, true);
    when(outlets.submit(any(), any())).thenReturn(verification);
    when(outlets.application(any()))
        .thenReturn(
            new OutletService.ApplicationDetail(
                verification.pharmacyId(),
                "approved",
                null,
                null,
                "Care",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                null,
                null,
                null,
                false,
                false,
                false,
                false,
                false,
                null,
                List.of(),
                List.of(),
                List.of()));
    when(outlets.verification(any())).thenReturn(verification);
    when(outlets.updateProfile(any(), any())).thenReturn(verification);
    InvoiceView invoice =
        new InvoiceView(
            "classic",
            "#112233",
            "Bill",
            "MM",
            "Sign",
            "",
            false,
            "",
            true,
            false,
            null,
            null,
            new InvoicePharmacy("Care", "Road", "+919800000001", "a@b.co", "GST", "DL", "Ada"));
    when(outlets.invoice(any())).thenReturn(invoice);
    when(outlets.updateInvoice(any(), any()))
        .thenReturn(
            new InvoiceSaved(
                "classic",
                "#112233",
                "Bill",
                "MM",
                "Sign",
                "",
                false,
                "",
                true,
                false,
                null,
                null,
                "approved",
                null,
                true));
    when(outlets.download(any(), any(), any()))
        .thenReturn(new Download(new byte[] {1}, "image/png"));
    MockMultipartFile logo = new MockMultipartFile("logo", "a.png", "image/png", new byte[] {1});
    assertThat(
            controller
                .submit(
                    "Care",
                    null,
                    "a@b.co",
                    "Road",
                    "Bengaluru",
                    "Karnataka",
                    "560001",
                    12.9,
                    77.5,
                    List.of("Retail Pharmacy, Hospital Pharmacy"),
                    "Retail",
                    "Proprietorship",
                    "pharmacy",
                    "29ABCDE1234F1Z5",
                    logo,
                    "ABCDE1234F",
                    null,
                    "DL",
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    false,
                    "Ada",
                    null,
                    "MM",
                    null,
                    null,
                    true,
                    false,
                    null,
                    false,
                    true,
                    null,
                    null,
                    null)
                .getBody()
                .data()
                .status())
        .isEqualTo("approved");
    assertThat(controller.application().getBody().data().name()).isEqualTo("Care");
    assertThat(controller.verification().getBody().data().pinSetupRequired()).isTrue();
    assertThat(
            controller
                .profile(
                    "Care",
                    null,
                    "a@b.co",
                    "Road",
                    "Bengaluru",
                    "Karnataka",
                    "560001",
                    12.9,
                    77.5,
                    List.of("a, ,b"),
                    "Retail",
                    "Proprietorship",
                    "29ABCDE1234F1Z5",
                    null,
                    "ABCDE1234F",
                    null,
                    "DL",
                    null,
                    null,
                    null,
                    null,
                    null,
                    false,
                    false,
                    null,
                    "Ada",
                    null,
                    logo,
                    null,
                    null,
                    null,
                    "[{\"label\":\"a\",\"value\":\"b\"}]",
                    true,
                    false)
                .getBody()
                .data()
                .pharmacyId())
        .isEqualTo(verification.pharmacyId());
    assertThat(controller.invoice().getBody().data().template()).isEqualTo("classic");
    assertThat(
            controller
                .saveInvoice(
                    "classic", "#112233", "Bill", "MM", "Sign", null, false, null, true, false,
                    logo, null)
                .getBody()
                .data()
                .pinSetupRequired())
        .isTrue();
    UUID pharmacyId = UUID.randomUUID();
    assertThat(controller.document(pharmacyId.toString(), "logo").getBody()).containsExactly(1);
    when(coupons.bannerFile(pharmacyId, "coupon-b97e7da5303e4c5a9658115c91bd1d40"))
        .thenReturn(new CouponService.BannerFile(new byte[] {7}, "image/png"));
    assertThat(
            controller
                .document(pharmacyId.toString(), "coupon-b97e7da5303e4c5a9658115c91bd1d40")
                .getBody())
        .containsExactly(7);
    assertThatThrownBy(() -> controller.document("bad", "logo"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
  }

  @Test
  void reviewAndOwnerRoutesDelegate() {
    ReviewController reviewsController = new ReviewController(reviews);
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.ADMIN, null));
    when(reviews.list(any(), any(), any(), any()))
        .thenReturn(new ReviewService.Page(List.of(), 1, 25, 0));
    when(reviews.detail(any(), any()))
        .thenReturn(
            new OutletService.ApplicationDetail(
                UUID.randomUUID(),
                "pending_admin",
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
                List.of(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                null,
                null,
                null,
                false,
                false,
                false,
                false,
                false,
                null,
                List.of(),
                List.of(),
                List.of()));
    Verification verification = new Verification(UUID.randomUUID(), "approved", null, true);
    when(reviews.compliance(any(), any(), any(), any())).thenReturn(verification);
    when(reviews.admin(any(), any(), any(), any())).thenReturn(verification);
    assertThat(reviewsController.list(null, "1", "25").getBody().data().total()).isZero();
    UUID id = UUID.randomUUID();
    assertThat(reviewsController.detail(id.toString()).getBody().data().status())
        .isEqualTo("pending_admin");
    assertThatThrownBy(() -> reviewsController.detail("bad"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
    assertThat(
            reviewsController
                .compliance(
                    id.toString(),
                    new in.medmate.pharmacy.feature.identity.ReviewController.Decision(
                        "approve", null))
                .getBody()
                .data()
                .status())
        .isEqualTo("approved");
    assertThat(
            reviewsController
                .admin(
                    id.toString(),
                    new in.medmate.pharmacy.feature.identity.ReviewController.Decision(
                        "reject", "no"))
                .getBody()
                .data()
                .pinSetupRequired())
        .isTrue();

    OwnerController ownersController = new OwnerController(owners);
    assertThatThrownBy(() -> ownersController.detail("bad"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
    assertThatThrownBy(() -> ownersController.request("bad", new Reason("licence")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
    when(owners.list(any(), any(), any())).thenReturn(new OwnerService.Page(List.of(), 1, 25, 0));
    assertThat(ownersController.list("1", "25").getBody().data().size()).isEqualTo(25);
    when(owners.detail(any(), any())).thenReturn(null);
    assertThat(ownersController.detail(id.toString()).getBody().success()).isTrue();
    when(owners.requestBlock(any(), any(), any())).thenReturn(null);
    assertThat(ownersController.request(id.toString(), new Reason("licence")).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    when(owners.decide(any(), any(), any(), any())).thenReturn(null);
    assertThat(
            ownersController
                .decide(id.toString(), UUID.randomUUID().toString(), new Decision("approve"))
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    when(owners.block(any(), any())).thenReturn(null);
    when(owners.unblock(any(), any())).thenReturn(null);
    assertThat(ownersController.block(id.toString()).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ownersController.unblock(id.toString()).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThatThrownBy(() -> ownersController.decide("bad", id.toString(), new Decision("approve")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Must be a valid UUID");
  }

  private static AccountView account() {
    return new AccountView(
        UUID.randomUUID(),
        "pharmacy",
        "+919800000001",
        "Ada",
        null,
        "owner",
        "approved",
        null,
        List.of(),
        List.of(),
        false,
        false,
        "pharmacy");
  }
}
