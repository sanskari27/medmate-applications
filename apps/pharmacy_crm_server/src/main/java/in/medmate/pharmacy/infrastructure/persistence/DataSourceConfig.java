package in.medmate.pharmacy.infrastructure.persistence;

import com.zaxxer.hikari.HikariDataSource;
import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

@Configuration
public class DataSourceConfig {

  @Bean
  @Primary
  DataSource dataSource(Environment environment) {
    JdbcTarget target = target(environment);
    HikariDataSource dataSource = new HikariDataSource();
    dataSource.setJdbcUrl(target.jdbcUrl());
    dataSource.setUsername(target.username());
    dataSource.setPassword(target.password());
    dataSource.setMaximumPoolSize(
        environment.getProperty("app.datasource.pool-size", Integer.class, 10));
    Duration timeout =
        environment.getProperty(
            "app.datasource.connection-timeout", Duration.class, Duration.ofSeconds(10));
    dataSource.setConnectionTimeout(timeout.toMillis());
    dataSource.setMinimumIdle(1);
    dataSource.addDataSourceProperty("options", DataSourceSettings.SESSION_LIMITS);
    return dataSource;
  }

  /** Index builds run longer than a request may, so migrations get their own connections. */
  @Bean
  FlywayConfigurationCustomizer migrationConnections(Environment environment) {
    JdbcTarget target = target(environment);
    return flyway -> flyway.dataSource(target.jdbcUrl(), target.username(), target.password());
  }

  private static JdbcTarget target(Environment environment) {
    return DataSourceSettings.resolve(
        environment.getProperty("DATABASE_URL", ""),
        environment.getProperty("spring.datasource.url", ""),
        environment.getProperty("spring.datasource.username", ""),
        environment.getProperty("spring.datasource.password", ""));
  }
}
