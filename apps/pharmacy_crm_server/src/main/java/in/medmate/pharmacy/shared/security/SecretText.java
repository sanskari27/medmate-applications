package in.medmate.pharmacy.shared.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Encrypts identity and bank numbers in the database. Text without the prefix is an old plain value
 * and is still readable.
 *
 * <p>shortcut: one key and no rotation, add a key id after the prefix when a key must change
 */
@Component
@Converter
public class SecretText implements AttributeConverter<String, String> {

  public static final String PREFIX = "enc1:";
  private static final int NONCE = 12;

  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  public SecretText(@Value("${app.security.data-key:}") String encoded) {
    this.key = encoded.isBlank() ? null : key(encoded);
  }

  public boolean enabled() {
    return key != null;
  }

  /** The value is damaged, or was written with another key. Trying again does not help. */
  public static final class Unreadable extends IllegalStateException {
    Unreadable(String message, Throwable cause) {
      super(message, cause);
    }
  }

  @Override
  public String convertToDatabaseColumn(String plain) {
    if (plain == null || key == null) {
      return plain;
    }
    byte[] nonce = new byte[NONCE];
    random.nextBytes(nonce);
    byte[] sealed = run(Cipher.ENCRYPT_MODE, nonce, plain.getBytes(StandardCharsets.UTF_8));
    byte[] stored = ByteBuffer.allocate(NONCE + sealed.length).put(nonce).put(sealed).array();
    return PREFIX + Base64.getEncoder().encodeToString(stored);
  }

  @Override
  public String convertToEntityAttribute(String stored) {
    if (stored == null || !stored.startsWith(PREFIX)) {
      return stored;
    }
    if (key == null) {
      throw new Unreadable("MEDMATE_DATA_KEY is needed to read stored numbers", null);
    }
    try {
      ByteBuffer bytes =
          ByteBuffer.wrap(Base64.getDecoder().decode(stored.substring(PREFIX.length())));
      byte[] nonce = new byte[NONCE];
      bytes.get(nonce);
      byte[] sealed = new byte[bytes.remaining()];
      bytes.get(sealed);
      return new String(run(Cipher.DECRYPT_MODE, nonce, sealed), StandardCharsets.UTF_8);
    } catch (RuntimeException exception) {
      throw new Unreadable("A stored number could not be read", exception);
    }
  }

  private byte[] run(int mode, byte[] nonce, byte[] input) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, key, new GCMParameterSpec(128, nonce));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("The cipher refused a stored number", exception);
    }
  }

  private static SecretKeySpec key(String encoded) {
    byte[] bytes = Base64.getDecoder().decode(encoded.trim());
    if (bytes.length != 32) {
      throw new IllegalStateException("MEDMATE_DATA_KEY must be 32 bytes in base64");
    }
    return new SecretKeySpec(bytes, "AES");
  }
}
