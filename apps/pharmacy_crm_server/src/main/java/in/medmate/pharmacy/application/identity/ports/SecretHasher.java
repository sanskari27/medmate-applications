package in.medmate.pharmacy.application.identity.ports;

public interface SecretHasher {

  String hash(String raw);

  boolean matches(String raw, String hash);

  String sha256(String raw);

  String otpCode();

  String refreshToken();

  /** Random characters of this alphabet. */
  String random(String alphabet, int length);
}
