package in.medmate.pharmacy.infrastructure.catalogdb;

import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls;
import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;

public final class CatalogDatabaseSettings {

  private CatalogDatabaseSettings() {}

  public static JdbcTarget require(String url, String username, String password) {
    if (url == null || url.isBlank()) {
      throw new IllegalStateException("spring.catalog.datasource.url is required");
    }
    JdbcTarget parsed = DatabaseUrls.parse(url);
    String user = blank(parsed.username()) ? username : parsed.username();
    String pass = blank(parsed.password()) ? password : parsed.password();
    if (blank(user)) {
      throw new IllegalStateException("spring.catalog.datasource.username is required");
    }
    if (blank(pass)) {
      throw new IllegalStateException("spring.catalog.datasource.password is required");
    }
    return new JdbcTarget(parsed.jdbcUrl(), user, pass);
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
