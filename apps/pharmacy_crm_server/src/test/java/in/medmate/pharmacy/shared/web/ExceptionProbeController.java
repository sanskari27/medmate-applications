package in.medmate.pharmacy.shared.web;

import in.medmate.pharmacy.shared.exception.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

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

  @PostMapping("/probe/valid")
  public void valid(@Valid @RequestBody ProbeRequest body) {}

  public enum ProbeKind {
    ONE
  }

  public record ProbeRequest(@NotBlank String name, @NotNull UUID id, ProbeKind kind) {}
}
