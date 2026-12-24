package in.medmate.pharmacy.infrastructure.startup;

import in.medmate.pharmacy.shared.security.SecretText;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Encrypts numbers that were stored before encryption existed. Safe to run again. */
@Component
public class SecretBackfill implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(SecretBackfill.class);
  private static final List<String[]> COLUMNS =
      List.of(
          new String[] {"rider_profile", "aadhaar_number"},
          new String[] {"rider_profile", "pan_number"},
          new String[] {"rider_profile", "account_number"},
          new String[] {"rider_cashout", "account_number"},
          new String[] {"rider_bank_change", "new_account_number"},
          new String[] {"rider_bank_change", "new_upi_id"},
          new String[] {"rider_bank_change", "old_account_number"},
          new String[] {"rider_bank_change", "old_upi_id"},
          new String[] {"pharmacy_bank_change", "new_account_number"},
          new String[] {"pharmacy_bank_change", "new_upi_id"},
          new String[] {"pharmacy_bank_change", "old_account_number"},
          new String[] {"pharmacy_bank_change", "old_upi_id"},
          new String[] {"approval_request", "saved"},
          new String[] {"employee", "aadhaar"},
          new String[] {"employee", "pan"},
          new String[] {"employee", "account_number"});

  private final JdbcTemplate jdbc;
  private final SecretText secrets;

  public SecretBackfill(JdbcTemplate jdbc, SecretText secrets) {
    this.jdbc = jdbc;
    this.secrets = secrets;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    if (!secrets.enabled()) {
      return;
    }
    int changed = 0;
    for (String[] column : COLUMNS) {
      List<String> plain =
          jdbc.queryForList(
              "select distinct %2$s from %1$s where %2$s not like '%3$s%%'"
                  .formatted(column[0], column[1], SecretText.PREFIX),
              String.class);
      for (String value : plain) {
        changed +=
            jdbc.update(
                "update %1$s set %2$s = ? where %2$s = ?".formatted(column[0], column[1]),
                secrets.convertToDatabaseColumn(value),
                value);
      }
    }
    if (changed > 0) {
      log.info("Encrypted {} stored numbers", changed);
    }
  }
}
