package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.shared.web.ApiResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    ApiResponseWriter.write(
        response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sign in to continue.");
  }
}
