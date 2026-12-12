package in.medmate.clinic_server.config;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration
@Profile({"local", "prod", "it"})
public class ClinicDataSourceConfig {

    @Bean
    DataSource dataSource(Environment environment) {
        String databaseUrl = environment.getProperty("DATABASE_URL", "");
        DatabaseUrls.JdbcTarget target;
        if (!databaseUrl.isBlank()) {
            target = DatabaseUrls.parse(databaseUrl);
        } else {
            target = new DatabaseUrls.JdbcTarget(
                    environment.getRequiredProperty("spring.datasource.url"),
                    environment.getRequiredProperty("spring.datasource.username"),
                    environment.getRequiredProperty("spring.datasource.password"));
        }
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(target.jdbcUrl());
        dataSource.setUsername(
                target.username() == null
                        ? environment.getRequiredProperty("spring.datasource.username")
                        : target.username());
        dataSource.setPassword(
                target.password() == null
                        ? environment.getRequiredProperty("spring.datasource.password")
                        : target.password());
        return dataSource;
    }
}
