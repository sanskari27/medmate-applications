package in.medmate.pharmacy.infrastructure.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {

  private final String jwtSecret;
  private final Duration accessTtl;
  private final Duration refreshTtl;
  private final String bootstrapToken;

  public SecurityProperties(
      String jwtSecret, Duration accessTtl, Duration refreshTtl, String bootstrapToken) {
    this.jwtSecret = jwtSecret;
    this.accessTtl = accessTtl == null ? Duration.ofMinutes(15) : accessTtl;
    this.refreshTtl = refreshTtl == null ? Duration.ofDays(30) : refreshTtl;
    this.bootstrapToken = bootstrapToken == null ? "" : bootstrapToken;
  }

  public String getJwtSecret() {
    return jwtSecret;
  }

  public Duration getAccessTtl() {
    return accessTtl;
  }

  public Duration getRefreshTtl() {
    return refreshTtl;
  }

  public String getBootstrapToken() {
    return bootstrapToken;
  }
}
