package in.medmate.pharmacy.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

import in.medmate.pharmacy.PharmacyCrmApplication;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import in.medmate.pharmacy.shared.web.ApiResponseWriter;
import in.medmate.pharmacy.shared.web.RequestIds;
import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;

class SharedTypesTest {

  @Test
  void mainStartsTheApplication() {
    try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
      PharmacyCrmApplication.main(new String[0]);
      spring.verify(
          () -> SpringApplication.run(eq(PharmacyCrmApplication.class), any(String[].class)));
    }
  }

  @Test
  void responseFactories() {
    assertThat(ApiResponse.ok("a").success()).isTrue();
    assertThat(ApiResponse.ok("a").data()).isEqualTo("a");
    assertThat(ApiResponse.ok("a").message()).isNull();
    assertThat(ApiResponse.ok("a", "saved").message()).isEqualTo("saved");
    assertThat(ApiResponse.ok("a", "saved").code()).isNull();
    ApiResponse<Object> error = ApiResponse.error("NOT_FOUND", "Missing");
    assertThat(error.success()).isFalse();
    assertThat(error.data()).isNull();
    assertThat(error.code()).isEqualTo("NOT_FOUND");
    assertThat(error.message()).isEqualTo("Missing");
  }

  @Test
  void exceptionFactories() {
    assertThat(ApiException.badRequest("a").getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(ApiException.badRequest("a").getCode()).isEqualTo("BAD_REQUEST");
    assertThat(ApiException.unauthorized("a").getCode()).isEqualTo("UNAUTHORIZED");
    assertThat(ApiException.forbidden("a").getCode()).isEqualTo("FORBIDDEN");
    assertThat(ApiException.notFound("a").getCode()).isEqualTo("NOT_FOUND");
    assertThat(ApiException.conflict("a").getCode()).isEqualTo("CONFLICT");
    assertThat(ApiException.internalError("a").getStatus())
        .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    assertThat(ApiException.internalError("a").getMessage()).isEqualTo("a");
    assertThat(ApiException.unavailable("a").getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(ApiException.tooManyRequests("a").getStatus())
        .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    ApiException custom = new ApiException(HttpStatus.CONFLICT, "CONFLICT", "taken");
    assertThat(custom.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(custom.getCode()).isEqualTo("CONFLICT");
  }

  @Test
  void principalRequiresAPharmacy() {
    UUID accountId = UUID.randomUUID();
    UUID pharmacyId = UUID.randomUUID();
    Principal owner = new Principal(accountId, AccountKind.PHARMACY_OWNER, pharmacyId);
    assertThat(owner.requirePharmacyId()).isEqualTo(pharmacyId);
    assertThat(owner.accountId()).isEqualTo(accountId);
    assertThat(owner.kind()).isEqualTo(AccountKind.PHARMACY_OWNER);
    Principal customer = new Principal(accountId, AccountKind.CUSTOMER, null);
    assertThatThrownBy(customer::requirePharmacyId)
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("pharmacy");
  }

  @Test
  void accountKindsRoundTrip() {
    for (AccountKind kind : AccountKind.values()) {
      assertThat(AccountKind.valueOf(kind.name())).isEqualTo(kind);
    }
  }

  @Test
  void currentPrincipal() {
    CurrentPrincipal.clear();
    assertThatThrownBy(CurrentPrincipal::require).isInstanceOf(ApiException.class);
    Principal principal = new Principal(UUID.randomUUID(), AccountKind.ADMIN, null);
    CurrentPrincipal.set(principal);
    assertThat(CurrentPrincipal.require()).isEqualTo(principal);
    CurrentPrincipal.clear();
    assertThatThrownBy(CurrentPrincipal::require).isInstanceOf(ApiException.class);
  }

  @Test
  void requestIdsRejectUnsafeHeaders() {
    assertThat(RequestIds.resolve(null)).hasSize(36);
    assertThat(RequestIds.resolve("")).hasSize(36);
    assertThat(RequestIds.resolve("bad id")).hasSize(36);
    assertThat(RequestIds.resolve("a".repeat(65))).hasSize(36);
    assertThat(RequestIds.resolve("req-1")).isEqualTo("req-1");
  }

  @Test
  void clockUsesTheInjectedInstant() {
    Instant fixed = Instant.parse("2026-12-13T10:15:30Z");
    AppClock clock = new AppClock(Clock.fixed(fixed, ZoneId.of("Asia/Kolkata")));
    assertThat(clock.instant()).isEqualTo(fixed);
    assertThat(clock.date(fixed)).isEqualTo(fixed.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate());
    assertThat(clock.today()).isEqualTo(fixed.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate());
    assertThat(clock.month().toString()).isEqualTo("2026-12");
    AppClock zoned = new AppClock("Asia/Kolkata");
    assertThat(zoned.instant()).isNotNull();
    assertThat(zoned.today()).isNotNull();
  }

  @Test
  void writerSetsJson() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    ApiResponseWriter.write(
        response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sign in to continue.");
    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getContentType()).isEqualTo("application/json");
    assertThat(response.getContentAsString()).contains("UNAUTHORIZED", "Sign in to continue.");
  }

  @Test
  void utilityConstructors() throws Exception {
    invoke(ApiResponseWriter.class);
    invoke(RequestIds.class);
    invoke(CurrentPrincipal.class);
  }

  private static void invoke(Class<?> type) throws Exception {
    Constructor<?> constructor = type.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }
}
