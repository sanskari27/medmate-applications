package in.medmate.pharmacy.feature.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.FileDownload;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.RequestDetail;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.RequestList;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.RequestPage;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.UploadDetail;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.UploadList;
import in.medmate.pharmacy.application.prescriptions.PrescriptionService.UploadPage;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

class PrescriptionControllerTest {

  private final PrescriptionService prescriptions = mock(PrescriptionService.class);
  private final PrescriptionController controller = new PrescriptionController(prescriptions);
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void routesDelegate() throws Exception {
    UUID id = UUID.randomUUID();
    var body = json.readTree("{}");
    UploadDetail upload =
        new UploadDetail(
            id,
            id,
            null,
            "rx.pdf",
            "application/pdf",
            "pending",
            null,
            null,
            Instant.EPOCH,
            null,
            List.of(),
            List.of());
    UploadList uploads = new UploadList(List.of());
    RequestDetail request =
        new RequestDetail(
            id,
            id,
            null,
            "Example",
            null,
            1,
            "unsure",
            null,
            "asap",
            null,
            id,
            "Home",
            "+919000000000",
            null,
            "pending",
            null,
            null,
            null,
            null,
            Instant.EPOCH,
            null);
    RequestList requests = new RequestList(List.of());
    Cart cart = mock(Cart.class);
    when(prescriptions.upload(
            List.of(new PrescriptionService.IncomingFile(new byte[] {1}, "rx.pdf"))))
        .thenReturn(upload);
    when(prescriptions.file(id, 0))
        .thenReturn(new FileDownload(new byte[] {1, 2}, "application/pdf"));
    when(prescriptions.file(id, 1)).thenReturn(new FileDownload(new byte[] {3}, "image/jpeg"));
    when(prescriptions.listOwnUploads()).thenReturn(uploads);
    when(prescriptions.ownUpload(id)).thenReturn(upload);
    when(prescriptions.file(id)).thenReturn(new FileDownload(new byte[] {1, 2}, "application/pdf"));
    when(prescriptions.addUpload(id)).thenReturn(cart);
    UploadPage uploadPage = new UploadPage(List.of(), 1, 25, 0);
    RequestPage requestPage = new RequestPage(List.of(), 1, 25, 0);
    when(prescriptions.listUploads("pending", "1", "25")).thenReturn(uploadPage);
    when(prescriptions.staffUpload(id)).thenReturn(upload);
    when(prescriptions.staffRequest(id)).thenReturn(request);
    when(prescriptions.decideUpload(id, body)).thenReturn(upload);
    when(prescriptions.createRequest(body)).thenReturn(request);
    when(prescriptions.listOwnRequests()).thenReturn(requests);
    when(prescriptions.cancelRequest(id)).thenReturn(request);
    when(prescriptions.addRequest(id)).thenReturn(cart);
    when(prescriptions.listRequests(null, null, null)).thenReturn(requestPage);
    when(prescriptions.decideRequest(id, body)).thenReturn(request);

    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getOriginalFilename()).thenReturn("rx.pdf");
    when(file.getBytes()).thenReturn(new byte[] {1});
    assertThat(controller.upload(new MultipartFile[] {file}).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.ownFilePage(id, 1).getBody()).containsExactly(3);
    assertThat(controller.filePage(id, 1).getBody()).containsExactly(3);
    assertThat(controller.ownUploads().getBody().data()).isSameAs(uploads);
    assertThat(controller.ownUpload(id).getBody().data()).isSameAs(upload);
    assertThat(controller.ownFile(id).getHeaders().getCacheControl()).isEqualTo("no-store");
    assertThat(controller.ownFile(id).getHeaders().getFirst(HttpHeaders.CONTENT_TYPE))
        .isEqualTo("application/pdf");
    assertThat(controller.file(id).getBody()).containsExactly(1, 2);
    assertThat(controller.addUpload(id).getBody().data()).isSameAs(cart);
    assertThat(controller.uploads("pending", "1", "25").getBody().data()).isSameAs(uploadPage);
    assertThat(controller.staffUpload(id).getBody().data()).isSameAs(upload);
    assertThat(controller.staffRequest(id).getBody().data()).isSameAs(request);
    assertThat(controller.decideUpload(id, body).getBody().data()).isSameAs(upload);
    assertThat(controller.createRequest(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.ownRequests().getBody().data()).isSameAs(requests);
    assertThat(controller.cancel(id).getBody().data()).isSameAs(request);
    assertThat(controller.addRequest(id).getBody().data()).isSameAs(cart);
    assertThat(controller.requests(null, null, null).getBody().data()).isSameAs(requestPage);
    assertThat(controller.decideRequest(id, body).getBody().data().status()).isEqualTo("pending");

    assertThatThrownBy(() -> controller.upload(null))
        .isInstanceOf(ApiException.class)
        .hasMessage(PrescriptionRules.CHOOSE);
    assertThatThrownBy(() -> controller.upload(new MultipartFile[0]))
        .hasMessage(PrescriptionRules.CHOOSE);
    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(true);
    assertThatThrownBy(() -> controller.upload(new MultipartFile[] {empty}))
        .hasMessage(PrescriptionRules.CHOOSE);
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getBytes()).thenThrow(new IOException("closed"));
    assertThatThrownBy(() -> controller.upload(new MultipartFile[] {broken}))
        .hasMessage(PrescriptionRules.CHOOSE);
    assertThatThrownBy(() -> controller.upload(new MultipartFile[] {null}))
        .hasMessage(PrescriptionRules.CHOOSE);
  }
}
