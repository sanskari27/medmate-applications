package in.medmate.pharmacy.infrastructure.startup;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Stops a production start that would drop codes, lose files or store bank numbers unprotected. */
@Component
@Profile("prod")
public class ProductionSettings {

  public ProductionSettings(
      @Value("${app.sms.api-key:}") String smsKey,
      @Value("${app.uploads.bucket:}") String bucket,
      @Value("${app.security.data-key:}") String dataKey) {
    require(smsKey, "MEDMATE_SMS_API_KEY");
    require(bucket, "S3_BUCKET");
    require(dataKey, "MEDMATE_DATA_KEY");
  }

  private static void require(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(name + " is required in production");
    }
  }
}
