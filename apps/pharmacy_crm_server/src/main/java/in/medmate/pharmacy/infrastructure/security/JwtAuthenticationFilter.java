package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.web.ApiResponseWriter;
import in.medmate.pharmacy.shared.web.GlobalExceptionHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

  private final AccessTokenCodec tokens;
  private final AccountDirectory accounts;

  public JwtAuthenticationFilter(AccessTokenCodec tokens, AccountDirectory accounts) {
    this.tokens = tokens;
    this.accounts = accounts;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return post(request, "/auth/admin-bootstrap");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    try {
      if (authenticate(request, response)) {
        chain.doFilter(request, response);
      }
    } finally {
      CurrentPrincipal.clear();
      MDC.remove("account_id");
      SecurityContextHolder.clearContext();
    }
  }

  private boolean authenticate(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.startsWith("Bearer ")) {
      return true;
    }
    String raw = header.substring("Bearer ".length()).trim();
    if (raw.isEmpty()) {
      return true;
    }
    Principal principal;
    try {
      AccessTokenCodec.AccessToken token = tokens.parse(raw);
      principal = accounts.signedIn(token.accountId(), token.epoch()).on(token.session());
    } catch (ApiException exception) {
      if (credential(request) || banner(request)) {
        return true;
      }
      reject(response, "Session was not accepted.");
      return false;
    } catch (DataAccessException | TransactionException exception) {
      // A 401 here would sign the user out because the database is busy.
      log.error("Account could not be loaded", exception);
      ApiResponseWriter.write(
          response, HttpStatus.SERVICE_UNAVAILABLE, "UNAVAILABLE", GlobalExceptionHandler.BUSY);
      return false;
    }
    if (post(request, "/auth/sign-out")) {
      accept(principal);
      return true;
    }
    if (principal.disabled()) {
      if (principal.kind() == AccountKind.PHARMACY_OWNER && post(request, "/auth/refresh")) {
        accept(principal);
        return true;
      }
      reject(response, "Session was not accepted.");
      return false;
    }
    if (principal.pharmacyRestricted()) {
      reject(response, "This pharmacy is restricted.");
      return false;
    }
    accept(principal);
    return true;
  }

  private static void accept(Principal principal) {
    CurrentPrincipal.set(principal);
    MDC.put("account_id", principal.accountId().toString());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
  }

  private static void reject(HttpServletResponse response, String message) throws IOException {
    ApiResponseWriter.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
  }

  private static boolean credential(HttpServletRequest request) {
    return post(request, "/auth/refresh")
        || post(request, "/auth/sign-out")
        || post(request, "/auth/otp/send")
        || post(request, "/auth/otp/verify")
        || post(request, "/auth/pin")
        || post(request, "/auth/recovery")
        || post(request, "/api/v1/leads");
  }

  private static boolean banner(HttpServletRequest request) {
    String path = request.getRequestURI();
    return "GET".equals(request.getMethod())
        && path.startsWith("/pharmacies/")
        && path.contains("/documents/coupon-");
  }

  private static boolean post(HttpServletRequest request, String path) {
    return "POST".equals(request.getMethod()) && path.equals(request.getRequestURI());
  }
}
