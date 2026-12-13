package in.medmate.pharmacy.application.identity.ports;

import java.util.UUID;

public interface AccessTokens {

  String issue(UUID accountId);

  long expiresInSeconds();

  long refreshSeconds();
}
