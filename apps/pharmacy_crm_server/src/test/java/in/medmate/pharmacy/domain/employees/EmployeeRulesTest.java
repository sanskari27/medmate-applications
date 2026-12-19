package in.medmate.pharmacy.domain.employees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.employees.EmployeeRules.Checked;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Intent;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Patch;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Upload;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmployeeRulesTest {

  private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
  private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
  private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
  private static final byte[] PDF = "%PDF".getBytes(StandardCharsets.US_ASCII);

  @Test
  void codesSkipGapsAndPadUntilOneThousand() {
    new EmployeeRules();
    assertThat(EmployeeRules.nextCode(null)).isEqualTo("EMP-001");
    assertThat(EmployeeRules.nextCode(List.of())).isEqualTo("EMP-001");
    assertThat(EmployeeRules.nextCode(List.of("EMP-001", "EMP-003", "nope", "EMP-001")))
        .isEqualTo("EMP-004");
    assertThat(EmployeeRules.nextCode(List.of("EMP-0", "EMP-", "EMP-x"))).isEqualTo("EMP-001");
    assertThat(EmployeeRules.nextCode(java.util.Arrays.asList("EMP-002", null)))
        .isEqualTo("EMP-003");
    assertThat(EmployeeRules.nextCode(List.of("EMP-999"))).isEqualTo("EMP-1000");
    assertThat(EmployeeRules.nextCode(List.of("EMP-1000"))).isEqualTo("EMP-1001");
    assertThat(EmployeeRules.nextCode(List.of("EMP-2147483648"))).isEqualTo("EMP-001");
    assertThat(EmployeeRules.sequence(null)).isEqualTo(Integer.MAX_VALUE);
    assertThat(EmployeeRules.sequence("EMP-001")).isEqualTo(1);
    assertThat(EmployeeRules.sequence("EMP-x")).isEqualTo(Integer.MAX_VALUE);
    assertThat(EmployeeRules.sequence("nope")).isEqualTo(Integer.MAX_VALUE);
  }

  @Test
  void createDefaultsAndUpdateTouchesOnlyPresentFields() {
    Patch created =
        EmployeeRules.create(
            Map.of("name", " Anjali ", "phone", "9886012345", "position", " Pharmacist "));
    assertThat(created.text("name")).isEqualTo("Anjali");
    assertThat(created.text("phone")).isEqualTo("9886012345");
    assertThat(created.text("position")).isEqualTo("Pharmacist");
    assertThat(created.text("employment")).isEqualTo("Full-time");
    assertThat(created.text("status")).isEqualTo("active");
    assertThat(created.salary()).isZero();
    assertThat(created.has("department")).isFalse();
    assertThat(created.has("email")).isFalse();

    Map<String, Object> full = new HashMap<>();
    full.put("name", "Anjali");
    full.put("phone", "9886012345");
    full.put("position", "Owner");
    full.put("department", " Night counter ");
    full.put("email", "a@b.c");
    full.put("address", " Road ");
    full.put("dob", "2020-02-29");
    full.put("joinedOn", "2024-01-02");
    full.put("employment", "Contract");
    full.put("salary", Integer.MAX_VALUE);
    full.put("status", "inactive");
    full.put("pan", "abcde1234f");
    full.put("aadhaar", "234567890123");
    full.put("bankName", "HDFC");
    full.put("accountName", "Anjali");
    full.put("accountNumber", "001122");
    full.put("ifsc", "hdfc0001234");
    full.put("upi", "anjali@upi");
    full.put("emergencyName", "Raj");
    full.put("emergencyPhone", "9886012346");
    full.put("note", " note ");
    full.put("bloodGroup", "A\u2212");
    Patch all = EmployeeRules.create(full);
    assertThat(all.text("department")).isEqualTo("Night counter");
    assertThat(all.text("pan")).isEqualTo("ABCDE1234F");
    assertThat(all.text("ifsc")).isEqualTo("HDFC0001234");
    assertThat(all.text("bloodGroup")).isEqualTo("A\u2212");
    assertThat(all.date("dob")).isEqualTo(LocalDate.of(2020, 2, 29));
    assertThat(all.salary()).isEqualTo(Integer.MAX_VALUE);
    assertThat(all.text("note")).isEqualTo("note");

    Patch phone = EmployeeRules.update(Map.of("phone", "9886012346"));
    assertThat(phone.has("phone")).isTrue();
    assertThat(phone.has("name")).isFalse();
    assertThat(phone.has("salary")).isFalse();
    assertThat(phone.has("status")).isFalse();
    assertThat(phone.isEmpty()).isFalse();
    assertThat(EmployeeRules.update(Map.of()).isEmpty()).isTrue();

    Patch cleared = EmployeeRules.update(Map.of("department", "  ", "email", "", "dob", " "));
    assertThat(cleared.has("department")).isTrue();
    assertThat(cleared.text("department")).isNull();
    assertThat(cleared.text("email")).isNull();
    assertThat(cleared.date("dob")).isNull();
  }

  @Test
  void rejectsImpossibleShapesAndUnknownCatalogs() {
    assertInvalid(
        Map.of("phone", "9886012345", "position", "Pharmacist"), EmployeeRules.NAME_REQUIRED);
    assertInvalid(
        Map.of("name", " ", "phone", "9886012345", "position", "Pharmacist"),
        EmployeeRules.NAME_REQUIRED);
    assertInvalid(
        Map.of("name", 1, "phone", "9886012345", "position", "Pharmacist"),
        EmployeeRules.NAME_REQUIRED);
    assertInvalid(Map.of("name", "Anjali", "position", "Pharmacist"), EmployeeRules.PHONE_REQUIRED);
    assertInvalid(
        Map.of("name", "Anjali", "phone", " ", "position", "Pharmacist"),
        EmployeeRules.PHONE_REQUIRED);
    assertInvalid(
        Map.of("name", "Anjali", "phone", 1, "position", "Pharmacist"),
        EmployeeRules.PHONE_INVALID);
    assertInvalid(
        Map.of("name", "Anjali", "phone", "5886012345", "position", "Pharmacist"),
        EmployeeRules.PHONE_INVALID);
    assertInvalid(
        Map.of("name", "Anjali", "phone", "988601234", "position", "Pharmacist"),
        EmployeeRules.PHONE_INVALID);
    assertInvalid(Map.of("name", "Anjali", "phone", "9886012345"), EmployeeRules.POSITION);
    assertInvalid(
        Map.of("name", "Anjali", "phone", "9886012345", "position", "Boss"),
        EmployeeRules.POSITION);
    assertInvalid(
        Map.of("name", "Anjali", "phone", "9886012345", "position", 1), EmployeeRules.POSITION);
    assertInvalid(body("employment", ""), EmployeeRules.EMPLOYMENT);
    assertInvalid(body("employment", "Daily"), EmployeeRules.EMPLOYMENT);
    assertInvalid(body("employment", 1), EmployeeRules.EMPLOYMENT);
    assertInvalid(body("status", ""), EmployeeRules.STATUS);
    assertInvalid(body("status", "left"), EmployeeRules.STATUS);
    assertInvalid(body("status", 1), EmployeeRules.STATUS);
    assertInvalid(body("salary", -1), EmployeeRules.SALARY);
    assertInvalid(body("salary", Integer.MAX_VALUE + 1L), EmployeeRules.SALARY);
    assertInvalid(body("salary", -2L), EmployeeRules.SALARY);
    assertInvalid(body("salary", 1.5d), EmployeeRules.SALARY);
    assertInvalid(body("salary", "10"), EmployeeRules.SALARY);
    assertThat(EmployeeRules.create(body("salary", 5L)).salary()).isEqualTo(5);
    assertInvalid(body("email", "a@b"), EmployeeRules.EMAIL_INVALID);
    assertInvalid(body("email", "a@" + "b".repeat(160) + ".co"), EmployeeRules.EMAIL_INVALID);
    assertInvalid(body("email", 1), EmployeeRules.EMAIL_INVALID);
    assertInvalid(body("pan", "ABCDE12345"), EmployeeRules.PAN_INVALID);
    assertInvalid(body("pan", 1), EmployeeRules.PAN_INVALID);
    assertInvalid(body("aadhaar", "123456789012"), EmployeeRules.AADHAAR_INVALID);
    assertInvalid(body("aadhaar", "23456789012"), EmployeeRules.AADHAAR_INVALID);
    assertInvalid(body("aadhaar", 1), EmployeeRules.AADHAAR_INVALID);
    assertInvalid(body("ifsc", "HDFC1001234"), EmployeeRules.IFSC_INVALID);
    assertInvalid(body("ifsc", 1), EmployeeRules.IFSC_INVALID);
    assertInvalid(body("bloodGroup", "A-"), EmployeeRules.BLOOD);
    assertInvalid(body("bloodGroup", 1), EmployeeRules.BLOOD);
    assertInvalid(body("emergencyPhone", "123"), EmployeeRules.EMERGENCY_PHONE_INVALID);
    assertInvalid(body("emergencyPhone", 1), EmployeeRules.EMERGENCY_PHONE_INVALID);
    assertInvalid(body("department", 1), EmployeeRules.VALUE_INVALID);
    assertInvalid(body("dob", "2023-02-29"), EmployeeRules.DATE);
    assertInvalid(body("dob", 1), EmployeeRules.DATE);
    assertInvalid(body("joinedOn", "2024-13-01"), EmployeeRules.DATE);
    assertThatThrownBy(() -> EmployeeRules.create(null))
        .isInstanceOf(EmployeeRules.Invalid.class)
        .hasMessage(EmployeeRules.NAME_REQUIRED);
  }

  @Test
  void updateSkipsAbsentRequiredFieldsAndRejectsABlankName() {
    assertThat(EmployeeRules.update(Map.of("status", "inactive")).text("status"))
        .isEqualTo("inactive");
    assertThatThrownBy(() -> EmployeeRules.update(Map.of("name", " ")))
        .isInstanceOf(EmployeeRules.Invalid.class)
        .hasMessage(EmployeeRules.NAME_REQUIRED);
    assertThatThrownBy(() -> EmployeeRules.update(Map.of("phone", "123")))
        .isInstanceOf(EmployeeRules.Invalid.class)
        .hasMessage(EmployeeRules.PHONE_INVALID);
    Map<String, Object> nulls = new HashMap<>();
    nulls.put("name", null);
    assertThat(EmployeeRules.update(nulls).has("name")).isFalse();
    assertThat(EmployeeRules.update(null).isEmpty()).isTrue();
  }

  @Test
  void intentTreatsInactiveSeparatelyFromOtherChanges() {
    assertThat(EmployeeRules.intent(null, false, false, false))
        .isEqualTo(new Intent(false, false, false));
    Map<String, Object> body = new HashMap<>();
    body.put("unknown", "x");
    body.put("removePhoto", true);
    body.put("name", null);
    body.put("status", " inactive ");
    assertThat(EmployeeRules.intent(body, false, false, false).inactive()).isTrue();
    assertThat(EmployeeRules.intent(body, false, false, false).fields()).isFalse();
    assertThat(EmployeeRules.intent(Map.of("status", "active"), false, false, false).fields())
        .isTrue();
    assertThat(EmployeeRules.intent(Map.of("status", 1), false, false, false).fields()).isTrue();
    assertThat(EmployeeRules.intent(Map.of("name", "A"), true, false, false).files()).isTrue();
    assertThat(EmployeeRules.intent(Map.of(), false, true, false).files()).isTrue();
    assertThat(EmployeeRules.intent(Map.of(), false, false, true).files()).isTrue();
    assertThat(EmployeeRules.intent(Map.of("name", "A", "status", "inactive"), false, false, false))
        .isEqualTo(new Intent(true, true, false));
  }

  @Test
  void filesAreSniffedAndCappedAtTwoMegabytes() {
    Checked photo = EmployeeRules.files(new Upload(" face.png ", JPEG), null, null);
    assertThat(photo.photo().contentType()).isEqualTo("image/jpeg");
    assertThat(photo.photo().fileName()).isEqualTo("face.png");
    assertThat(photo.documents()).isEmpty();
    Checked png = EmployeeRules.files(new Upload(null, PNG), List.of(), List.of());
    assertThat(png.photo().fileName()).isEqualTo("photo");
    assertThat(png.photo().contentType()).isEqualTo("image/png");
    Checked webp = EmployeeRules.files(new Upload("  ", WEBP), List.of(), List.of());
    assertThat(webp.photo().fileName()).isEqualTo("photo");
    assertThat(webp.photo().contentType()).isEqualTo("image/webp");
    Checked pdf =
        EmployeeRules.files(null, List.of(new Upload(" id.pdf ", PDF)), List.of(" Aadhaar card "));
    assertThat(pdf.photo()).isNull();
    assertThat(pdf.documents()).hasSize(1);
    assertThat(pdf.documents().get(0).label()).isEqualTo("Aadhaar card");
    assertThat(pdf.documents().get(0).file().contentType()).isEqualTo("application/pdf");
    assertThat(pdf.documents().get(0).file().fileName()).isEqualTo("id.pdf");
    Checked unnamed =
        EmployeeRules.files(null, List.of(new Upload(null, WEBP)), List.of("Photograph"));
    assertThat(unnamed.documents().get(0).file().fileName()).isEqualTo("document");

    assertFile(new Upload("a", PDF), null, List.of(), EmployeeRules.FILE_TYPE);
    assertFile(null, List.of(new Upload("a", JPEG)), List.of(), EmployeeRules.EACH_TYPE);
    assertFile(null, null, List.of("Aadhaar card"), EmployeeRules.EACH_TYPE);
    assertFile(null, List.of(new Upload("a", PDF)), List.of("Nope"), EmployeeRules.DOCUMENT_TYPE);
    assertFile(
        null,
        List.of(new Upload("a", PDF)),
        java.util.Arrays.asList((String) null),
        EmployeeRules.DOCUMENT_TYPE);
    assertFile(
        null,
        List.of(new Upload("a", "hello".getBytes(StandardCharsets.UTF_8))),
        List.of("Other"),
        EmployeeRules.FILE_TYPE);
    assertFile(new Upload("a", new byte[0]), null, null, EmployeeRules.FILE_TYPE);
    assertFile(new Upload("a", null), null, null, EmployeeRules.FILE_TYPE);
    byte[] exact = new byte[EmployeeRules.MAX_BYTES];
    exact[0] = (byte) 0xff;
    exact[1] = (byte) 0xd8;
    exact[2] = (byte) 0xff;
    assertThat(
            EmployeeRules.files(new Upload("a", exact), List.of(), List.of()).photo().contentType())
        .isEqualTo("image/jpeg");
    assertFile(
        new Upload("a", new byte[EmployeeRules.MAX_BYTES + 1]),
        null,
        null,
        EmployeeRules.FILE_LARGE);
    assertFile(
        null,
        List.of(new Upload("a", new byte[EmployeeRules.MAX_BYTES + 1])),
        List.of("Other"),
        EmployeeRules.FILE_LARGE);
    assertBrokenSignature(JPEG, 0);
    assertBrokenSignature(JPEG, 1);
    assertBrokenSignature(JPEG, 2);
    assertBrokenSignature(new byte[] {(byte) 0xff, (byte) 0xd8}, 0);
    for (int index = 0; index < PNG.length; index++) {
      assertBrokenSignature(PNG, index);
    }
    for (int index = 0; index < WEBP.length; index++) {
      if (index >= 4 && index <= 7) {
        continue;
      }
      assertBrokenSignature(WEBP, index);
    }
    assertBrokenSignature(new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B'}, 0);
    for (int index = 0; index < PDF.length; index++) {
      byte[] broken = PDF.clone();
      broken[index] = 'X';
      assertFile(null, List.of(new Upload("a", broken)), List.of("Other"), EmployeeRules.FILE_TYPE);
    }
    assertFile(
        null,
        List.of(new Upload("a", new byte[] {'%', 'P', 'D'})),
        List.of("Other"),
        EmployeeRules.FILE_TYPE);
  }

  @Test
  void schemaChecksMatchTheJavaCatalogsAndDoNotPointAtADepartment() throws IOException {
    String sql =
        new String(
            EmployeeRulesTest.class
                .getClassLoader()
                .getResourceAsStream("db/migration/V6__employees.sql")
                .readAllBytes(),
            StandardCharsets.UTF_8);
    for (String position : EmployeeRules.POSITIONS) {
      assertThat(sql).contains("'" + position + "'");
    }
    for (String employment : EmployeeRules.EMPLOYMENTS) {
      assertThat(sql).contains("'" + employment + "'");
    }
    for (String status : EmployeeRules.STATUSES) {
      assertThat(sql).contains("'" + status + "'");
    }
    assertThat(sql).contains("salary >= 0");
    assertThat(sql).contains("PRIMARY KEY (pharmacy_id, code)");
    assertThat(sql).doesNotContain("department_id");
    assertThat(sql).doesNotContain("REFERENCES department");
    assertThat(sql).doesNotContain("REFERENCES account");
    Employee.Key left = new Employee.Key(UUID.randomUUID(), "EMP-001");
    Employee.Key same = new Employee.Key(left.pharmacyId, "EMP-001");
    Employee.Key otherPharmacy = new Employee.Key(UUID.randomUUID(), "EMP-001");
    Employee.Key otherCode = new Employee.Key(left.pharmacyId, "EMP-002");
    Employee.Key empty = new Employee.Key();
    assertThat(empty.pharmacyId).isNull();
    assertThat(left).isEqualTo(left);
    assertThat(left).isEqualTo(same);
    assertThat(left.hashCode()).isEqualTo(same.hashCode());
    assertThat(left).isNotEqualTo(otherPharmacy);
    assertThat(left).isNotEqualTo(otherCode);
    assertThat(left).isNotEqualTo("EMP-001");
    assertThat(left).isNotEqualTo(null);
  }

  private static Map<String, Object> body(String key, Object value) {
    Map<String, Object> body = new HashMap<>();
    body.put("name", "Anjali");
    body.put("phone", "9886012345");
    body.put("position", "Pharmacist");
    body.put(key, value);
    return body;
  }

  private static void assertInvalid(Map<String, Object> body, String message) {
    assertThatThrownBy(() -> EmployeeRules.create(body))
        .isInstanceOf(EmployeeRules.Invalid.class)
        .hasMessage(message);
  }

  private static void assertFile(
      Upload photo, List<Upload> documents, List<String> labels, String message) {
    assertThatThrownBy(() -> EmployeeRules.files(photo, documents, labels))
        .isInstanceOf(EmployeeRules.Invalid.class)
        .hasMessage(message);
  }

  @Test
  void csvQuotesEmployeeRows() {
    assertThat(EmployeeRules.csv(List.of())).startsWith("Code,Name,Position");
    assertThat(
            EmployeeRules.csv(
                List.of(
                    new EmployeeRules.EmployeeCsvRow(
                        "EMP-1",
                        "Ada \"Boss\"",
                        "Pharmacist",
                        "Front",
                        "Full-time",
                        "active",
                        "9876543210",
                        "",
                        "",
                        "",
                        25000,
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        ""))))
        .contains("\"Ada \"\"Boss\"\"\"");
  }

  private static void assertBrokenSignature(byte[] valid, int index) {
    if (valid.length <= index) {
      assertFile(new Upload("a", valid), null, null, EmployeeRules.FILE_TYPE);
      return;
    }
    byte[] broken = valid.clone();
    broken[index] = (byte) (broken[index] ^ 0x01);
    assertFile(new Upload("a", broken), null, null, EmployeeRules.FILE_TYPE);
  }
}
