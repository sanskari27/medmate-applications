package in.medmate.pharmacy.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
    controllers = ExceptionProbeController.class,
    excludeAutoConfiguration = {
      SecurityAutoConfiguration.class,
      SecurityFilterAutoConfiguration.class,
      UserDetailsServiceAutoConfiguration.class
    })
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class GlobalExceptionHandlerTest {

  @Autowired private MockMvc mvc;

  @Test
  void methodNotAllowedUsesTheEnvelope() throws Exception {
    mvc.perform(post("/probe/missing"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
        .andExpect(jsonPath("$.message").value("That action is not available on this address."));
  }

  @Test
  void notFoundUsesTheEnvelope() throws Exception {
    mvc.perform(get("/probe/missing"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("NOT_FOUND"))
        .andExpect(jsonPath("$.message").value("No row"));
  }

  @Test
  void serverFailureHidesTheExceptionText() throws Exception {
    MDC.put("log_type", "request");
    try {
      mvc.perform(get("/probe/boom"))
          .andExpect(status().isInternalServerError())
          .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
          .andExpect(jsonPath("$.message").value(GlobalExceptionHandler.UNEXPECTED));
    } finally {
      MDC.clear();
    }
    mvc.perform(get("/probe/boom"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.message").value(GlobalExceptionHandler.UNEXPECTED));
  }

  @Test
  void apiFailureAt500IsLoggedAsAnError() throws Exception {
    mvc.perform(get("/probe/down"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.message").value("down"));
  }

  @ParameterizedTest
  @CsvSource({
    "UPLOAD,413,PAYLOAD_TOO_LARGE",
    "DUPLICATE,409,CONFLICT",
    "STALE,409,CONFLICT",
    "LOCKED,503,UNAVAILABLE",
    "NO_CONNECTION,503,UNAVAILABLE",
    "not-a-kind,400,VALIDATION_ERROR"
  })
  void knownFailuresAreNotReportedAsCrashes(String kind, int status, String code) throws Exception {
    mvc.perform(get("/probe/failure/" + kind))
        .andExpect(status().is(status))
        .andExpect(jsonPath("$.code").value(code));
  }

  @Test
  void anotherContentTypeIsRefused() throws Exception {
    mvc.perform(post("/probe/valid").contentType(MediaType.TEXT_PLAIN).content("x"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
  }

  @Test
  void validationJoinsFieldMessages() throws Exception {
    mvc.perform(post("/probe/valid").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("name:")))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("id:")));
  }

  @Test
  void brokenJsonIsAValidationError() throws Exception {
    mvc.perform(post("/probe/valid").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.message").value("Invalid request body"));
  }

  @Test
  void badUuidNamesTheField() throws Exception {
    mvc.perform(
            post("/probe/valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ada\",\"id\":\"nope\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("id must be a valid UUID"));
  }

  @Test
  void badEnumNamesTheField() throws Exception {
    String id = UUID.randomUUID().toString();
    mvc.perform(
            post("/probe/valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ada\",\"id\":\"" + id + "\",\"kind\":\"NOPE\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("kind")));
  }

  @Test
  void nestedObjectIsAnInvalidJsonValue() throws Exception {
    String id = UUID.randomUUID().toString();
    mvc.perform(
            post("/probe/valid")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":{\"nested\":true},\"id\":\"" + id + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
  }

  @Test
  void readableJsonCoversEmptyPaths() {
    InvalidFormatException uuid = InvalidFormatException.from(null, "bad", "x", UUID.class);
    assertThat(GlobalExceptionHandler.readableJson(wrap(uuid))).isEqualTo("Must be a valid UUID");
    uuid.prependPath(new JsonMappingException.Reference(new Object(), "id"));
    uuid.prependPath(new JsonMappingException.Reference(new Object(), 0));
    assertThat(GlobalExceptionHandler.readableJson(wrap(uuid)))
        .isEqualTo("id must be a valid UUID");

    InvalidFormatException other = InvalidFormatException.from(null, "bad", "x", Integer.class);
    assertThat(GlobalExceptionHandler.readableJson(wrap(other))).isEqualTo("Invalid value format");
    other.prependPath(new JsonMappingException.Reference(null, "count"));
    assertThat(GlobalExceptionHandler.readableJson(wrap(other)))
        .isEqualTo("count: invalid value format");

    JsonMappingException mapping = new JsonMappingException(null, "bad");
    assertThat(GlobalExceptionHandler.readableJson(wrap(mapping)))
        .isEqualTo("Invalid request body");
    mapping.prependPath(new JsonMappingException.Reference(null, "name"));
    assertThat(GlobalExceptionHandler.readableJson(wrap(mapping)))
        .isEqualTo("name: invalid JSON value");

    assertThat(GlobalExceptionHandler.readableJson(wrap(new IllegalStateException("x"))))
        .isEqualTo("Invalid request body");
  }

  private static HttpMessageNotReadableException wrap(Throwable cause) {
    return new HttpMessageNotReadableException("bad", cause);
  }
}
