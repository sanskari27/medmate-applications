package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.AccessTokens;
import in.medmate.pharmacy.infrastructure.security.AccessTokenCodec;
import in.medmate.pharmacy.infrastructure.security.SecurityProperties;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class JwtAccessTokens implements AccessTokens {

  private final AccessTokenCodec codec;
  private final SecurityProperties properties;

  public JwtAccessTokens(AccessTokenCodec codec, SecurityProperties properties) {
    this.codec = codec;
    this.properties = properties;
  }

  @Override
  public String issue(UUID accountId, int epoch, UUID session) {
    return codec.issue(accountId, epoch, session);
  }

  @Override
  public long expiresInSeconds() {
    return properties.getAccessTtl().toSeconds();
  }

  @Override
  public long refreshSeconds() {
    return properties.getRefreshTtl().toSeconds();
  }
}
