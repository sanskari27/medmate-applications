package in.medmate.pharmacy.domain.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MedicineRequestRulesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-13");
  private static final UUID ADDRESS = UUID.fromString("00000000-0000-4000-8000-0000000000c1");
  private static final UUID UPLOAD = UUID.fromString("00000000-0000-4000-8000-0000000000c2");

  @Test
  void draftAcceptsAsapAndScheduled() throws Exception {
    new MedicineRequestRules();
    var asap =
        MedicineRequestRules.draft(
            JSON.readTree(
                "{\"name\":\" Example \",\"details\":\"  \",\"qty\":1,\"prescription\":\"unsure\",\"timing\":\"asap\",\"addressId\":\""
                    + ADDRESS
                    + "\",\"phone\":\"90000 00000\",\"note\":\"  \"}"),
            NOW);
    assertThat(asap.name()).isEqualTo("Example");
    assertThat(asap.details()).isNull();
    assertThat(asap.note()).isNull();
    assertThat(asap.phone()).isEqualTo("+919000000000");
    assertThat(asap.uploadId()).isNull();
    assertThat(asap.neededAt()).isNull();
    assertThat(asap.prescription()).isEqualTo("unsure");
    var scheduled =
        MedicineRequestRules.draft(
            JSON.readTree(
                "{\"name\":\"Example\",\"details\":\"50 mcg\",\"qty\":2,\"prescription\":\"required\",\"prescriptionUploadId\":\""
                    + UPLOAD
                    + "\",\"timing\":\"scheduled\",\"neededAt\":\"2026-12-14T00:00:00Z\",\"addressId\":\""
                    + ADDRESS
                    + "\",\"phone\":\"+919000000000\",\"note\":\"Travelling\"}"),
            NOW);
    assertThat(scheduled.prescription()).isEqualTo("required");
    assertThat(scheduled.uploadId()).isEqualTo(UPLOAD);
    assertThat(scheduled.neededAt()).isEqualTo(Instant.parse("2026-12-14T00:00:00Z"));
    assertThat(scheduled.details()).isEqualTo("50 mcg");
    var notRequired =
        MedicineRequestRules.draft(JSON.readTree(base("not_required", "asap", null)), NOW);
    assertThat(notRequired.prescription()).isEqualTo("not_required");
    assertThat(MedicineRequestRules.addressLine("Home", "12 Road", null, "Bengaluru"))
        .isEqualTo("Home · 12 Road, Bengaluru");
    assertThat(MedicineRequestRules.addressLine("Home", "12 Road", "  ", "Bengaluru"))
        .isEqualTo("Home · 12 Road, Bengaluru");
    assertThat(MedicineRequestRules.addressLine("Home", "12 Road", " Flat 2 ", "Bengaluru"))
        .isEqualTo("Home · 12 Road, Flat 2, Bengaluru");
    assertThat(MedicineRequestRules.addressLine("Home", "r".repeat(300), null, "City"))
        .hasSize(240);
    assertThat(MedicineRequestRules.status(null)).isNull();
    assertThat(MedicineRequestRules.status(" completed ")).isEqualTo("completed");
    assertThat(MedicineRequestRules.status("cancelled")).isEqualTo("cancelled");
  }

  @Test
  void draftRejectsABadField() throws Exception {
    invalid("[]", MedicineRequestRules.REQUIRED);
    invalid("{\"timing\":1}", MedicineRequestRules.TIMING);
    invalid("{\"timing\":\"  \"}", MedicineRequestRules.TIMING);
    invalid("{\"timing\":\"later\"}", MedicineRequestRules.TIMING);
    invalid(base("later", "asap", null), MedicineRequestRules.FLAG);
    invalid(base("unsure", "asap", null).replace("9000000000", "123"), MedicineRequestRules.PHONE);
    invalid(
        base("unsure", "asap", null).replace("\"Example\"", "\" \""), MedicineRequestRules.NAME);
    invalid(
        base("unsure", "asap", null).replace("\"Example\"", "\"" + "n".repeat(121) + "\""),
        MedicineRequestRules.NAME_LONG);
    invalid(base("unsure", "asap", null).replace("\"Example\"", "1"), MedicineRequestRules.NAME);
    String longDetails =
        base("unsure", "asap", null).replace("}", ",\"details\":\"" + "d".repeat(241) + "\"}");
    invalid(longDetails, MedicineRequestRules.DETAILS_LONG);
    invalid(
        base("unsure", "asap", null).replace("}", ",\"details\":1}"),
        MedicineRequestRules.DETAILS_LONG);
    invalid(
        base("unsure", "asap", null).replace("\"qty\":1", "\"qty\":\"1\""),
        PrescriptionRules.QTY_WHOLE);
    invalid(
        base("unsure", "asap", null).replace("\"9000000000\"", "\"  \""),
        MedicineRequestRules.PHONE);
    invalid(
        base("unsure", "asap", null).replace("}", ",\"note\":1}"), MedicineRequestRules.NOTE_LONG);
    invalid(
        base("unsure", "asap", null).replace("\"" + ADDRESS + "\"", "\"not-a-uuid\""),
        MedicineRequestRules.ADDRESS);
    invalid(
        base("unsure", "asap", null).replace("\"" + ADDRESS + "\"", "1"),
        MedicineRequestRules.ADDRESS);
    invalid(
        base("unsure", "asap", null).replace("}", ",\"prescriptionUploadId\":\"bad\"}"),
        MedicineRequestRules.UPLOAD);
    invalid(base("unsure", "scheduled", null), MedicineRequestRules.LATER);
    invalid(base("unsure", "scheduled", "\"neededAt\":1"), MedicineRequestRules.TIME);
    invalid(base("unsure", "scheduled", "\"neededAt\":\"tomorrow\""), MedicineRequestRules.TIME);
    invalid(
        base("unsure", "asap", "\"neededAt\":\"2026-12-14T00:00:00Z\""),
        MedicineRequestRules.ASAP_ONLY);
    invalid(
        base("unsure", "scheduled", "\"neededAt\":\"2026-12-13T04:30:00Z\""),
        MedicineRequestRules.LATER);
    invalid(
        base("unsure", "scheduled", "\"neededAt\":\"2026-12-13T04:00:00Z\""),
        MedicineRequestRules.LATER);
    invalid(
        base("unsure", "asap", null).replace("}", ",\"note\":\"" + "n".repeat(501) + "\"}"),
        MedicineRequestRules.NOTE_LONG);
    assertThatThrownBy(() -> MedicineRequestRules.status("held"))
        .isInstanceOf(Invalid.class)
        .hasMessage(PrescriptionRules.STATUS);
  }

  @Test
  void decisionCompletesOrRejects() throws Exception {
    var completed =
        MedicineRequestRules.decision(
            JSON.readTree(
                "{\"decision\":\" complete \",\"productId\":\" DRUG1 \",\"expiresOn\":\"2026-12-20\"}"),
            TODAY);
    assertThat(completed.complete()).isTrue();
    assertThat(completed.productId()).isEqualTo("DRUG1");
    assertThat(completed.expiresOn()).isEqualTo(LocalDate.parse("2026-12-20"));
    var rejected =
        MedicineRequestRules.decision(
            JSON.readTree("{\"decision\":\"reject\",\"reason\":\"Not available\"}"), TODAY);
    assertThat(rejected.complete()).isFalse();
    assertThat(rejected.reason()).isEqualTo("Not available");
    invalidDecision("{}", MedicineRequestRules.DECISION_REQUIRED);
    invalidDecision("{\"decision\":\"approve\"}", MedicineRequestRules.DECISION_UNKNOWN);
    invalidDecision("{\"decision\":\"complete\"}", MedicineRequestRules.CHOOSE);
    invalidDecision(
        "{\"decision\":\"complete\",\"productId\":\" \" }", MedicineRequestRules.CHOOSE);
    invalidDecision(
        "{\"decision\":\"complete\",\"productId\":\"" + "p".repeat(81) + "\"}",
        MedicineRequestRules.CHOOSE);
    invalidDecision("{\"decision\":\"reject\"}", PrescriptionRules.REASON);
  }

  private static String base(String prescription, String timing, String extra) {
    String tail = extra == null ? "" : "," + extra;
    return "{\"name\":\"Example\",\"qty\":1,\"prescription\":\""
        + prescription
        + "\",\"timing\":\""
        + timing
        + "\",\"addressId\":\""
        + ADDRESS
        + "\",\"phone\":\"9000000000\""
        + tail
        + "}";
  }

  private void invalid(String json, String message) throws Exception {
    var body = JSON.readTree(json);
    assertThatThrownBy(() -> MedicineRequestRules.draft(body, NOW))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }

  private void invalidDecision(String json, String message) throws Exception {
    var body = JSON.readTree(json);
    assertThatThrownBy(() -> MedicineRequestRules.decision(body, TODAY))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }
}
