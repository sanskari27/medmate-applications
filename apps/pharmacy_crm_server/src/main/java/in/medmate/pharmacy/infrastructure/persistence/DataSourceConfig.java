package in.medmate.pharmacy.infrastructure.persistence;

import com.zaxxer.hikari.HikariDataSource;
import in.medmate.pharmacy.infrastructure.persistence.DatabaseUrls.JdbcTarget;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

@Configuration
public class DataSourceConfig {

  @Bean
  @Primary
  DataSource dataSource(Environment environment) {
    JdbcTarget target =
        DataSourceSettings.resolve(
            environment.getProperty("DATABASE_URL", ""),
            environment.getProperty("spring.datasource.url", ""),
            environment.getProperty("spring.datasource.username", ""),
            environment.getProperty("spring.datasource.password", ""));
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
    return dataSource;
  }
}
