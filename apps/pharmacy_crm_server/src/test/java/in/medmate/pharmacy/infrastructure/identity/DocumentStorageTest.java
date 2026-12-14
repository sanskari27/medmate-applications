package in.medmate.pharmacy.infrastructure.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class DocumentStorageTest {

  @Test
  void blankBucketKeepsTheFileAndLinksTheDownloadRoute() {
    UUID pharmacyId = UUID.fromString("6c318588-e3db-46a4-8cd2-09a586221080");
    String slot = "coupon-b97e7da5303e4c5a9658115c91bd1d40";
    DocumentStore store =
        new DocumentStorageConfig()
            .documentStore(new UploadProperties("", null, null, null, null, null, null, null));

    assertThat(store).isInstanceOf(MemoryDocumentStore.class);
    store.close();
    String key = store.put(pharmacyId, slot, new byte[] {1, 2}, "image/png");
    assertThat(store.get(key)).contains(new byte[] {1, 2});
    assertThat(store.url(key)).isEqualTo("/pharmacies/" + pharmacyId + "/documents/" + slot);
    store.delete(key);
    assertThat(store.get(key)).isEmpty();
    MemoryDocumentStore memory = new MemoryDocumentStore();
    assertThat(memory.url("pharmacy-documents/only")).isEqualTo("pharmacy-documents/only");
    assertThat(memory.url("pharmacy-documents/abc/")).isEqualTo("pharmacy-documents/abc/");
    assertThat(new UploadProperties("bucket", null, null, null, null, null, null, null).prefix())
        .isEqualTo("app-uploads/pharmacy-crm");
    assertThat(new UploadProperties("bucket", " ", null, null, null, null, null, null).prefix())
        .isEqualTo("app-uploads/pharmacy-crm");
    assertThat(new UploadProperties("bucket", "/", null, null, null, null, null, null).prefix())
        .isEqualTo("app-uploads/pharmacy-crm");
    assertThat(
            new UploadProperties(
                    "bucket", "/app-uploads/pharmacy-crm/", null, null, null, null, null, null)
                .prefix())
        .isEqualTo("app-uploads/pharmacy-crm");
  }

  @Test
  void objectBytesFollowTheStoredKey() {
    S3Client s3 = mock(S3Client.class);
    S3DocumentStore store =
        new S3DocumentStore(s3, mock(S3Presigner.class), "pharmacy-crm", "prefix");
    UUID pharmacyId = UUID.fromString("6c318588-e3db-46a4-8cd2-09a586221080");
    String key = store.put(pharmacyId, "logo", new byte[] {9}, "image/png");
    assertThat(key).startsWith("prefix/pharmacy-documents/" + pharmacyId + "/logo/");
    store.delete(key);
    when(s3.getObjectAsBytes(any(GetObjectRequest.class)))
        .thenReturn(
            ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), new byte[] {9}));
    assertThat(store.get(key)).contains(new byte[] {9});
    S3Exception.Builder missing = S3Exception.builder();
    missing.statusCode(404).message("missing");
    when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(missing.build());
    assertThat(store.get(key)).isEmpty();
    S3Exception.Builder failed = S3Exception.builder();
    failed.statusCode(500).message("down");
    S3Exception down = (S3Exception) failed.build();
    when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(down);
    assertThatThrownBy(() -> store.get(key)).isSameAs(down);
  }

  @Test
  void clientFollowsEachUploadSetting() {
    DocumentStore memory = S3StorageClients.open(null);
    assertThat(memory).isInstanceOf(MemoryDocumentStore.class);
    memory.close();
    open(
        new UploadProperties(
            "pharmacy-crm", "app", null, null, null, "key", "secretsecretsecret", false));
    open(
        new UploadProperties(
            "pharmacy-crm",
            "app",
            "us-east-1",
            "http://storage:3900/",
            null,
            "key",
            "secretsecretsecret",
            null));
    open(
        new UploadProperties(
            "pharmacy-crm", "app", "us-east-1", null, null, null, "secret", false));
    open(new UploadProperties("pharmacy-crm", "app", "us-east-1", null, null, "key", null, false));
    open(new UploadProperties("pharmacy-crm", "app", "us-east-1", null, null, null, null, false));
  }

  private static void open(UploadProperties uploads) {
    try (DocumentStore store = S3StorageClients.open(uploads)) {
      assertThat(store).isInstanceOf(S3DocumentStore.class);
    }
  }

  @Test
  void configuredBucketSignsTheStoredObjectForThePublicEndpoint() {
    UploadProperties uploads =
        new UploadProperties(
            "pharmacy-crm",
            "app-uploads/pharmacy-crm/",
            "ap-south-1",
            "http://storage:3900",
            "https://storage.medmate.in",
            "garage-access",
            "garage-secret-garage-secret",
            true);
    String key =
        "app-uploads/pharmacy-crm/pharmacy-documents/6c318588-e3db-46a4-8cd2-09a586221080/coupon-b97e7da5303e4c5a9658115c91bd1d40/file";

    try (DocumentStore store = S3StorageClients.open(uploads)) {
      assertThat(store).isInstanceOf(S3DocumentStore.class);
      assertThat(uploads.prefix()).isEqualTo("app-uploads/pharmacy-crm");
      String decoded = URLDecoder.decode(store.url(key), StandardCharsets.UTF_8);
      assertThat(decoded).startsWith("https://storage.medmate.in/pharmacy-crm/" + key);
      assertThat(decoded).contains("X-Amz-Expires=900");
      assertThat(store.url(key)).doesNotContain("storage:3900");
    }
  }
}
