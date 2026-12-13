package in.medmate.pharmacy.infrastructure.security;

import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class AccessTokenCodec {

  private final SecretKey key;
  private final java.time.Duration ttl;
  private final AppClock clock;

  public AccessTokenCodec(SecurityProperties properties, AppClock clock) {
    this.key = HmacKeys.require(properties.getJwtSecret());
    this.ttl = properties.getAccessTtl();
    this.clock = clock;
  }

  public String issue(UUID accountId) {
    Instant now = clock.instant();
    return Jwts.builder()
        .subject(accountId.toString())
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(ttl)))
        .signWith(key)
        .compact();
  }

  public UUID parse(String token) {
    if (token == null || token.isBlank()) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    try {
      Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      return accountId(claims.getSubject());
    } catch (ApiException exception) {
      throw exception;
    } catch (RuntimeException exception) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
  }

  static UUID accountId(String subject) {
    if (subject == null) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    if (subject.isBlank()) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    try {
      return UUID.fromString(subject);
    } catch (IllegalArgumentException exception) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
  }
}
