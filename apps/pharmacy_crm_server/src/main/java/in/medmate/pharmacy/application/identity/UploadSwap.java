package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.identity.PharmacyChecks;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class UploadSwap {

  private static final Logger log = LoggerFactory.getLogger(UploadSwap.class);

  private final DocumentStore documents;

  public UploadSwap(DocumentStore documents) {
    this.documents = documents;
  }

  public record Plan(String slot, String contentType, byte[] body, String previousKey) {}

  public record Staged(String slot, String objectKey, String contentType, String previousKey) {}

  public List<Staged> stage(UUID pharmacyId, List<Plan> plans) {
    List<Staged> staged = new ArrayList<>();
    for (Plan plan : plans) {
      if (plan.body() == null || plan.body().length == 0) {
        continue;
      }
      String type = PharmacyChecks.media(plan.contentType());
      String key = documents.put(pharmacyId, plan.slot(), plan.body(), type);
      staged.add(new Staged(plan.slot(), key, type, plan.previousKey()));
    }
    return staged;
  }

  public void deletePrevious(List<String> keys) {
    for (String key : keys) {
      if (key == null || key.isBlank()) {
        continue;
      }
      try {
        documents.delete(key);
      } catch (RuntimeException exception) {
        log.warn("Stored file was not deleted", exception);
      }
    }
  }
}
