package in.medmate.pharmacy.feature.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

public final class JsonBodies {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private JsonBodies() {}

  public static Map<String, Object> object(JsonNode body) {
    if (body == null || !body.isObject()) {
      return Map.of();
    }
    return MAPPER.convertValue(body, MAP);
  }
}
