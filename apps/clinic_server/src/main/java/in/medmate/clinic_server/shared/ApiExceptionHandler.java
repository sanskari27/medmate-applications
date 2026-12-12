package in.medmate.clinic_server.shared;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiProblem.class)
    ProblemDetail problem(ApiProblem exception, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
        problem.setTitle(exception.title());
        problem.setProperty("code", exception.code());
        problem.setProperty("requestId", ProblemResponses.requestId(request));
        if (!exception.fields().isEmpty()) {
            problem.setProperty("fields", exception.fields());
        }
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<ApiProblem.Field> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiProblem.Field(error.getField(), fieldDetail(error.getField())))
                .toList();
        return validation(userDetail(fields), request, fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException exception, HttpServletRequest request) {
        return validation(unreadableDetail(exception.getMostSpecificCause()), request, List.of());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception exception, HttpServletRequest request) throws Exception {
        if (exception instanceof ErrorResponse) {
            throw exception;
        }
        String requestId = ProblemResponses.requestId(request);
        log.error("Unhandled error {}", requestId, exception);
        String detail = "The clinic server failed while handling this request. Try again.";
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, detail);
        problem.setTitle(detail);
        problem.setProperty("code", "unexpected_error");
        problem.setProperty("requestId", requestId);
        return problem;
    }

    static String userDetail(List<ApiProblem.Field> fields) {
        String detail = fields.stream()
                .map(ApiProblem.Field::detail)
                .filter(text -> text != null && !text.isBlank())
                .distinct()
                .collect(Collectors.joining(" "));
        if (detail.isBlank()) {
            return "A field is missing or invalid. Check the form and try again.";
        }
        return detail;
    }

    static String unreadableDetail(Throwable cause) {
        if (cause instanceof UnrecognizedPropertyException unknown) {
            String name = unknown.getPropertyName();
            if (name != null && !name.isBlank()) {
                return "Remove \"" + name + "\". That field is not accepted.";
            }
        }
        if (cause instanceof JsonParseException) {
            return "Send valid JSON. This body could not be parsed.";
        }
        if (cause instanceof MismatchedInputException) {
            return "Send a JSON object. A value had the wrong type.";
        }
        return "Send a JSON object. This body could not be read.";
    }

    private static ProblemDetail validation(String detail, HttpServletRequest request, List<ApiProblem.Field> fields) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setTitle(detail);
        problem.setProperty("code", "validation_failed");
        problem.setProperty("requestId", ProblemResponses.requestId(request));
        if (!fields.isEmpty()) {
            problem.setProperty("fields", fields);
        }
        return problem;
    }

    private static String fieldDetail(String name) {
        return switch (name) {
            case "displayName" -> "Enter a name.";
            case "email" -> "Enter an email address.";
            case "phone" -> "Enter a phone number.";
            case "code" -> "Enter the 6-digit code.";
            case "pin" -> "Enter a 4-digit PIN.";
            case "role" -> "Enter a role.";
            case "refreshToken" -> "Enter a refresh token.";
            default -> "Enter a valid value for " + name + ".";
        };
    }
}
