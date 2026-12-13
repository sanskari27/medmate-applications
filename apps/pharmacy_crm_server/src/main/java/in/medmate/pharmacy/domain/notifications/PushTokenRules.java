package in.medmate.pharmacy.domain.notifications;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.Locale;

public final class PushTokenRules {

  public static final String TOKEN_REQUIRED = "Token is required";
  public static final String TOKEN_INVALID = "Token is not valid";
  public static final String PLATFORM_REQUIRED = "Platform is required";
  public static final String PLATFORM_UNKNOWN = "Platform is not recognised";
  public static final String DENIED = "This action is not allowed.";

  PushTokenRules() {}

  public record Prepared(String token, String platform) {}

  public static Prepared prepare(JsonNode body) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw new Invalid(TOKEN_REQUIRED);
    }
    JsonNode token = body.get("token");
    if (token == null || token.isNull() || !token.isTextual()) {
      throw new Invalid(TOKEN_REQUIRED);
    }
    String value = token.asText().trim();
    if (value.length() < 20 || value.length() > 4096 || whitespace(value)) {
      throw new Invalid(TOKEN_INVALID);
    }
    JsonNode platform = body.get("platform");
    if (platform == null || platform.isNull() || !platform.isTextual()) {
      throw new Invalid(PLATFORM_REQUIRED);
    }
    String name = platform.asText().trim().toUpperCase(Locale.ROOT);
    if (!"IOS".equals(name) && !"ANDROID".equals(name)) {
      throw new Invalid(PLATFORM_UNKNOWN);
    }
    return new Prepared(value, name);
  }

  public static boolean allowed(Principal principal, AccountKind kind) {
    return principal != null && !principal.disabled() && principal.kind() == kind;
  }

  private static boolean whitespace(String value) {
    for (int i = 0; i < value.length(); i++) {
      if (Character.isWhitespace(value.charAt(i))) {
        return true;
      }
    }
    return false;
  }
}
