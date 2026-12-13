package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.shared.web.ApiResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

public class ApiAccessDeniedHandler implements AccessDeniedHandler {

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    ApiResponseWriter.write(
        response, HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have access to this.");
  }
}
