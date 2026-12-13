package in.medmate.pharmacy.infrastructure.catalogdb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;
import in.medmate.pharmacy.infrastructure.persistence.PharmacyJpaConfig;
import java.lang.reflect.Constructor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;

class CatalogDatabaseSettingsTest {

  @Test
  void requiresAUrlUserAndPassword() {
    JdbcTarget local =
        CatalogDatabaseSettings.require(
            "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_catalog", "postgres", "postgres");
    assertThat(local.jdbcUrl()).contains("pharmacy_crm_catalog");
    assertThat(local.username()).isEqualTo("postgres");
    assertThat(local.password()).isEqualTo("postgres");

    JdbcTarget deployed =
        CatalogDatabaseSettings.require(
            "postgres://ada:p%40ss@db.internal:5433/pharmacy_crm_catalog", " ", " ");
    assertThat(deployed.username()).isEqualTo("ada");
    assertThat(deployed.password()).isEqualTo("p@ss");

    assertThatThrownBy(() -> CatalogDatabaseSettings.require(null, "postgres", "postgres"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("spring.catalog.datasource.url is required");
    assertThatThrownBy(() -> CatalogDatabaseSettings.require("  ", "postgres", "postgres"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                CatalogDatabaseSettings.require("jdbc:postgresql://localhost/db", null, "postgres"))
        .hasMessage("spring.catalog.datasource.username is required");
    assertThatThrownBy(
            () ->
                CatalogDatabaseSettings.require("jdbc:postgresql://localhost/db", "  ", "postgres"))
        .hasMessage("spring.catalog.datasource.username is required");
    assertThatThrownBy(
            () ->
                CatalogDatabaseSettings.require("jdbc:postgresql://localhost/db", "postgres", null))
        .hasMessage("spring.catalog.datasource.password is required");
    assertThatThrownBy(
            () ->
                CatalogDatabaseSettings.require("jdbc:postgresql://localhost/db", "postgres", " "))
        .hasMessage("spring.catalog.datasource.password is required");
  }

  @Test
  void hibernatePropertiesAreBuiltForBothFactories() throws Exception {
    assertThat(PharmacyJpaConfig.hibernate(new HibernateProperties(), new JpaProperties()))
        .isNotNull();
    Constructor<?> constructor = CatalogDatabaseSettings.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }
}
