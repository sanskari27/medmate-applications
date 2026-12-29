package in.medmate.pharmacy.infrastructure.persistence;

import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateProperties;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateSettings;
import org.springframework.boot.autoconfigure.orm.jpa.JpaProperties;
import org.springframework.boot.orm.jpa.EntityManagerFactoryBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableJpaRepositories(
    basePackages = {
      "in.medmate.pharmacy.persistence.identity",
      "in.medmate.pharmacy.persistence.leads",
      "in.medmate.pharmacy.persistence.support",
      "in.medmate.pharmacy.persistence.teamchat",
      "in.medmate.pharmacy.persistence.employees",
      "in.medmate.pharmacy.persistence.distributors",
      "in.medmate.pharmacy.persistence.expenses",
      "in.medmate.pharmacy.persistence.stock",
      "in.medmate.pharmacy.persistence.offers",
      "in.medmate.pharmacy.persistence.prep",
      "in.medmate.pharmacy.persistence.billing",
      "in.medmate.pharmacy.persistence.crm",
      "in.medmate.pharmacy.persistence.customer",
      "in.medmate.pharmacy.persistence.coupons",
      "in.medmate.pharmacy.persistence.cart",
      "in.medmate.pharmacy.persistence.care",
      "in.medmate.pharmacy.persistence.prescriptions",
      "in.medmate.pharmacy.persistence.approvals",
      "in.medmate.pharmacy.persistence.audit",
      "in.medmate.pharmacy.persistence.privacy",
      "in.medmate.pharmacy.persistence.notifications",
      "in.medmate.pharmacy.persistence.messages",
      "in.medmate.pharmacy.persistence.riders",
      "in.medmate.pharmacy.persistence.orders",
      "in.medmate.pharmacy.persistence.hospital",
      "in.medmate.pharmacy.persistence.reports"
    },
    entityManagerFactoryRef = "entityManagerFactory",
    transactionManagerRef = "transactionManager")
public class PharmacyJpaConfig {

  // Catalog's FlywayMigrationInitializer suppresses Boot's, so pharmacy scripts run here.
  @Bean
  FlywayMigrationInitializer pharmacyFlywayInitializer(
      @Qualifier("dataSource") DataSource dataSource) {
    Flyway flyway =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .baselineOnMigrate(false)
            // V37 builds indexes concurrently. A transactional lock makes that wait forever.
            .configuration(Map.of("flyway.postgresql.transactional.lock", "false"))
            .load();
    return new FlywayMigrationInitializer(flyway);
  }

  // A catalog EntityManagerFactory suppresses Boot's auto factory, so the pharmacy one is declared
  // here.
  @Bean
  @Primary
  @DependsOn("pharmacyFlywayInitializer")
  LocalContainerEntityManagerFactoryBean entityManagerFactory(
      EntityManagerFactoryBuilder builder,
      @Qualifier("dataSource") DataSource dataSource,
      HibernateProperties hibernateProperties,
      JpaProperties jpaProperties) {
    return builder
        .dataSource(dataSource)
        .packages(
            "in.medmate.pharmacy.domain.identity",
            "in.medmate.pharmacy.domain.leads",
            "in.medmate.pharmacy.domain.support",
            "in.medmate.pharmacy.domain.teamchat",
            "in.medmate.pharmacy.domain.employees",
            "in.medmate.pharmacy.domain.distributors",
            "in.medmate.pharmacy.domain.expenses",
            "in.medmate.pharmacy.domain.stock",
            "in.medmate.pharmacy.domain.offers",
            "in.medmate.pharmacy.domain.prep",
            "in.medmate.pharmacy.domain.billing",
            "in.medmate.pharmacy.domain.crm",
            "in.medmate.pharmacy.domain.customer",
            "in.medmate.pharmacy.domain.coupons",
            "in.medmate.pharmacy.domain.cart",
            "in.medmate.pharmacy.domain.care",
            "in.medmate.pharmacy.domain.prescriptions",
            "in.medmate.pharmacy.domain.approvals",
            "in.medmate.pharmacy.domain.audit",
            "in.medmate.pharmacy.domain.privacy",
            "in.medmate.pharmacy.domain.notifications",
            "in.medmate.pharmacy.domain.messages",
            "in.medmate.pharmacy.domain.riders",
            "in.medmate.pharmacy.domain.orders",
            "in.medmate.pharmacy.domain.hospital",
            "in.medmate.pharmacy.domain.reports")
        .persistenceUnit("pharmacy")
        .properties(hibernate(hibernateProperties, jpaProperties))
        .build();
  }

  @Bean
  @Primary
  PlatformTransactionManager transactionManager(
      @Qualifier("entityManagerFactory")
          jakarta.persistence.EntityManagerFactory entityManagerFactory) {
    return new JpaTransactionManager(entityManagerFactory);
  }

  public static Map<String, Object> hibernate(
      HibernateProperties hibernateProperties, JpaProperties jpaProperties) {
    return hibernateProperties.determineHibernateProperties(
        jpaProperties.getProperties(), new HibernateSettings());
  }
}
