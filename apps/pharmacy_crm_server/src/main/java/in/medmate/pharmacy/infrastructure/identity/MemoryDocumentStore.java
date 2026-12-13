package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class MemoryDocumentStore implements DocumentStore {

  private final ConcurrentHashMap<String, byte[]> objects = new ConcurrentHashMap<>();

  @Override
  public String put(UUID pharmacyId, String slot, byte[] body, String contentType) {
    String key = "pharmacy-documents/" + pharmacyId + "/" + slot + "/" + UUID.randomUUID();
    objects.put(key, body.clone());
    return key;
  }

  @Override
  public void delete(String objectKey) {
    objects.remove(objectKey);
  }

  @Override
  public Optional<byte[]> get(String objectKey) {
    byte[] body = objects.get(objectKey);
    if (body == null) {
      return Optional.empty();
    }
    return Optional.of(body.clone());
  }

  @Override
  public String url(UUID pharmacyId, String slot) {
    return "/pharmacies/" + pharmacyId + "/documents/" + slot;
  }
}
