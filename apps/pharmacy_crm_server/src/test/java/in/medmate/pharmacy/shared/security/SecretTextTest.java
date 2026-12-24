package in.medmate.pharmacy.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class SecretTextTest {

  private final SecretText secrets = new SecretText(key(32));

  @Test
  void storesNumbersEncryptedAndReadsThemBack() {
    String stored = secrets.convertToDatabaseColumn("123412341234");
    assertThat(stored).startsWith(SecretText.PREFIX).doesNotContain("123412341234");
    assertThat(secrets.convertToDatabaseColumn("123412341234")).isNotEqualTo(stored);
    assertThat(secrets.convertToEntityAttribute(stored)).isEqualTo("123412341234");
    assertThat(secrets.convertToDatabaseColumn(null)).isNull();
    assertThat(secrets.convertToEntityAttribute(null)).isNull();
  }

  @Test
  void oldPlainNumbersStayReadable() {
    assertThat(secrets.convertToEntityAttribute("123412341234")).isEqualTo("123412341234");
  }

  @Test
  void aChangedOrUnknownValueIsRefused() {
    String stored = secrets.convertToDatabaseColumn("123412341234");
    byte[] bytes = Base64.getDecoder().decode(stored.substring(SecretText.PREFIX.length()));
    bytes[bytes.length - 1] ^= 1;
    String changed = SecretText.PREFIX + Base64.getEncoder().encodeToString(bytes);
    assertThatThrownBy(() -> secrets.convertToEntityAttribute(changed))
        .isInstanceOf(SecretText.Unreadable.class);
    assertThatThrownBy(() -> secrets.convertToEntityAttribute(SecretText.PREFIX + "x"))
        .isInstanceOf(SecretText.Unreadable.class);
    SecretText none = new SecretText(" ");
    assertThat(none.enabled()).isFalse();
    assertThat(none.convertToDatabaseColumn("1")).isEqualTo("1");
    assertThatThrownBy(() -> none.convertToEntityAttribute(stored))
        .hasMessageContaining("MEDMATE_DATA_KEY");
    assertThatThrownBy(() -> new SecretText(key(16))).hasMessageContaining("32 bytes");
  }

  private static String key(int size) {
    return Base64.getEncoder().encodeToString(new byte[size]);
  }
}
