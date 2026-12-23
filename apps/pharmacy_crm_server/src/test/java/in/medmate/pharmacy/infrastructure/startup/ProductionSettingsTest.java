package in.medmate.pharmacy.infrastructure.startup;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ProductionSettingsTest {

  @Test
  void productionNeedsSmsAndDocumentStorage() {
    assertThatThrownBy(() -> new ProductionSettings(null, "bucket", "data"))
        .hasMessageContaining("MEDMATE_SMS_API_KEY");
    assertThatThrownBy(() -> new ProductionSettings("key", "", "data"))
        .hasMessageContaining("S3_BUCKET");
    assertThatThrownBy(() -> new ProductionSettings("key", "bucket", ""))
        .hasMessageContaining("MEDMATE_DATA_KEY");
    assertThatCode(() -> new ProductionSettings("key", "bucket", "data"))
        .doesNotThrowAnyException();
  }
}
