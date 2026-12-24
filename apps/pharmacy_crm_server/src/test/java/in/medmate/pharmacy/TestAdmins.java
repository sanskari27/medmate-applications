package in.medmate.pharmacy;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * An admin who signs in with an SMS code. The bootstrap route is closed as soon as one admin is
 * active, and all tests share one database.
 */
public final class TestAdmins {

  private TestAdmins() {}

  /**
   * @param national ten digits
   */
  public static void add(JdbcTemplate jdbc, String national) {
    jdbc.update(
        "insert into account (id, phone, account_type, disabled, created_at)"
            + " values (?, ?, 'admin', false, now())",
        UUID.randomUUID(),
        "+91" + national);
  }
}
