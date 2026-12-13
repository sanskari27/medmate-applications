package in.medmate.pharmacy.infrastructure.persistence;

import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;

public final class DataSourceSettings {

  private DataSourceSettings() {}

  public static JdbcTarget resolve(
      String databaseUrl, String jdbcUrl, String username, String password) {
    if (databaseUrl != null && !databaseUrl.isBlank()) {
      JdbcTarget parsed = DatabaseUrls.parse(databaseUrl);
      String user = parsed.username() == null ? username : parsed.username();
      String pass = parsed.password() == null ? password : parsed.password();
      return new JdbcTarget(parsed.jdbcUrl(), user, pass);
    }
    if (jdbcUrl == null || jdbcUrl.isBlank()) {
      throw new IllegalStateException("spring.datasource.url is required");
    }
    return new JdbcTarget(jdbcUrl, username, password);
  }
}
