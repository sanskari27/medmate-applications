package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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
  public String url(String objectKey) {
    String marker = "pharmacy-documents/";
    int at = objectKey.indexOf(marker);
    if (at < 0) {
      return objectKey;
    }
    String rest = objectKey.substring(at + marker.length());
    int pharmacyEnd = rest.indexOf('/');
    int slotEnd = pharmacyEnd < 0 ? -1 : rest.indexOf('/', pharmacyEnd + 1);
    if (pharmacyEnd <= 0 || slotEnd <= pharmacyEnd) {
      return objectKey;
    }
    return "/pharmacies/"
        + rest.substring(0, pharmacyEnd)
        + "/documents/"
        + rest.substring(pharmacyEnd + 1, slotEnd);
  }
}
