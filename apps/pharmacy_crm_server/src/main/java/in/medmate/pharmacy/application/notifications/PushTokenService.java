package in.medmate.pharmacy.application.notifications;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.notifications.DevicePushToken;
import in.medmate.pharmacy.domain.notifications.Invalid;
import in.medmate.pharmacy.domain.notifications.PushTokenRules;
import in.medmate.pharmacy.domain.notifications.PushTokenRules.Prepared;
import in.medmate.pharmacy.persistence.notifications.DevicePushTokenRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PushTokenService {

  private final DevicePushTokenRepository tokens;
  private final AppClock clock;

  public PushTokenService(DevicePushTokenRepository tokens, AppClock clock) {
    this.tokens = tokens;
    this.clock = clock;
  }

  @Transactional
  public void save(AccountKind kind, JsonNode body) {
    UUID accountId = require(kind);
    Prepared prepared = check(() -> PushTokenRules.prepare(body));
    String audience = audience(kind);
    DevicePushToken row =
        tokens.findByAccountIdAndPlatform(accountId, prepared.platform()).orElse(null);
    if (row == null) {
      tokens.save(
          DevicePushToken.create(
              accountId, audience, prepared.platform(), prepared.token(), clock.instant()));
      return;
    }
    row.replace(audience, prepared.token(), clock.instant());
  }

  @Transactional
  public void delete(AccountKind kind, JsonNode body) {
    UUID accountId = require(kind);
    Prepared prepared = check(() -> PushTokenRules.prepare(body));
    tokens.deleteByAccountIdAndAudienceAndPlatformAndToken(
        accountId, audience(kind), prepared.platform(), prepared.token());
  }

  private UUID require(AccountKind kind) {
    Principal actor = CurrentPrincipal.require();
    if (!PushTokenRules.allowed(actor, kind)) {
      throw ApiException.forbidden(PushTokenRules.DENIED);
    }
    return actor.accountId();
  }

  private static String audience(AccountKind kind) {
    return kind == AccountKind.CUSTOMER ? Audience.CUSTOMER.name() : Audience.RIDER.name();
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
