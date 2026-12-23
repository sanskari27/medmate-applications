package in.medmate.pharmacy.shared.web;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  static final String UNEXPECTED =
      "The pharmacy server failed while handling this request. Try again.";

  public static final String BUSY = "The server is busy. Try again in a moment.";

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ApiResponse<?>> handleApiException(ApiException exception) {
    int status = exception.getStatus().value();
    if (status >= 500) {
      log.error(
          "status={} code={} message={}", status, exception.getCode(), exception.getMessage());
    } else {
      log.debug(
          "status={} code={} message={}", status, exception.getCode(), exception.getMessage());
    }
    return json(
        exception.getStatus(), ApiResponse.error(exception.getCode(), exception.getMessage()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<?>> handleValidation(
      MethodArgumentNotValidException exception) {
    String message =
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.joining(", "));
    log.debug("Validation error: {}", message);
    return json(HttpStatus.BAD_REQUEST, ApiResponse.error("VALIDATION_ERROR", message));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiResponse<?>> handleUnreadable(
      HttpMessageNotReadableException exception) {
    log.warn("Unreadable request body: {}", exception.getMostSpecificCause().getMessage());
    return json(
        HttpStatus.BAD_REQUEST, ApiResponse.error("VALIDATION_ERROR", readableJson(exception)));
  }

  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<ApiResponse<?>> handleMissing(Exception exception) {
    log.debug("No route: {}", exception.getMessage());
    return json(
        HttpStatus.NOT_FOUND, ApiResponse.error("NOT_FOUND", "That address does not exist."));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ApiResponse<?>> handleMethod(
      HttpRequestMethodNotSupportedException exception) {
    log.debug("Method not allowed: {}", exception.getMessage());
    return json(
        HttpStatus.BAD_REQUEST,
        ApiResponse.error("BAD_REQUEST", "That action is not available on this address."));
  }

  @ExceptionHandler({
    MethodArgumentTypeMismatchException.class,
    ServletRequestBindingException.class,
    MissingServletRequestPartException.class
  })
  public ResponseEntity<ApiResponse<?>> handleArgument(Exception exception) {
    log.debug("Request value was not accepted: {}", exception.getMessage());
    return json(
        HttpStatus.BAD_REQUEST,
        ApiResponse.error("VALIDATION_ERROR", "A value in the request is missing or not valid."));
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ApiResponse<?>> handleMediaType(
      HttpMediaTypeNotSupportedException exception) {
    log.debug("Content type not supported: {}", exception.getMessage());
    return json(
        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
        ApiResponse.error("UNSUPPORTED_MEDIA_TYPE", "That content type is not supported."));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiResponse<?>> handleUploadSize(MaxUploadSizeExceededException exception) {
    log.debug("Upload too large: {}", exception.getMessage());
    return json(
        HttpStatus.PAYLOAD_TOO_LARGE,
        ApiResponse.error("PAYLOAD_TOO_LARGE", "The file is too large."));
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    OptimisticLockingFailureException.class
  })
  public ResponseEntity<ApiResponse<?>> handleConflict(DataAccessException exception) {
    log.warn("Write conflict", exception);
    return json(
        HttpStatus.CONFLICT,
        ApiResponse.error("CONFLICT", "This was changed at the same time. Refresh and try again."));
  }

  @ExceptionHandler({
    CannotCreateTransactionException.class,
    DataAccessResourceFailureException.class,
    TransientDataAccessException.class
  })
  public ResponseEntity<ApiResponse<?>> handleBusy(Exception exception) {
    log.error("Database is not available", exception);
    return json(HttpStatus.SERVICE_UNAVAILABLE, ApiResponse.error("UNAVAILABLE", BUSY));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiResponse<?>> handleGeneric(Exception exception) {
    String previous = MDC.get("log_type");
    MDC.put("log_type", "crash_report");
    MDC.put("unhandled", "true");
    try {
      log.error("Unhandled exception", exception);
    } finally {
      MDC.remove("unhandled");
      if (previous != null) {
        MDC.put("log_type", previous);
      } else {
        MDC.remove("log_type");
      }
    }
    return json(HttpStatus.INTERNAL_SERVER_ERROR, ApiResponse.error("INTERNAL_ERROR", UNEXPECTED));
  }

  static String readableJson(HttpMessageNotReadableException exception) {
    Throwable cause = exception.getMostSpecificCause();
    if (cause instanceof InvalidFormatException invalid) {
      String field = fieldPath(invalid);
      if (UUID.class.equals(invalid.getTargetType())) {
        return field.isEmpty() ? "Must be a valid UUID" : field + " must be a valid UUID";
      }
      return field.isEmpty() ? "Invalid value format" : field + ": invalid value format";
    }
    if (cause instanceof JsonMappingException mapping) {
      String field = fieldPath(mapping);
      return field.isEmpty() ? "Invalid request body" : field + ": invalid JSON value";
    }
    return "Invalid request body";
  }

  private static String fieldPath(JsonMappingException exception) {
    return exception.getPath().stream()
        .map(JsonMappingException.Reference::getFieldName)
        .filter(Objects::nonNull)
        .collect(Collectors.joining("."));
  }

  private static ResponseEntity<ApiResponse<?>> json(HttpStatus status, ApiResponse<?> body) {
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
  }
}
