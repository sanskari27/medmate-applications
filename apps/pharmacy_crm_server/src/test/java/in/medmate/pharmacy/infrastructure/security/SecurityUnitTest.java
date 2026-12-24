package in.medmate.pharmacy.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;

class SecurityUnitTest {

  private static final String SECRET = "integration-test-secret-32-characters";

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
    SecurityContextHolder.clearContext();
  }

  @Test
  void hmacKeyRejectsAShortSecret() throws Exception {
    assertThatThrownBy(() -> HmacKeys.require(null)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> HmacKeys.require("too-short"))
        .isInstanceOf(IllegalStateException.class);
    assertThat(HmacKeys.require(SECRET)).isNotNull();
    Constructor<?> constructor = HmacKeys.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  @Test
  void securityPropertiesDefaultTheTtl() {
    SecurityProperties missing = new SecurityProperties(SECRET, null, null, null);
    assertThat(missing.getAccessTtl()).isEqualTo(Duration.ofMinutes(15));
    assertThat(missing.getRefreshTtl()).isEqualTo(Duration.ofDays(30));
    assertThat(missing.getBootstrapToken()).isEmpty();
    assertThat(missing.getJwtSecret()).isEqualTo(SECRET);
    SecurityProperties set =
        new SecurityProperties(SECRET, Duration.ofMinutes(5), Duration.ofDays(1), "token");
    assertThat(set.getAccessTtl()).isEqualTo(Duration.ofMinutes(5));
    assertThat(set.getRefreshTtl()).isEqualTo(Duration.ofDays(1));
    assertThat(set.getBootstrapToken()).isEqualTo("token");
  }

  @Test
  void codecIssuesAndRejectsBadTokens() {
    Instant now = Instant.now();
    AccessTokenCodec codec =
        new AccessTokenCodec(
            new SecurityProperties(SECRET, Duration.ofMinutes(15), null, null),
            new AppClock(Clock.fixed(now, ZoneOffset.UTC)));
    UUID accountId = UUID.randomUUID();
    UUID session = UUID.randomUUID();
    String token = codec.issue(accountId, 3, session);
    assertThat(codec.parse(token))
        .isEqualTo(new AccessTokenCodec.AccessToken(accountId, 3, session));
    // A token from before the release names no number. The person stays signed in with it.
    String older =
        Jwts.builder()
            .subject(accountId.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(60)))
            .signWith(HmacKeys.require(SECRET))
            .compact();
    assertThat(codec.parse(older)).isEqualTo(new AccessTokenCodec.AccessToken(accountId, 0, null));
    assertThatThrownBy(() -> AccessTokenCodec.accountId(null)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> AccessTokenCodec.accountId("")).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> AccessTokenCodec.accountId(" ")).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> AccessTokenCodec.accountId("not-a-uuid"))
        .isInstanceOf(ApiException.class);
    assertThat(AccessTokenCodec.accountId(accountId.toString())).isEqualTo(accountId);
    assertThatThrownBy(() -> codec.parse(null)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> codec.parse("  ")).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> codec.parse("not-a-jwt")).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> codec.parse(token.substring(0, token.length() - 2) + "aa"))
        .isInstanceOf(ApiException.class);

    String blankSubject =
        Jwts.builder()
            .subject(" ")
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(60)))
            .signWith(HmacKeys.require(SECRET))
            .compact();
    assertThatThrownBy(() -> codec.parse(blankSubject)).isInstanceOf(ApiException.class);

    String missingSubject =
        Jwts.builder()
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(60)))
            .signWith(HmacKeys.require(SECRET))
            .compact();
    assertThatThrownBy(() -> codec.parse(missingSubject)).isInstanceOf(ApiException.class);

    String notUuid =
        Jwts.builder()
            .subject("not-a-uuid")
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(60)))
            .signWith(HmacKeys.require(SECRET))
            .compact();
    assertThatThrownBy(() -> codec.parse(notUuid)).isInstanceOf(ApiException.class);

    String expired =
        Jwts.builder()
            .subject(accountId.toString())
            .issuedAt(Date.from(Instant.parse("2020-01-01T00:00:00Z")))
            .expiration(Date.from(Instant.parse("2020-01-01T00:01:00Z")))
            .signWith(HmacKeys.require(SECRET))
            .compact();
    assertThatThrownBy(() -> codec.parse(expired)).isInstanceOf(ApiException.class);
  }

  @Test
  void filterAuthenticatesABearerToken() throws Exception {
    UUID accountId = UUID.randomUUID();
    Principal principal = new Principal(accountId, AccountKind.CUSTOMER, null);
    AccessTokenCodec codec =
        new AccessTokenCodec(
            new SecurityProperties(SECRET, Duration.ofMinutes(15), null, null),
            new AppClock(Clock.fixed(Instant.now(), ZoneOffset.UTC)));
    AccountDirectory accounts = mock(AccountDirectory.class);
    when(accounts.signedIn(accountId, 3)).thenReturn(principal);
    JwtAuthenticationFilter filter = new JwtAuthenticationFilter(codec, accounts);
    MockHttpServletRequest request = new MockHttpServletRequest();
    UUID session = UUID.randomUUID();
    request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + codec.issue(accountId, 3, session));
    FilterChain chain =
        (servletRequest, servletResponse) -> {
          assertThat(CurrentPrincipal.require()).isEqualTo(principal.on(session));
          assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        };
    filter.doFilter(request, new MockHttpServletResponse(), chain);
    assertThatThrownBy(CurrentPrincipal::require).isInstanceOf(ApiException.class);
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void filterIgnoresMissingAndRejectedTokens() throws Exception {
    AccessTokenCodec codec = mock(AccessTokenCodec.class);
    AccountDirectory accounts = mock(AccountDirectory.class);
    JwtAuthenticationFilter filter = new JwtAuthenticationFilter(codec, accounts);
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

    MockHttpServletRequest basic = new MockHttpServletRequest();
    basic.addHeader(HttpHeaders.AUTHORIZATION, "Basic abc");
    filter.doFilter(basic, new MockHttpServletResponse(), chain);

    MockHttpServletRequest empty = new MockHttpServletRequest();
    empty.addHeader(HttpHeaders.AUTHORIZATION, "Bearer    ");
    filter.doFilter(empty, new MockHttpServletResponse(), chain);

    UUID accountId = UUID.randomUUID();
    when(codec.parse("bad")).thenThrow(ApiException.unauthorized("Sign in to continue."));
    MockHttpServletRequest bad = new MockHttpServletRequest("GET", "/session");
    bad.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse rejected = new MockHttpServletResponse();
    filter.doFilter(bad, rejected, chain);
    assertThat(rejected.getContentAsString()).contains("Session was not accepted.");

    for (String path :
        java.util.List.of(
            "/auth/refresh",
            "/auth/sign-out",
            "/auth/otp/send",
            "/auth/otp/verify",
            "/auth/pin",
            "/auth/recovery")) {
      MockHttpServletRequest credential = new MockHttpServletRequest("POST", path);
      credential.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
      filter.doFilter(credential, new MockHttpServletResponse(), chain);
    }
    MockHttpServletRequest nowhere = new MockHttpServletRequest("POST", "/auth/nowhere");
    nowhere.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse nowhereResponse = new MockHttpServletResponse();
    filter.doFilter(nowhere, nowhereResponse, chain);
    assertThat(nowhereResponse.getContentAsString()).contains("Session was not accepted.");

    MockHttpServletRequest lead = new MockHttpServletRequest("POST", "/api/v1/leads");
    lead.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse leadResponse = new MockHttpServletResponse();
    filter.doFilter(lead, leadResponse, chain);
    assertThat(leadResponse.getContentAsString()).isEmpty();

    MockHttpServletRequest banner =
        new MockHttpServletRequest(
            "GET",
            "/pharmacies/348fc8e4-b10e-4643-b19b-c0c9068e4c1b/documents/coupon-5ea41d2bf59d4b93a6b28c9dbf28d845");
    banner.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse bannerResponse = new MockHttpServletResponse();
    filter.doFilter(banner, bannerResponse, chain);
    assertThat(bannerResponse.getContentAsString()).isEmpty();

    MockHttpServletRequest bannerPost =
        new MockHttpServletRequest(
            "POST",
            "/pharmacies/348fc8e4-b10e-4643-b19b-c0c9068e4c1b/documents/coupon-5ea41d2bf59d4b93a6b28c9dbf28d845");
    bannerPost.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse bannerPostResponse = new MockHttpServletResponse();
    filter.doFilter(bannerPost, bannerPostResponse, chain);
    assertThat(bannerPostResponse.getContentAsString()).contains("Session was not accepted.");

    MockHttpServletRequest logo =
        new MockHttpServletRequest(
            "GET", "/pharmacies/348fc8e4-b10e-4643-b19b-c0c9068e4c1b/documents/logo");
    logo.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse logoResponse = new MockHttpServletResponse();
    filter.doFilter(logo, logoResponse, chain);
    assertThat(logoResponse.getContentAsString()).contains("Session was not accepted.");

    MockHttpServletRequest otherBanner =
        new MockHttpServletRequest(
            "GET", "/files/documents/coupon-5ea41d2bf59d4b93a6b28c9dbf28d845");
    otherBanner.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse otherBannerResponse = new MockHttpServletResponse();
    filter.doFilter(otherBanner, otherBannerResponse, chain);
    assertThat(otherBannerResponse.getContentAsString()).contains("Session was not accepted.");

    when(codec.parse("known")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 3, null));
    when(accounts.signedIn(accountId, 3))
        .thenThrow(ApiException.unauthorized("Sign in to continue."));
    MockHttpServletRequest unknown = new MockHttpServletRequest("GET", "/session");
    unknown.addHeader(HttpHeaders.AUTHORIZATION, "Bearer known");
    filter.doFilter(unknown, new MockHttpServletResponse(), chain);

    MockHttpServletRequest bootstrap = new MockHttpServletRequest("POST", "/auth/admin-bootstrap");
    bootstrap.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    filter.doFilter(bootstrap, new MockHttpServletResponse(), chain);

    verify(chain, org.mockito.Mockito.times(12))
        .doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    assertThatThrownBy(CurrentPrincipal::require).isInstanceOf(ApiException.class);
  }

  @Test
  void filterHoldsDisabledAndRestrictedAccounts() throws Exception {
    AccessTokenCodec codec = mock(AccessTokenCodec.class);
    AccountDirectory accounts = mock(AccountDirectory.class);
    JwtAuthenticationFilter filter = new JwtAuthenticationFilter(codec, accounts);
    FilterChain chain = mock(FilterChain.class);
    UUID accountId = UUID.randomUUID();
    when(codec.parse("token")).thenReturn(new AccessTokenCodec.AccessToken(accountId, 3, null));

    Principal disabledOwner =
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            UUID.randomUUID(),
            true,
            false,
            "approved",
            java.util.List.of(),
            java.util.List.of());
    when(accounts.signedIn(accountId, 3)).thenReturn(disabledOwner);
    MockHttpServletResponse blocked = new MockHttpServletResponse();
    filter.doFilter(request("GET", "/session", "token"), blocked, chain);
    assertThat(blocked.getContentAsString()).contains("Session was not accepted.");

    MockHttpServletRequest refresh = request("POST", "/auth/refresh", "token");
    filter.doFilter(refresh, new MockHttpServletResponse(), chain);
    filter.doFilter(
        request("POST", "/auth/sign-out", "token"), new MockHttpServletResponse(), chain);

    Principal restricted =
        new Principal(
            accountId,
            AccountKind.PHARMACY_STAFF,
            UUID.randomUUID(),
            false,
            true,
            "approved",
            java.util.List.of("invoice-settings:read"),
            java.util.List.of());
    when(accounts.signedIn(accountId, 3)).thenReturn(restricted);
    MockHttpServletResponse held = new MockHttpServletResponse();
    filter.doFilter(request("POST", "/auth/refresh", "token"), held, chain);
    assertThat(held.getContentAsString()).contains("This pharmacy is restricted.");

    Principal disabledStaff =
        new Principal(
            accountId,
            AccountKind.PHARMACY_STAFF,
            UUID.randomUUID(),
            true,
            false,
            "approved",
            java.util.List.of(),
            java.util.List.of());
    when(accounts.signedIn(accountId, 3)).thenReturn(disabledStaff);
    MockHttpServletResponse staff = new MockHttpServletResponse();
    filter.doFilter(request("POST", "/auth/refresh", "token"), staff, chain);
    assertThat(staff.getContentAsString()).contains("Session was not accepted.");
    verify(chain, org.mockito.Mockito.times(2))
        .doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  void gateAllowsOnboardingAndHoldsOtherPharmacyRoutes() throws Exception {
    PharmacyGateFilter filter = new PharmacyGateFilter();
    FilterChain chain = mock(FilterChain.class);
    Principal owner =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_OWNER,
            UUID.randomUUID(),
            false,
            false,
            "incomplete",
            java.util.List.of(),
            java.util.List.of());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                owner, null));
    for (MockHttpServletRequest allowed :
        java.util.List.of(
            new MockHttpServletRequest("GET", "/auth/pin/set"),
            new MockHttpServletRequest("GET", "/actuator/health"),
            new MockHttpServletRequest("POST", "/api/v1/leads"),
            new MockHttpServletRequest("GET", "/api/v1/leads/1"),
            new MockHttpServletRequest("GET", "/api/search"),
            new MockHttpServletRequest("GET", "/api/products"),
            new MockHttpServletRequest("GET", "/api/products/1"),
            new MockHttpServletRequest("GET", "/api/v1/catalog"),
            new MockHttpServletRequest("GET", "/api/v1/catalog/1"),
            new MockHttpServletRequest("GET", "/api/v1/inventory-prep"),
            new MockHttpServletRequest("GET", "/api/v1/inventory-prep/1"),
            new MockHttpServletRequest("GET", "/pharmacy/verification"),
            new MockHttpServletRequest("GET", "/pharmacy/application"),
            new MockHttpServletRequest("POST", "/pharmacy/application"),
            new MockHttpServletRequest("PUT", "/pharmacy/application"),
            new MockHttpServletRequest("POST", "/pharmacy/profile"),
            new MockHttpServletRequest("GET", "/pharmacy/profile"),
            new MockHttpServletRequest("POST", "/pharmacy/other"),
            new MockHttpServletRequest("GET", "/pharmacies/1/documents/logo"),
            new MockHttpServletRequest("GET", "/pharmacies/1"),
            new MockHttpServletRequest("POST", "/pharmacies/1/documents/logo"))) {
      filter.doFilter(allowed, new MockHttpServletResponse(), chain);
    }
    MockHttpServletResponse held = new MockHttpServletResponse();
    filter.doFilter(new MockHttpServletRequest("GET", "/pharmacy/staff"), held, chain);
    assertThat(held.getStatus()).isEqualTo(403);
    assertThat(held.getContentAsString()).contains("Pharmacy is not approved");

    Principal approved =
        new Principal(
            owner.accountId(),
            AccountKind.PHARMACY_OWNER,
            owner.pharmacyId(),
            false,
            false,
            "approved",
            java.util.List.of(),
            java.util.List.of());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                approved, null));
    filter.doFilter(
        new MockHttpServletRequest("GET", "/pharmacy/staff"), new MockHttpServletResponse(), chain);

    SecurityContextHolder.clearContext();
    filter.doFilter(
        new MockHttpServletRequest("GET", "/pharmacy/staff"), new MockHttpServletResponse(), chain);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "other", null));
    filter.doFilter(
        new MockHttpServletRequest("GET", "/pharmacy/staff"), new MockHttpServletResponse(), chain);

    Principal staff =
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_STAFF,
            UUID.randomUUID(),
            false,
            false,
            "incomplete",
            java.util.List.of(),
            java.util.List.of());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                staff, null));
    filter.doFilter(
        new MockHttpServletRequest("GET", "/auth/pin"), new MockHttpServletResponse(), chain);
    Principal customer = new Principal(UUID.randomUUID(), AccountKind.CUSTOMER, null);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                customer, null));
    filter.doFilter(
        new MockHttpServletRequest("GET", "/missing"), new MockHttpServletResponse(), chain);
    verify(chain, org.mockito.Mockito.atLeast(16))
        .doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  private static MockHttpServletRequest request(String method, String path, String token) {
    MockHttpServletRequest request = new MockHttpServletRequest(method, path);
    request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    return request;
  }

  @Test
  void entryPointAndDeniedHandlerWriteTheEnvelope() throws Exception {
    MockHttpServletResponse unauthorized = new MockHttpServletResponse();
    new ApiAuthenticationEntryPoint()
        .commence(new MockHttpServletRequest(), unauthorized, new AuthenticationException("no") {});
    assertThat(unauthorized.getContentAsString()).contains("UNAUTHORIZED");

    MockHttpServletResponse forbidden = new MockHttpServletResponse();
    new ApiAccessDeniedHandler()
        .handle(new MockHttpServletRequest(), forbidden, new AccessDeniedException("no"));
    assertThat(forbidden.getStatus()).isEqualTo(403);
    assertThat(forbidden.getContentAsString()).contains("FORBIDDEN");
  }

  @Test
  void corsParsesOrigins() throws Exception {
    assertThat(CorsSettings.parse(null)).isEmpty();
    assertThat(CorsSettings.parse("  ")).isEmpty();
    assertThat(CorsSettings.parse("https://a.example,, https://b.example"))
        .containsExactly("https://a.example", "https://b.example");
    assertThat(CorsSettings.configuration("https://a.example").getAllowedOrigins())
        .containsExactly("https://a.example");
    assertThat(CorsSettings.configuration("").getAllowCredentials()).isTrue();
    Constructor<?> constructor = CorsSettings.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  @Test
  void passwordLoginIsRejected() {
    assertThatThrownBy(() -> new RejectingUserDetailsService().loadUserByUsername("ada"))
        .isInstanceOf(
            org.springframework.security.core.userdetails.UsernameNotFoundException.class);
  }
}
