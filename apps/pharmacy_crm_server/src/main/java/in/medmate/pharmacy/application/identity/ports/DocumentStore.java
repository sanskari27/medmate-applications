package in.medmate.pharmacy.application.identity.ports;

import java.util.Optional;
import java.util.UUID;

public interface DocumentStore extends AutoCloseable {

  String put(UUID pharmacyId, String slot, byte[] body, String contentType);

  void delete(String objectKey);

  Optional<byte[]> get(String objectKey);

  String url(String objectKey);

  @Override
  default void close() {}
}
