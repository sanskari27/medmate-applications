package in.medmate.pharmacy.domain.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules.Draft;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrescriptionRulesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final LocalDate TODAY = LocalDate.parse("2026-12-13");
  private static final UUID OWNER = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private static final UUID OTHER = UUID.fromString("00000000-0000-4000-8000-0000000000bb");

  @Test
  void whoMayReadAFile() {
    new PrescriptionRules();
    assertThat(PrescriptionRules.mayRead(null, OWNER)).isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.ADMIN, OWNER, true), OWNER)).isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.CUSTOMER, OWNER, false), null))
        .isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.CUSTOMER, OWNER, false), OWNER))
        .isTrue();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.CUSTOMER, OTHER, false), OWNER))
        .isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.ADMIN, OTHER, false), OWNER)).isTrue();
    assertThat(
            PrescriptionRules.mayRead(
                person(AccountKind.PLATFORM_STAFF, OTHER, false, "pharmacist"), OWNER))
        .isTrue();
    assertThat(
            PrescriptionRules.mayRead(
                person(AccountKind.PLATFORM_STAFF, OTHER, false, "sales"), OWNER))
        .isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.PHARMACY_OWNER, OTHER, false), OWNER))
        .isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.PHARMACY_STAFF, OTHER, false), OWNER))
        .isFalse();
    assertThat(PrescriptionRules.mayRead(person(AccountKind.RIDER, OTHER, false), OWNER)).isFalse();

    assertThat(PrescriptionRules.reviewer(null)).isFalse();
    assertThat(PrescriptionRules.reviewer(person(AccountKind.ADMIN, OWNER, true))).isFalse();
    assertThat(PrescriptionRules.reviewer(person(AccountKind.ADMIN, OWNER, false))).isTrue();
    assertThat(
            PrescriptionRules.reviewer(
                person(AccountKind.PLATFORM_STAFF, OWNER, false, "pharmacist")))
        .isTrue();
    assertThat(
            PrescriptionRules.reviewer(person(AccountKind.PLATFORM_STAFF, OWNER, false, "sales")))
        .isFalse();
    assertThat(PrescriptionRules.reviewer(person(AccountKind.CUSTOMER, OWNER, false))).isFalse();
    assertThat(PrescriptionRules.reviewer(person(AccountKind.PHARMACY_OWNER, OWNER, false)))
        .isFalse();
  }

  @Test
  void expiredApprovalIsNotCurrent() {
    assertThat(PrescriptionRules.current("approved", "approved", TODAY, TODAY)).isTrue();
    assertThat(PrescriptionRules.current("approved", "approved", TODAY.plusDays(1), TODAY))
        .isTrue();
    assertThat(PrescriptionRules.current("approved", "approved", TODAY.minusDays(1), TODAY))
        .isFalse();
    assertThat(PrescriptionRules.current("approved", "pending", TODAY, TODAY)).isFalse();
    assertThat(PrescriptionRules.current("approved", null, TODAY, TODAY)).isFalse();
    assertThat(PrescriptionRules.current("approved", "approved", null, TODAY)).isFalse();
    assertThat(PrescriptionRules.current("completed", "completed", TODAY, TODAY)).isTrue();
  }

  @Test
  void sniffsPdfJpegPngAndWebp() {
    assertThat(PrescriptionRules.type("%PDF-1.4".getBytes())).isEqualTo("application/pdf");
    assertThat(PrescriptionRules.type(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}))
        .isEqualTo("image/jpeg");
    assertThat(
            PrescriptionRules.type(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}))
        .isEqualTo("image/png");
    byte[] webp = new byte[12];
    webp[0] = 'R';
    webp[1] = 'I';
    webp[2] = 'F';
    webp[3] = 'F';
    webp[8] = 'W';
    webp[9] = 'E';
    webp[10] = 'B';
    webp[11] = 'P';
    assertThat(PrescriptionRules.type(webp)).isEqualTo("image/webp");
    byte[] riff = new byte[12];
    riff[0] = 'R';
    riff[1] = 'I';
    riff[2] = 'F';
    riff[3] = 'F';
    invalid(() -> PrescriptionRules.type(riff), PrescriptionRules.TYPE);
    invalid(() -> PrescriptionRules.type(new byte[12]), PrescriptionRules.TYPE);
    invalid(() -> PrescriptionRules.type(new byte[] {1, 2, 3, 4}), PrescriptionRules.TYPE);
    invalid(() -> PrescriptionRules.type(new byte[] {1}), PrescriptionRules.TYPE);
    invalid(() -> PrescriptionRules.type(null), PrescriptionRules.CHOOSE);
    invalid(() -> PrescriptionRules.type(new byte[0]), PrescriptionRules.CHOOSE);
    invalid(
        () -> PrescriptionRules.type(new byte[PrescriptionRules.MAX_BYTES + 1]),
        PrescriptionRules.TOO_LARGE);
  }

  @Test
  void fileNameDropsTheDirectoryAndControls() {
    assertThat(PrescriptionRules.fileName(null)).isEqualTo("prescription");
    assertThat(PrescriptionRules.fileName("  ")).isEqualTo("prescription");
    assertThat(PrescriptionRules.fileName("\n\t")).isEqualTo("prescription");
    assertThat(PrescriptionRules.fileName("a\nb.pdf")).isEqualTo("ab.pdf");
    assertThat(PrescriptionRules.fileName("dir/rx.pdf")).isEqualTo("rx.pdf");
    assertThat(PrescriptionRules.fileName("dir\\rx.pdf")).isEqualTo("rx.pdf");
    assertThat(PrescriptionRules.fileName("a/b\\c.pdf")).isEqualTo("c.pdf");
    assertThat(PrescriptionRules.fileName("a\\b/c.pdf")).isEqualTo("c.pdf");
    assertThat(PrescriptionRules.fileName("rx.pdf")).isEqualTo("rx.pdf");
    assertThat(PrescriptionRules.fileName("x".repeat(120))).hasSize(120);
    assertThat(PrescriptionRules.fileName("y".repeat(121))).isEqualTo("y".repeat(120));
    UUID account = UUID.randomUUID();
    UUID upload = UUID.randomUUID();
    assertThat(PrescriptionRules.slot(account, upload))
        .isEqualTo("prescriptions/" + account + "/" + upload);
    assertThat(PrescriptionRules.slot(account, upload, 0))
        .isEqualTo("prescriptions/" + account + "/" + upload);
    assertThat(PrescriptionRules.slot(account, upload, 2))
        .isEqualTo("prescriptions/" + account + "/" + upload + "/2");
  }

  @Test
  void decisionParsesApproveAndReject() throws Exception {
    var approved =
        PrescriptionRules.decision(
            node(
                "{\"decision\":\" approve \",\"prescribedBy\":\" Dr Rao \",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\" DRUG1 \",\"qty\":2}]}"),
            TODAY);
    assertThat(approved.approve()).isTrue();
    assertThat(approved.lines()).containsExactly(new PrescriptionRules.Chosen("DRUG1", 2));
    assertThat(approved.expiresOn()).isEqualTo(TODAY);
    assertThat(approved.prescribedBy()).isEqualTo("Dr Rao");
    for (String doctor : new String[] {"1", "\"  \"", "\"" + "a".repeat(121) + "\""}) {
      assertThatThrownBy(
              () ->
                  PrescriptionRules.decision(
                      node(
                          "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":1}],\"prescribedBy\":"
                              + doctor
                              + "}"),
                      TODAY))
          .hasMessage(PrescriptionRules.DOCTOR);
    }
    var rejected =
        PrescriptionRules.decision(
            node("{\"decision\":\"reject\",\"reason\":\" The scan is unreadable \"}"), TODAY);
    assertThat(rejected.approve()).isFalse();
    assertThat(rejected.reason()).isEqualTo("The scan is unreadable");
    invalid(() -> PrescriptionRules.decision(null, TODAY), PrescriptionRules.DECISION_REQUIRED);
    invalid(
        () -> PrescriptionRules.decision(NullNode.getInstance(), TODAY),
        PrescriptionRules.DECISION_REQUIRED);
    invalid(
        () -> PrescriptionRules.decision(node("[]"), TODAY), PrescriptionRules.DECISION_REQUIRED);
    invalid(
        () -> PrescriptionRules.decision(node("{\"decision\":1}"), TODAY),
        PrescriptionRules.DECISION_REQUIRED);
    invalid(
        () -> PrescriptionRules.decision(node("{\"decision\":\"  \"}"), TODAY),
        PrescriptionRules.DECISION_REQUIRED);
    invalid(
        () -> PrescriptionRules.decision(node("{\"decision\":\"approve\"}"), TODAY),
        PrescriptionRules.CHOOSE_MEDICINE);
    invalid(
        () -> PrescriptionRules.decision(node("{\"decision\":\"hold\"}"), TODAY),
        PrescriptionRules.DECISION_UNKNOWN);
    invalid(
        () -> PrescriptionRules.decision(node("{\"decision\":\"reject\",\"reason\":1}"), TODAY),
        PrescriptionRules.REASON);
    invalid(
        () ->
            PrescriptionRules.decision(node("{\"decision\":\"reject\",\"reason\":\"  \"}"), TODAY),
        PrescriptionRules.REASON);
    invalid(
        () ->
            PrescriptionRules.decision(
                node("{\"decision\":\"reject\",\"reason\":\"" + "x".repeat(241) + "\"}"), TODAY),
        PrescriptionRules.REASON);
    invalid(
        () ->
            PrescriptionRules.decision(
                node("{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\"}"), TODAY),
        PrescriptionRules.CHOOSE_MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node("{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[]}"),
                TODAY),
        PrescriptionRules.CHOOSE_MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":"
                        + manyLines(51)
                        + "}"),
                TODAY),
        PrescriptionRules.TOO_MANY);
    invalid(
        () ->
            PrescriptionRules.decision(
                node("{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[1]}"),
                TODAY),
        PrescriptionRules.MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":1,\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"  \",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\""
                        + "p".repeat(81)
                        + "\",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.MEDICINE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":1},{\"productId\":\"A\",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.DUPLICATE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":\"2\"}]}"),
                TODAY),
        PrescriptionRules.QTY_WHOLE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":1.5}]}"),
                TODAY),
        PrescriptionRules.QTY_WHOLE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":0}]}"),
                TODAY),
        PrescriptionRules.QTY_RANGE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":100}]}"),
                TODAY),
        PrescriptionRules.QTY_RANGE);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"A\",\"qty\":1000000000000}]}"),
                TODAY),
        PrescriptionRules.QTY_RANGE);
    invalid(() -> PrescriptionRules.qty(Double.NaN), PrescriptionRules.QTY_WHOLE);
    assertThat(PrescriptionRules.qty(2)).isEqualTo(2);
    invalid(
        () ->
            PrescriptionRules.decision(
                node("{\"decision\":\"approve\",\"lines\":[{\"productId\":\"A\",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.EXPIRES);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"tomorrow\",\"lines\":[{\"productId\":\"A\",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.EXPIRES);
    invalid(
        () ->
            PrescriptionRules.decision(
                node(
                    "{\"decision\":\"approve\",\"expiresOn\":\"2026-12-12\",\"lines\":[{\"productId\":\"A\",\"qty\":1}]}"),
                TODAY),
        PrescriptionRules.EXPIRES_PAST);
    var later =
        PrescriptionRules.decision(
            node(
                "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-20\",\"lines\":[{\"productId\":\"A\",\"qty\":99}]}"),
            TODAY);
    assertThat(later.expiresOn()).isEqualTo(LocalDate.parse("2026-12-20"));
  }

  @Test
  void statusFilterAndMedicineName() {
    assertThat(PrescriptionRules.status(null, "pending", "approved", "rejected")).isNull();
    assertThat(PrescriptionRules.status("  ", "pending")).isNull();
    assertThat(PrescriptionRules.status(" pending ", "pending", "approved")).isEqualTo("pending");
    assertThat(PrescriptionRules.status("approved", "pending", "approved")).isEqualTo("approved");
    assertThat(PrescriptionRules.status("rejected", "pending", "approved", "rejected"))
        .isEqualTo("rejected");
    invalid(() -> PrescriptionRules.status("nope", "pending"), PrescriptionRules.STATUS);
    invalid(() -> PrescriptionRules.status("nope"), PrescriptionRules.STATUS);
    assertThat(PrescriptionRules.medicineName("  Crocin  ", "Ignored", "ID")).isEqualTo("Crocin");
    assertThat(PrescriptionRules.medicineName("  ", "  Name  ", "ID")).isEqualTo("Name");
    assertThat(PrescriptionRules.medicineName(null, null, "ID")).isEqualTo("ID");
    assertThat(PrescriptionRules.medicineName(null, "  ", "ID")).isEqualTo("ID");
    assertThat(PrescriptionRules.medicineName("n".repeat(121), null, "ID"))
        .isEqualTo("n".repeat(120));
    assertThat(PrescriptionRules.medicineName("n".repeat(120), null, "ID")).hasSize(120);
  }

  @Test
  void rowsRememberTheReviewer() {
    new PrescriptionUpload();
    new PrescriptionLine();
    new MedicineRequest();
    new Invalid("x");
    Instant now = Instant.parse("2026-12-13T04:30:00Z");
    PrescriptionUpload upload =
        PrescriptionUpload.pending(OWNER, OWNER, "rx.pdf", "application/pdf", "key", now);
    assertThat(upload.getId()).isEqualTo(OWNER);
    assertThat(upload.getAccountId()).isEqualTo(OWNER);
    assertThat(upload.getFileName()).isEqualTo("rx.pdf");
    assertThat(upload.getContentType()).isEqualTo("application/pdf");
    assertThat(upload.getObjectKey()).isEqualTo("key");
    assertThat(upload.getStatus()).isEqualTo("pending");
    assertThat(upload.getRejectionReason()).isNull();
    assertThat(upload.getReviewerAccountId()).isNull();
    assertThat(upload.getExpiresOn()).isNull();
    assertThat(upload.getCreatedAt()).isEqualTo(now);
    assertThat(upload.getReviewedAt()).isNull();
    upload.approve(OTHER, now, TODAY);
    assertThat(upload.getStatus()).isEqualTo("approved");
    assertThat(upload.getReviewerAccountId()).isEqualTo(OTHER);
    assertThat(upload.getExpiresOn()).isEqualTo(TODAY);
    assertThat(upload.getReviewedAt()).isEqualTo(now);
    PrescriptionUpload rejected =
        PrescriptionUpload.pending(OWNER, OWNER, "rx.pdf", "application/pdf", "key", now);
    rejected.reject(OTHER, now, "blurry");
    assertThat(rejected.getStatus()).isEqualTo("rejected");
    assertThat(rejected.getRejectionReason()).isEqualTo("blurry");
    PrescriptionLine line = PrescriptionLine.create(OWNER, "DRUG1", "Crocin", 2);
    assertThat(line.getProductId()).isEqualTo("DRUG1");
    assertThat(line.getName()).isEqualTo("Crocin");
    assertThat(line.getQty()).isEqualTo(2);
    Draft draft =
        new Draft(
            "Example", "50 mcg", 1, "unsure", OWNER, "asap", null, OTHER, "+919000000000", "note");
    MedicineRequest request = MedicineRequest.pending(OWNER, draft, "Home · 12, City", now);
    assertThat(request.getAccountId()).isEqualTo(OWNER);
    assertThat(request.getName()).isEqualTo("Example");
    assertThat(request.getDetails()).isEqualTo("50 mcg");
    assertThat(request.getQty()).isEqualTo(1);
    assertThat(request.getPrescription()).isEqualTo("unsure");
    assertThat(request.getPrescriptionUploadId()).isEqualTo(OWNER);
    assertThat(request.getTiming()).isEqualTo("asap");
    assertThat(request.getNeededAt()).isNull();
    assertThat(request.getAddressId()).isEqualTo(OTHER);
    assertThat(request.getAddressLine()).isEqualTo("Home · 12, City");
    assertThat(request.getPhone()).isEqualTo("+919000000000");
    assertThat(request.getNote()).isEqualTo("note");
    assertThat(request.getStatus()).isEqualTo("pending");
    assertThat(request.getId()).isNotNull();
    request.cancel();
    assertThat(request.getStatus()).isEqualTo("cancelled");
    MedicineRequest completed = MedicineRequest.pending(OWNER, draft, "Home · 12, City", now);
    completed.complete(OTHER, now, "DRUG1", "Crocin", TODAY);
    assertThat(completed.getStatus()).isEqualTo("completed");
    assertThat(completed.getProductId()).isEqualTo("DRUG1");
    assertThat(completed.getProductName()).isEqualTo("Crocin");
    assertThat(completed.getReviewerAccountId()).isEqualTo(OTHER);
    assertThat(completed.getExpiresOn()).isEqualTo(TODAY);
    assertThat(completed.getReviewedAt()).isEqualTo(now);
    assertThat(completed.getRejectionReason()).isNull();
    MedicineRequest denied = MedicineRequest.pending(OWNER, draft, "Home · 12, City", now);
    denied.reject(OTHER, now, "no");
    assertThat(denied.getStatus()).isEqualTo("rejected");
    assertThat(denied.getRejectionReason()).isEqualTo("no");
  }

  private static String manyLines(int count) {
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < count; i++) {
      if (i > 0) {
        builder.append(',');
      }
      builder.append("{\"productId\":\"P").append(i).append("\",\"qty\":1}");
    }
    return builder.append(']').toString();
  }

  private static Principal person(AccountKind kind, UUID id, boolean disabled, String... subtypes) {
    return new Principal(id, kind, null, disabled, false, null, List.of(), List.of(subtypes));
  }

  private static com.fasterxml.jackson.databind.JsonNode node(String json) {
    try {
      return JSON.readTree(json);
    } catch (java.io.IOException ex) {
      throw new IllegalArgumentException(ex);
    }
  }

  private static void invalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }
}
