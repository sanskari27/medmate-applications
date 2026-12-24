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

  private static final String EPOCH = "epoch";
  private static final String SESSION = "session";

  private final SecretKey key;
  private final java.time.Duration ttl;
  private final AppClock clock;

  public AccessTokenCodec(SecurityProperties properties, AppClock clock) {
    this.key = HmacKeys.require(properties.getJwtSecret());
    this.ttl = properties.getAccessTtl();
    this.clock = clock;
  }

  /**
   * @param epoch the number of the account that ends its earlier tokens, see {@code Account}
   * @param session the signed-in device, so that a person finds the own one in a list. It opens
   *     nothing. Null in a token from before this was added
   */
  public record AccessToken(UUID accountId, int epoch, UUID session) {}

  public String issue(UUID accountId, int epoch, UUID session) {
    Instant now = clock.instant();
    return Jwts.builder()
        .subject(accountId.toString())
        .claim(EPOCH, epoch)
        .claim(SESSION, session.toString())
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(ttl)))
        .signWith(key)
        .compact();
  }

  public AccessToken parse(String token) {
    if (token == null || token.isBlank()) {
      throw ApiException.unauthorized("Sign in to continue.");
    }
    try {
      Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
      Integer epoch = claims.get(EPOCH, Integer.class);
      // A token from before the release that added the number belongs to a person who stays in.
      String session = claims.get(SESSION, String.class);
      return new AccessToken(
          accountId(claims.getSubject()),
          epoch == null ? 0 : epoch,
          session == null ? null : UUID.fromString(session));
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
