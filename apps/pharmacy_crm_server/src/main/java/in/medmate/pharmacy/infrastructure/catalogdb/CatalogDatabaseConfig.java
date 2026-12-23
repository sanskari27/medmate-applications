package in.medmate.pharmacy.infrastructure.catalogdb;

import com.zaxxer.hikari.HikariDataSource;
import in.medmate.pharmacy.infrastructure.persistence.DataSourceSettings;
import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;
import in.medmate.pharmacy.infrastructure.persistence.PharmacyJpaConfig;
import java.time.Duration;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.boot.orm.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableJpaRepositories(
    basePackages = "in.medmate.pharmacy.persistence.catalog",
    entityManagerFactoryRef = "catalogEntityManagerFactory",
    transactionManagerRef = "catalogTransactionManager")
public class CatalogDatabaseConfig {

  @Bean(name = "catalogDataSource")
  DataSource catalogDataSource(Environment environment) {
    JdbcTarget target = target(environment);
    HikariDataSource dataSource = new HikariDataSource();
    dataSource.setJdbcUrl(target.jdbcUrl());
    dataSource.setUsername(target.username());
    dataSource.setPassword(target.password());
    dataSource.setPoolName("catalog");
    dataSource.setMaximumPoolSize(4);
    dataSource.setMinimumIdle(1);
    dataSource.setConnectionTimeout(Duration.ofSeconds(10).toMillis());
    dataSource.addDataSourceProperty("options", DataSourceSettings.SESSION_LIMITS);
    return dataSource;
  }

  private static JdbcTarget target(Environment environment) {
    return CatalogDatabaseSettings.require(
        environment.getProperty("spring.catalog.datasource.url", ""),
        environment.getProperty("spring.catalog.datasource.username", ""),
        environment.getProperty("spring.catalog.datasource.password", ""));
  }

  @Bean
  org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer catalogFlywayInitializer(
      Environment environment) {
    JdbcTarget target = target(environment);
    Flyway flyway =
        Flyway.configure()
            .dataSource(target.jdbcUrl(), target.username(), target.password())
            .locations("classpath:db/catalog")
            .baselineOnMigrate(false)
            // V3 builds indexes concurrently. A transactional lock makes that wait forever.
            .configuration(Map.of("flyway.postgresql.transactional.lock", "false"))
            .load();
    return new org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer(flyway);
  }

  @Bean(name = "catalogEntityManagerFactory")
  @DependsOn("catalogFlywayInitializer")
  LocalContainerEntityManagerFactoryBean catalogEntityManagerFactory(
      EntityManagerFactoryBuilder builder,
      @Qualifier("catalogDataSource") DataSource dataSource,
      HibernateProperties hibernateProperties,
      JpaProperties jpaProperties) {
    return builder
        .dataSource(dataSource)
        .packages("in.medmate.pharmacy.domain.catalog")
        .persistenceUnit("catalog")
        .properties(PharmacyJpaConfig.hibernate(hibernateProperties, jpaProperties))
        .build();
  }

  @Bean(name = "catalogTransactionManager")
  PlatformTransactionManager catalogTransactionManager(
      @Qualifier("catalogEntityManagerFactory")
          jakarta.persistence.EntityManagerFactory entityManagerFactory) {
    return new JpaTransactionManager(entityManagerFactory);
  }
}
