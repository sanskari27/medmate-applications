package in.medmate.pharmacy.infrastructure.security;

import java.util.Arrays;
import java.util.List;
import org.springframework.web.cors.CorsConfiguration;

public final class CorsSettings {

  private CorsSettings() {}

  public static List<String> parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }
    return Arrays.stream(raw.split(","))
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .toList();
  }

  public static CorsConfiguration configuration(String raw) {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(parse(raw));
    configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE"));
    configuration.setAllowedHeaders(List.of("*"));
    configuration.setAllowCredentials(true);
    return configuration;
  }
}
