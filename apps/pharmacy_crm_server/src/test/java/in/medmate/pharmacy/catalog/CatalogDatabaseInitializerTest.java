package in.medmate.pharmacy.catalog;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class CatalogDatabaseInitializerTest {

  @Test
  void leavesTheCatalogAloneOutsideTheItProfile() {
    MockEnvironment env = new MockEnvironment();
    env.setProperty(
        "spring.catalog.datasource.url", "jdbc:postgresql://127.0.0.1:1/pharmacy_crm_catalog");
    ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
    when(context.getEnvironment()).thenReturn(env);

    assertThatCode(() -> new CatalogDatabaseInitializer().initialize(context))
        .doesNotThrowAnyException();
  }

  @Test
  void itProfileStillPreparesTheCatalogDatabase() {
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("it");
    env.setProperty(
        "spring.catalog.datasource.url", "jdbc:postgresql://127.0.0.1:1/pharmacy_crm_catalog");
    ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
    when(context.getEnvironment()).thenReturn(env);

    assertThatThrownBy(() -> new CatalogDatabaseInitializer().initialize(context))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("pharmacy_crm_catalog");
  }
}
