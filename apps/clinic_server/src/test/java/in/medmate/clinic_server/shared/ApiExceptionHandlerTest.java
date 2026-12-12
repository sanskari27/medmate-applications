package in.medmate.clinic_server.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApiExceptionHandlerTest {

    @Test
    void userDetailNamesTheFieldAndTheUnreadableCause() throws Exception {
        assertThat(ApiExceptionHandler.userDetail(List.of()))
                .isEqualTo("A field is missing or invalid. Check the form and try again.");
        assertThat(ApiExceptionHandler.userDetail(List.of(new ApiProblem.Field("email", "Enter an email address."))))
                .isEqualTo("Enter an email address.");

        JsonParser parser = new JsonFactory().createParser("{\"extra\":true}");
        parser.nextToken();
        UnrecognizedPropertyException unknown =
                UnrecognizedPropertyException.from(parser, "unused", "extra", List.of());
        assertThat(ApiExceptionHandler.unreadableDetail(unknown))
                .isEqualTo("Remove \"extra\". That field is not accepted.");
        assertThat(ApiExceptionHandler.unreadableDetail(new IllegalArgumentException("nope")))
                .isEqualTo("Send a JSON object. This body could not be read.");
    }
}
