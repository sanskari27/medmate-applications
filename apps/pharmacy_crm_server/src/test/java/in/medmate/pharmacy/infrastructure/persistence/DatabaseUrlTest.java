package in.medmate.pharmacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Constructor;
import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

  @Test
  void parsesJdbcAndPostgresUrls() {
    DatabaseUrls.JdbcTarget jdbc = DatabaseUrls.parse("  jdbc:postgresql://localhost/db");
    assertThat(jdbc.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost/db");
    assertThat(jdbc.username()).isNull();

    DatabaseUrls.JdbcTarget full =
        DatabaseUrls.parse(
            "postgres://ada:p%40ss@db.internal:5433/pharmacy_crm_server?sslmode=require");
    assertThat(full.jdbcUrl())
        .isEqualTo("jdbc:postgresql://db.internal:5433/pharmacy_crm_server?sslmode=require");
    assertThat(full.username()).isEqualTo("ada");
    assertThat(full.password()).isEqualTo("p@ss");

    DatabaseUrls.JdbcTarget defaults =
        DatabaseUrls.parse("postgresql://ada:secret@db.internal/pharmacy_crm_server");
    assertThat(defaults.jdbcUrl())
        .isEqualTo("jdbc:postgresql://db.internal:5432/pharmacy_crm_server");
  }

  @Test
  void rejectsMalformedUrls() {
    assertThatThrownBy(() -> DatabaseUrls.parse(null)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("  ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("https://ada:secret@localhost/db"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("localhost"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("not a url"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(DatabaseUrls.parse("postgres://ada:secret@db.internal:5432/db?").jdbcUrl())
        .isEqualTo("jdbc:postgresql://db.internal:5432/db");
    assertThatThrownBy(() -> DatabaseUrls.parse("postgres://localhost/db"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("postgres://ada@localhost/db"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> DatabaseUrls.parse("postgres://ada:secret@/db"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void resolvePrefersTheDeployUrl() {
    DatabaseUrls.JdbcTarget fromDeploy =
        DataSourceSettings.resolve(
            "postgres://ada:secret@db:5432/pharmacy_crm_server", "", "fallback", "fallback-pass");
    assertThat(fromDeploy.username()).isEqualTo("ada");
    assertThat(fromDeploy.jdbcUrl()).contains("pharmacy_crm_server");

    DatabaseUrls.JdbcTarget fromJdbc =
        DataSourceSettings.resolve(
            "jdbc:postgresql://localhost/db", "ignored", "local", "local-pass");
    assertThat(fromJdbc.username()).isEqualTo("local");
    assertThat(fromJdbc.password()).isEqualTo("local-pass");

    DatabaseUrls.JdbcTarget fromSpring =
        DataSourceSettings.resolve("  ", "jdbc:postgresql://localhost/app", "local", "local-pass");
    assertThat(fromSpring.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost/app");
    assertThat(
            DataSourceSettings.resolve(null, "jdbc:postgresql://localhost/app", "local", "pw")
                .username())
        .isEqualTo("local");

    assertThatThrownBy(() -> DataSourceSettings.resolve("", "  ", "u", "p"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> DataSourceSettings.resolve(null, null, "u", "p"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void utilityConstructors() throws Exception {
    for (Class<?> type : new Class<?>[] {DatabaseUrls.class, DataSourceSettings.class}) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
  }
}
