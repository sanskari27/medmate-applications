package in.medmate.pharmacy.catalog;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

public class CatalogDatabaseInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    Environment env = context.getEnvironment();
    // Slice tests have no Postgres. Only the it profile creates the catalog database.
    if (!env.matchesProfiles("it")) {
      return;
    }
    String url = env.getProperty("spring.catalog.datasource.url");
    if (url == null || url.isBlank()) {
      url = "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_catalog";
    }
    ensure(
        url,
        env.getProperty("spring.catalog.datasource.username", "postgres"),
        env.getProperty("spring.catalog.datasource.password", "postgres"));
  }

  static void ensure(String jdbcUrl, String username, String password) {
    int slash = jdbcUrl.lastIndexOf('/');
    if (!jdbcUrl.startsWith("jdbc:postgresql://") || slash < 0) {
      return;
    }
    int query = jdbcUrl.indexOf('?', slash);
    String name = jdbcUrl.substring(slash + 1, query < 0 ? jdbcUrl.length() : query);
    if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
      return;
    }
    String admin = jdbcUrl.substring(0, slash) + "/postgres";
    try (Connection connection = DriverManager.getConnection(admin, username, password);
        Statement statement = connection.createStatement()) {
      connection.setAutoCommit(true);
      try (ResultSet found =
          statement.executeQuery("select 1 from pg_database where datname = '" + name + "'")) {
        if (!found.next()) {
          statement.executeUpdate("create database " + name);
        }
      }
    } catch (SQLException ex) {
      throw new IllegalStateException("Could not prepare catalog database " + name, ex);
    }
  }
}
