package in.medmate.pharmacy.infrastructure.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.uploads")
public record UploadProperties(
    String bucket,
    String prefix,
    String region,
    String endpoint,
    String publicEndpoint,
    String accessKey,
    String secretKey,
    Boolean forcePathStyle) {

  public UploadProperties {
    prefix = folder(prefix);
  }

  private static String folder(String value) {
    if (value == null || value.isBlank()) {
      return "app-uploads/pharmacy-crm";
    }
    while (value.endsWith("/")) {
      value = value.substring(0, value.length() - 1);
    }
    while (value.startsWith("/")) {
      value = value.substring(1);
    }
    if (value.isBlank()) {
      return "app-uploads/pharmacy-crm";
    }
    return value;
  }
}
