package in.medmate.pharmacy.infrastructure.identity;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

// The logging aspect proxies this bean because DocumentStore lives under application.
public class S3DocumentStore implements DocumentStore {

  static final Duration URL_TTL = Duration.ofMinutes(15);

  private final S3Client s3;
  private final S3Presigner presigner;
  private final String bucket;
  private final String prefix;

  public S3DocumentStore(S3Client s3, S3Presigner presigner, String bucket, String prefix) {
    this.s3 = s3;
    this.presigner = presigner;
    this.bucket = bucket;
    this.prefix = prefix;
  }

  @Override
  public String put(UUID pharmacyId, String slot, byte[] body, String contentType) {
    String key =
        prefix + "/pharmacy-documents/" + pharmacyId + "/" + slot + "/" + UUID.randomUUID();
    s3.putObject(
        PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
        RequestBody.fromBytes(body));
    return key;
  }

  @Override
  public void delete(String objectKey) {
    s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
  }

  @Override
  public Optional<byte[]> get(String objectKey) {
    try {
      return Optional.of(
          s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(objectKey).build())
              .asByteArray());
    } catch (S3Exception exception) {
      if (exception.statusCode() == 404) {
        return Optional.empty();
      }
      throw exception;
    }
  }

  @Override
  public String url(String objectKey) {
    GetObjectPresignRequest request =
        GetObjectPresignRequest.builder()
            .signatureDuration(URL_TTL)
            .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(objectKey).build())
            .build();
    return presigner.presignGetObject(request).url().toExternalForm();
  }

  @Override
  public void close() {
    s3.close();
    presigner.close();
  }
}
