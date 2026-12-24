package in.medmate.pharmacy.launch;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** A database of an earlier version, in a schema of its own. */
abstract class OldDatabase {

  private final String schema;
  private final String before;
  private SingleConnectionDataSource connection;
  JdbcTemplate db;

  /**
   * @param before the version of the database that the test fills
   */
  OldDatabase(String name, String before) {
    this.schema = name + "_" + UUID.randomUUID().toString().replace("-", "");
    this.before = before;
  }

  @BeforeEach
  void oldDatabase() {
    String url = System.getenv("SPRING_DATASOURCE_URL");
    String own = url == null ? "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_server" : url;
    DriverManagerDataSource source =
        new DriverManagerDataSource(
            own + (own.contains("?") ? "&" : "?") + "currentSchema=" + schema,
            System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "postgres"),
            System.getenv().getOrDefault("SPRING_DATASOURCE_PASSWORD", "postgres"));
    flyway(source).target(before).load().migrate();
    connection =
        new SingleConnectionDataSource(
            source.getUrl(), source.getUsername(), source.getPassword(), true);
    db = new JdbcTemplate(connection);
  }

  @AfterEach
  void drop() {
    db.execute("drop schema " + schema + " cascade");
    connection.destroy();
  }

  /** To the newest version. */
  void migrate() {
    flyway(new DriverManagerDataSource(connection.getUrl(), user(), password())).load().migrate();
  }

  private FluentConfiguration flyway(DriverManagerDataSource source) {
    return Flyway.configure()
        .dataSource(source)
        .schemas(schema)
        .locations("classpath:db/migration")
        .configuration(java.util.Map.of("flyway.postgresql.transactional.lock", "false"));
  }

  String text(String sql) {
    return db.queryForObject(sql, String.class);
  }

  int number(String sql) {
    return db.queryForObject(sql, Integer.class);
  }

  private static String user() {
    return System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "postgres");
  }

  private static String password() {
    return System.getenv().getOrDefault("SPRING_DATASOURCE_PASSWORD", "postgres");
  }

  UUID account(String phone, String type, boolean disabled) {
    UUID id = UUID.randomUUID();
    db.update(
        "insert into account (id, phone, account_type, disabled, created_at)"
            + " values (?, ?, ?, ?, now())",
        id,
        phone,
        type,
        disabled);
    return id;
  }
}
