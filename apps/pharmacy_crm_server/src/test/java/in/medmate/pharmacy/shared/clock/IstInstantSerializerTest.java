package in.medmate.pharmacy.shared.clock;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class IstInstantSerializerTest {

  @Test
  void writesTheKolkataOffset() throws Exception {
    ObjectMapper json = new ObjectMapper();
    SimpleModule module = new SimpleModule();
    module.addSerializer(Instant.class, new IstInstantSerializer());
    json.registerModule(module);

    assertThat(json.writeValueAsString(Instant.parse("2026-12-13T08:00:00Z")))
        .isEqualTo("\"2026-12-13T13:30:00+05:30\"");
  }
}
