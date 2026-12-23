package in.medmate.pharmacy.infrastructure.startup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.shared.security.SecretText;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class SecretBackfillTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

  @Test
  void encryptsOldPlainNumbers() {
    SecretText secrets = new SecretText(Base64.getEncoder().encodeToString(new byte[32]));
    SecretBackfill backfill = new SecretBackfill(jdbc, secrets);
    backfill.run(null);
    when(jdbc.queryForList(contains("select distinct pan from employee"), eq(String.class)))
        .thenReturn(List.of("ABCDE1234F"));
    when(jdbc.update(any(String.class), any(Object.class), any(Object.class))).thenReturn(1);
    backfill.run(null);
    ArgumentCaptor<Object> stored = ArgumentCaptor.forClass(Object.class);
    verify(jdbc)
        .update(
            eq("update employee set pan = ? where pan = ?"), stored.capture(), eq("ABCDE1234F"));
    assertThat(secrets.convertToEntityAttribute((String) stored.getValue()))
        .isEqualTo("ABCDE1234F");
  }

  @Test
  void doesNothingWithoutAKey() {
    new SecretBackfill(jdbc, new SecretText("")).run(null);
    verifyNoInteractions(jdbc);
  }
}
