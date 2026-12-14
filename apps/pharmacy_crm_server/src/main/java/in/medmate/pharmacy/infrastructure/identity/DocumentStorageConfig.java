package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(UploadProperties.class)
public class DocumentStorageConfig {

  @Bean(destroyMethod = "close")
  DocumentStore documentStore(UploadProperties uploads) {
    return S3StorageClients.open(uploads);
  }
}
