package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.web.ApiResponseWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class PharmacyGateFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !(authentication.getPrincipal() instanceof Principal principal)) {
      chain.doFilter(request, response);
      return;
    }
    boolean pharmacy =
        principal.kind() == AccountKind.PHARMACY_OWNER
            || principal.kind() == AccountKind.PHARMACY_STAFF;
    if (!pharmacy || "approved".equals(principal.verificationStatus()) || allowed(request)) {
      chain.doFilter(request, response);
      return;
    }
    ApiResponseWriter.write(
        response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Pharmacy is not approved");
  }

  static boolean allowed(HttpServletRequest request) {
    String path = request.getRequestURI();
    String method = request.getMethod();
    if (path.startsWith("/auth/") || path.startsWith("/actuator/")) {
      return true;
    }
    if (path.equals("/api/v1/leads") || path.startsWith("/api/v1/leads/")) {
      return true;
    }
    if (path.equals("/api/search")
        || path.equals("/api/products")
        || path.startsWith("/api/products/")) {
      return true;
    }
    if (path.equals("/api/v1/catalog") || path.startsWith("/api/v1/catalog/")) {
      return true;
    }
    if (path.equals("/api/v1/inventory-prep") || path.startsWith("/api/v1/inventory-prep/")) {
      return true;
    }
    if ("GET".equals(method) && "/pharmacy/verification".equals(path)) {
      return true;
    }
    if ("/pharmacy/application".equals(path) && ("GET".equals(method) || "POST".equals(method))) {
      return true;
    }
    if ("POST".equals(method) && "/pharmacy/profile".equals(path)) {
      return true;
    }
    return "GET".equals(method) && path.startsWith("/pharmacies/") && path.contains("/documents/");
  }
}
