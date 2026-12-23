package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;

class LaunchApiIT extends LaunchIT {

  @Autowired private DataSource pharmacyData;

  @Autowired
  @Qualifier("catalogDataSource")
  private DataSource catalogData;

  @Test
  void bothDatabasesStopRunawayWork() {
    for (DataSource source : List.of(pharmacyData, catalogData)) {
      JdbcTemplate data = new JdbcTemplate(source);
      assertThat(data.queryForObject("show statement_timeout", String.class)).isEqualTo("30s");
      assertThat(data.queryForObject("show lock_timeout", String.class)).isEqualTo("5s");
      assertThat(data.queryForObject("show idle_in_transaction_session_timeout", String.class))
          .isEqualTo("1min");
    }
  }

  @Test
  void aFullPoolIsAServerProblemAndNotASignOut() throws Exception {
    Login customer = login("customer");
    HikariDataSource pool = pharmacyData.unwrap(HikariDataSource.class);
    long timeout = pool.getConnectionTimeout();
    List<Connection> held = new ArrayList<>();
    try {
      pool.getHikariConfigMXBean().setConnectionTimeout(1_000);
      for (int at = 0; at < pool.getMaximumPoolSize(); at++) {
        held.add(pool.getConnection());
      }
      Reply reply = call("GET", "/api/v1/customer/profile", null, customer.token());
      assertThat(reply.status()).isEqualTo(503);
    } finally {
      for (Connection connection : held) {
        connection.close();
      }
      pool.getHikariConfigMXBean().setConnectionTimeout(timeout);
    }
  }

  @Test
  void badInputIsTheCallersFault() throws Exception {
    Login owner = login("pharmacy");
    pharmacy(owner.id());
    assertThat(
            call("GET", "/api/v1/pharmacy/online-orders/not-a-uuid", null, owner.token()).status())
        .isEqualTo(400);
    assertThat(
            call(
                    "POST",
                    "/auth/refresh",
                    Map.of("refreshToken", "x"),
                    null,
                    "Content-Type",
                    "text/plain")
                .status())
        .isEqualTo(415);
  }

  @Test
  void metricsAndApiDocsAreNotForCustomers() throws Exception {
    Login customer = login("customer");
    Login admin = login("admin");
    assertThat(call("GET", "/v3/api-docs", null, null).status()).isEqualTo(401);
    assertThat(call("GET", "/v3/api-docs", null, customer.token()).status()).isEqualTo(403);
    assertThat(call("GET", "/actuator/prometheus", null, customer.token()).status()).isEqualTo(403);
    assertThat(call("GET", "/actuator/prometheus", null, admin.token()).status()).isNotEqualTo(403);
    assertThat(call("GET", "/actuator/health", null, null).status()).isEqualTo(200);
  }
}
