package in.medmate.pharmacy.shared.web;

import in.medmate.pharmacy.shared.exception.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestController
public class ExceptionProbeController {

  @GetMapping("/probe/missing")
  public void missing() {
    throw ApiException.notFound("No row");
  }

  @GetMapping("/probe/boom")
  public void boom() {
    throw new IllegalStateException("secret failure");
  }

  @GetMapping("/probe/down")
  public void down() {
    throw ApiException.internalError("down");
  }

  @GetMapping("/probe/failure/{kind}")
  public void failure(@PathVariable FailureKind kind) {
    throw switch (kind) {
      case UPLOAD -> new MaxUploadSizeExceededException(1);
      case DUPLICATE -> new DataIntegrityViolationException("dup");
      case STALE -> new OptimisticLockingFailureException("stale");
      case LOCKED -> new CannotAcquireLockException("locked");
      case NO_CONNECTION -> new CannotCreateTransactionException("pool");
    };
  }

  public enum FailureKind {
    UPLOAD,
    DUPLICATE,
    STALE,
    LOCKED,
    NO_CONNECTION
  }

  @PostMapping("/probe/valid")
  public void valid(@Valid @RequestBody ProbeRequest body) {}

  public enum ProbeKind {
    ONE
  }

  public record ProbeRequest(@NotBlank String name, @NotNull UUID id, ProbeKind kind) {}
}
