package in.medmate.pharmacy.shared.clock;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.jackson.JsonComponent;

@JsonComponent
public class IstInstantSerializer extends JsonSerializer<Instant> {

  static final ZoneId IST = ZoneId.of("Asia/Kolkata");

  @Override
  public void serialize(Instant value, JsonGenerator gen, SerializerProvider serializers)
      throws IOException {
    gen.writeString(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(value.atZone(IST)));
  }
}
