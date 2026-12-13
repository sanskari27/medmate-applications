package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.customer.Invalid;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.Map;
import java.util.function.Supplier;

final class CustomerBodies {

  private static final ObjectMapper JSON =
      new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  CustomerBodies() {}

  static Map<String, Object> fields(JsonNode body, String message) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw ApiException.badRequest(message);
    }
    return JSON.convertValue(body, MAP);
  }

  static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
