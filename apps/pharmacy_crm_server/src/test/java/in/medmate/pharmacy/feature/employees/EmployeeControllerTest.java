package in.medmate.pharmacy.feature.employees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.employees.EmployeeService;
import in.medmate.pharmacy.application.employees.EmployeeService.EmployeeBody;
import in.medmate.pharmacy.application.employees.EmployeeService.EmployeeList;
import in.medmate.pharmacy.application.employees.EmployeeService.Person;
import in.medmate.pharmacy.application.employees.EmployeeService.Photo;
import in.medmate.pharmacy.application.employees.EmployeeService.Secrets;
import in.medmate.pharmacy.application.employees.EmployeeService.StoredFile;
import in.medmate.pharmacy.application.employees.EmployeeService.Workplace;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class EmployeeControllerTest {

  private final EmployeeService employees = mock(EmployeeService.class);
  private final EmployeeController controller = new EmployeeController(employees);
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void routesDelegateAndDownloadsAreNotStored() throws Exception {
    new EmployeeForms();
    Person person =
        new Person(
            "EMP-001",
            "Anjali",
            "Pharmacist",
            null,
            "9886012345",
            null,
            null,
            null,
            null,
            "Full-time",
            0,
            "active",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            new Secrets("ABCDE1234F", null, null),
            new Photo("face.png", "image/png"),
            List.of());
    Workplace workplace = new Workplace("Example", "", "", "", "", "9000000000", null);
    EmployeeBody body = new EmployeeBody(workplace, person);
    EmployeeList list = new EmployeeList(workplace, List.of(person));
    when(employees.list()).thenReturn(list);
    when(employees.get("EMP-001")).thenReturn(body);
    when(employees.create(any(), any(), any(), any())).thenReturn(body);
    when(employees.update(any(), any(), any(), any(), any(), anyBoolean())).thenReturn(body);
    when(employees.photo("EMP-001")).thenReturn(new StoredFile(new byte[] {1, 2}, "image/png"));
    UUID documentId = UUID.randomUUID();
    when(employees.document("EMP-001", documentId))
        .thenReturn(new StoredFile(new byte[] {3}, "application/pdf"));

    assertThat(controller.list().getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.list().getBody().success()).isTrue();
    assertThat(controller.list().getBody().data()).isEqualTo(list);
    assertThat(controller.one("EMP-001").getBody().data().employee().id()).isEqualTo("EMP-001");
    assertThat(controller.create(json.readTree("{\"name\":\"Anjali\"}")).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.create(null).getBody().data()).isEqualTo(body);
    controller.createUpload(
        null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, null, null, null, null, null, null, null);
    controller.createUpload(
        "Anjali",
        "9886012345",
        "Pharmacist",
        "Counter",
        "a@b.c",
        "Road",
        "2020-01-02",
        "2024-01-02",
        "Full-time",
        "1200",
        "active",
        "ABCDE1234F",
        "234567890123",
        "HDFC",
        "Anjali",
        "001122",
        "HDFC0001234",
        "anjali@upi",
        "Raj",
        "9886012346",
        "note",
        "A+",
        file("face.png", new byte[] {1}),
        List.of(file("id.pdf", new byte[] {2})),
        List.of("Aadhaar card"));
    assertThat(
            controller
                .update("EMP-001", json.readTree("{\"phone\":\"9886012346\"}"))
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    when(employees.rejectShape())
        .thenReturn(ApiException.badRequest("Employee update must be a JSON object"));
    assertThatThrownBy(() -> controller.update("EMP-001", json.readTree("[1]")))
        .isInstanceOf(ApiException.class)
        .hasMessage("Employee update must be a JSON object");
    verify(employees, never()).update(eq("EMP-001"), any(), any(), any(), any(), eq(true));
    controller.updateUpload(
        "EMP-001", null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, null, null, null, null, null, null, null, null, null, null);
    controller.updateUpload(
        "EMP-001",
        "Anjali",
        "9886012345",
        "Pharmacist",
        "Counter",
        "a@b.c",
        "Road",
        "2020-01-02",
        "2024-01-02",
        "Full-time",
        "nope",
        "active",
        "ABCDE1234F",
        "234567890123",
        "HDFC",
        "Anjali",
        "001122",
        "HDFC0001234",
        "anjali@upi",
        "Raj",
        "9886012346",
        "note",
        "A+",
        "true",
        file("face.png", new byte[] {1}),
        List.of(file("id.pdf", new byte[] {2})),
        List.of("PAN card"));

    var photo = controller.photo("EMP-001");
    assertThat(photo.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(photo.getHeaders().getCacheControl())
        .isEqualTo(CacheControl.noStore().getHeaderValue());
    assertThat(photo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
    assertThat(photo.getBody()).containsExactly(1, 2);
    var document = controller.document("EMP-001", documentId);
    assertThat(document.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
    assertThat(document.getBody()).containsExactly(3);
  }

  @Test
  void formsReadJsonAndMultipart() throws Exception {
    assertThat(EmployeeForms.rejected(null)).isFalse();
    assertThat(EmployeeForms.rejected(json.readTree("{\"a\":1}"))).isFalse();
    assertThat(EmployeeForms.rejected(json.readTree("[1]"))).isTrue();
    assertThat(EmployeeForms.json(null)).isEmpty();
    assertThat(EmployeeForms.json(json.readTree("\"x\""))).isEmpty();
    assertThat(EmployeeForms.json(json.readTree("{\"name\":\"Anjali\",\"removePhoto\":true}")))
        .containsEntry("name", "Anjali")
        .doesNotContainKey("removePhoto");
    assertThat(EmployeeForms.removePhoto((com.fasterxml.jackson.databind.JsonNode) null)).isFalse();
    assertThat(EmployeeForms.removePhoto(json.readTree("[1]"))).isFalse();
    assertThat(EmployeeForms.removePhoto(json.readTree("{}"))).isFalse();
    assertThat(EmployeeForms.removePhoto(json.readTree("{\"removePhoto\":false}"))).isFalse();
    assertThat(EmployeeForms.removePhoto(json.readTree("{\"removePhoto\":\"true\"}"))).isFalse();
    assertThat(EmployeeForms.removePhoto(json.readTree("{\"removePhoto\":true}"))).isTrue();
    assertThat(EmployeeForms.removePhoto((String) null)).isFalse();
    assertThat(EmployeeForms.removePhoto("TRUE")).isTrue();
    assertThat(EmployeeForms.removePhoto("false")).isFalse();
    assertThat(
            EmployeeForms.fields(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null))
        .isEmpty();
    assertThat(
            EmployeeForms.fields(
                " Anjali ",
                "9886012345",
                "Pharmacist",
                "Counter",
                "a@b.c",
                "Road",
                "2020-01-02",
                "2024-01-02",
                "Full-time",
                " 12 ",
                "active",
                "ABCDE1234F",
                "234567890123",
                "HDFC",
                "Anjali",
                "001122",
                "HDFC0001234",
                "anjali@upi",
                "Raj",
                "9886012346",
                "note",
                "A+"))
        .containsEntry("name", " Anjali ")
        .containsEntry("salary", 12);
    assertThat(
            EmployeeForms.fields(
                "A", "1", "P", null, null, null, null, null, null, "nope", null, null, null, null,
                null, null, null, null, null, null, null, null))
        .containsEntry("salary", "nope");

    assertThat(EmployeeForms.file(null, "photo")).isNull();
    MultipartFile empty = mock(MultipartFile.class);
    when(empty.isEmpty()).thenReturn(true);
    assertThat(EmployeeForms.file(empty, "photo")).isNull();
    assertThat(EmployeeForms.file(file("  ", new byte[] {1}), "photo").fileName())
        .isEqualTo("photo");
    assertThat(EmployeeForms.file(file(null, new byte[] {1}), "photo").fileName())
        .isEqualTo("photo");
    assertThat(EmployeeForms.file(file(" face.png ", new byte[] {1}), "photo").fileName())
        .isEqualTo("face.png");
    MultipartFile nameless = mock(MultipartFile.class);
    when(nameless.isEmpty()).thenReturn(false);
    when(nameless.getOriginalFilename()).thenReturn(null);
    when(nameless.getBytes()).thenReturn(new byte[] {1});
    assertThat(EmployeeForms.file(nameless, "photo").fileName()).isEqualTo("photo");
    MultipartFile broken = mock(MultipartFile.class);
    when(broken.isEmpty()).thenReturn(false);
    when(broken.getOriginalFilename()).thenReturn("a.png");
    when(broken.getBytes()).thenThrow(new IOException("nope"));
    assertThatThrownBy(() -> EmployeeForms.file(broken, "photo"))
        .isInstanceOf(ApiException.class)
        .hasMessage("Upload could not be read.");
    assertThat(EmployeeForms.files(null)).isEmpty();
    assertThat(EmployeeForms.files(List.of())).isEmpty();
    assertThat(EmployeeForms.files(List.of(empty))).isEmpty();
    assertThat(EmployeeForms.files(List.of(file("id.pdf", new byte[] {4})))).hasSize(1);
  }

  private static MultipartFile file(String name, byte[] body) {
    return new MockMultipartFile("file", name, "application/octet-stream", body);
  }
}
