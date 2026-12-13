package in.medmate.pharmacy.domain.care;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.domain.care.CareRequests.MedicineDraft;
import in.medmate.pharmacy.domain.care.CareRequests.MemberDraft;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CareRequestsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
  private static final UUID MEMBER = UUID.fromString("00000000-0000-4000-8000-0000000000b1");
  private static final UUID LINE = UUID.fromString("00000000-0000-4000-8000-0000000000e2");

  @Test
  void parsesFamilyMedicinesAndPrescriptions() throws Exception {
    new CareRequests();
    MemberDraft created =
        CareRequests.member(
            json(
                """
                {"displayName":" Parent ","relation":"mother","ageYears":0,"conditions":["diabetes","diabetes"],"allergies":["penicillin"],"mobile":" 9000000001 ","consent":true}
                """),
            TODAY);
    assertThat(created.displayName()).isEqualTo("Parent");
    assertThat(created.ageYears()).isZero();
    assertThat(created.conditions()).containsExactly("diabetes");
    assertThat(created.mobile()).isEqualTo("+919000000001");
    MemberDraft birthday =
        CareRequests.member(
            json(
                """
                {"displayName":"Child","relation":"son","birthday":"2016-01-02","mobile":"","consent":true}
                """),
            TODAY);
    assertThat(birthday.birthday()).isEqualTo(LocalDate.of(2016, 1, 2));
    assertThat(birthday.mobile()).isNull();
    MemberDraft current =
        new MemberDraft(
            "Parent", "mother", 62, null, List.of("diabetes"), List.of(), "+919000000001", true);
    MemberDraft kept = CareRequests.member(json("{}"), current, TODAY);
    assertThat(kept).isEqualTo(current);
    MemberDraft aged = CareRequests.member(json("{\"birthday\":\"2010-04-01\"}"), current, TODAY);
    assertThat(aged.ageYears()).isNull();
    assertThat(aged.birthday()).isEqualTo(LocalDate.of(2010, 4, 1));
    MemberDraft self =
        CareRequests.member(
            json("{\"consent\":false,\"ageYears\":40}"),
            new MemberDraft("You", "self", null, null, List.of(), List.of(), null, true),
            TODAY);
    assertThat(self.relation()).isEqualTo("self");
    assertThat(self.consent()).isTrue();
    assertThat(self.ageYears()).isNull();

    MedicineDraft medicine = CareRequests.medicine(json(medicineBody("\"productId\":null")), TODAY);
    assertThat(medicine.doseAmount()).isEqualByComparingTo("1");
    assertThat(medicine.reminders()).isTrue();
    assertThat(medicine.checkProduct()).isFalse();
    assertThat(medicine.times()).containsExactly(LocalTime.of(8, 0));
    MedicineDraft scaled =
        CareRequests.medicine(
            json(
                """
                {"memberId":"%s","name":"Tablet","productId":" EX ","doseAmount":"1.50","doseUnit":"tablet","food":"after","weekdays":"1111111","startsOn":"2026-12-08","endsOn":"2026-12-08","stockUnits":10,"reminders":false,"note":"  ","times":["20:00","08:00","08:00"]}
                """
                    .formatted(MEMBER)),
            TODAY);
    assertThat(scaled.productId()).isEqualTo("EX");
    assertThat(scaled.checkProduct()).isTrue();
    assertThat(scaled.doseAmount()).isEqualByComparingTo("1.5");
    assertThat(scaled.stockUnits()).isEqualByComparingTo("10");
    assertThat(scaled.reminders()).isFalse();
    assertThat(scaled.note()).isNull();
    assertThat(scaled.endsOn()).isEqualTo(TODAY);
    assertThat(scaled.times()).containsExactly(LocalTime.of(8, 0), LocalTime.of(20, 0));
    MedicineDraft patched =
        CareRequests.medicine(json("{\"note\":\"after lunch\"}"), medicine, TODAY);
    assertThat(patched.name()).isEqualTo(medicine.name());
    assertThat(patched.note()).isEqualTo("after lunch");
    assertThat(patched.checkProduct()).isFalse();
    MedicineDraft cleared =
        CareRequests.medicine(
            json("{\"productId\":\"\",\"reminders\":null,\"endsOn\":\"\"}"), medicine, TODAY);
    assertThat(cleared.productId()).isNull();
    assertThat(cleared.checkProduct()).isFalse();
    assertThat(cleared.reminders()).isFalse();
    assertThat(cleared.endsOn()).isNull();

    var prescription =
        CareRequests.prescription(
            json(
                """
                {"source":" Example Clinic ","issuedOn":"2026-12-01","lines":[{"name":"Tablet","doseLabel":"1 tablet","productId":" EX "}]}
                """));
    assertThat(prescription.source()).isEqualTo("Example Clinic");
    assertThat(prescription.lines().get(0).productId()).isEqualTo("EX");
    var schedule =
        CareRequests.schedule(
            json(
                """
                {"memberId":"%s","lines":[{"lineId":"%s","doseAmount":1,"doseUnit":"capsule","food":"before","weekdays":"1000001","days":365,"stockUnits":"0","times":["08:00"]}]}
                """
                    .formatted(MEMBER, LINE)));
    assertThat(schedule.memberId()).isEqualTo(MEMBER);
    assertThat(schedule.lines().get(0).days()).isEqualTo(365);
    assertThat(schedule.lines().get(0).doseUnit()).isEqualTo("capsule");
    assertThat(CareRequests.memberFilter(null)).isNull();
    assertThat(CareRequests.memberFilter("  ")).isNull();
    assertThat(CareRequests.memberFilter(" " + MEMBER + " ")).isEqualTo(MEMBER);
    assertThat(CareRequests.split(null)).isEmpty();
    assertThat(CareRequests.split("  ")).isEmpty();
    assertThat(CareRequests.split("diabetes,thyroid")).containsExactly("diabetes", "thyroid");
    assertThat(CareRequests.join(List.of("diabetes"))).isEqualTo("diabetes");
  }

  @Test
  void rejectsBadFamilyMedicineAndPrescriptionInput() throws Exception {
    reject("null", TODAY, CareRequests.MEMBER);
    assertThatThrownBy(() -> CareRequests.member(NullNode.getInstance(), TODAY))
        .hasMessage(CareRequests.MEMBER);
    reject("[]", TODAY, CareRequests.MEMBER);
    reject("{}", TODAY, CareRequests.RELATION);
    reject(member("\"relation\":\"self\""), TODAY, CareRequests.RELATION);
    reject(member("\"relation\":\"cousin\""), TODAY, CareRequests.RELATION);
    reject(member("\"relation\":\"mother\""), TODAY, CareRequests.NAME);
    reject(member("\"relation\":\"mother\",\"displayName\":\" \""), TODAY, CareRequests.NAME);
    reject(member("\"relation\":\"mother\",\"displayName\":1"), TODAY, CareRequests.NAME);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"" + "n".repeat(81) + "\""),
        TODAY,
        CareRequests.NAME_LONG);
    reject(member("\"relation\":\"mother\",\"displayName\":\"A\""), TODAY, CareRequests.EITHER);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":\"no\""),
        TODAY,
        CareRequests.AGE);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62.5"),
        TODAY,
        CareRequests.AGE);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":-1"),
        TODAY,
        CareRequests.AGE);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":121"),
        TODAY,
        CareRequests.AGE);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"birthday\":\"soon\""),
        TODAY,
        CareRequests.BIRTHDAY);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"birthday\":1"),
        TODAY,
        CareRequests.BIRTHDAY);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"birthday\":\"2026-12-09\""),
        TODAY,
        CareRequests.BIRTHDAY);
    reject(
        member(
            "\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"birthday\":\"2010-01-01\""),
        TODAY,
        CareRequests.BOTH);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":null,\"birthday\":null"),
        TODAY,
        CareRequests.EITHER);
    reject(
        member(
            "\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"conditions\":\"diabetes\""),
        TODAY,
        CareRequests.CONDITION);
    reject(
        member(
            "\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"conditions\":[\"flu\"]"),
        TODAY,
        CareRequests.CONDITION);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"allergies\":[1]"),
        TODAY,
        CareRequests.ALLERGY);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"mobile\":1"),
        TODAY,
        CareRequests.MOBILE);
    reject(
        member(
            "\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"mobile\":\"12345\""),
        TODAY,
        CareRequests.MOBILE);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62"),
        TODAY,
        CareRequests.CONSENT);
    reject(
        member("\"relation\":\"mother\",\"displayName\":\"A\",\"ageYears\":62,\"consent\":false"),
        TODAY,
        CareRequests.CONSENT);
    MemberDraft current =
        new MemberDraft("Parent", "mother", 62, null, List.of(), List.of(), null, true);
    assertThatThrownBy(() -> CareRequests.member(json("{\"relation\":\"nope\"}"), current, TODAY))
        .hasMessage(CareRequests.SELF);
    assertThatThrownBy(
            () ->
                CareRequests.member(
                    json("{\"relation\":\"mother\"}"),
                    new MemberDraft("You", "self", null, null, List.of(), List.of(), null, true),
                    TODAY))
        .hasMessage(CareRequests.SELF);
    assertThatThrownBy(() -> CareRequests.member(json("{\"consent\":false}"), current, TODAY))
        .hasMessage(CareRequests.CONSENT);

    assertThatThrownBy(() -> CareRequests.medicine(null, TODAY)).hasMessage(CareRequests.MEDICINE);
    rejectMedicine("{}", CareRequests.WHO);
    rejectMedicine(medicine("\"memberId\":1"), CareRequests.WHO);
    rejectMedicine(medicine("\"memberId\":\"nope\""), CareRequests.WHO);
    rejectMedicine(medicine("\"memberId\":\"" + MEMBER + "\""), CareRequests.MEDICINE_NAME);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\" \""), CareRequests.MEDICINE_NAME);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"" + "n".repeat(121) + "\""),
        CareRequests.MEDICINE_LONG);
    rejectMedicine(medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\""), CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":0"),
        CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":\"no\""),
        CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":1.234"),
        CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":1001"),
        CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":1"),
        CareRequests.DOSE);
    rejectMedicine(
        medicine("\"memberId\":\"" + MEMBER + "\",\"name\":\"A\",\"doseAmount\":1,\"doseUnit\":1"),
        CareRequests.DOSE);
    rejectMedicine(
        medicine(
            "\"memberId\":\""
                + MEMBER
                + "\",\"name\":\"A\",\"doseAmount\":1,\"doseUnit\":\"drop\""),
        CareRequests.DOSE);
    rejectMedicine(
        "{\"memberId\":\""
            + MEMBER
            + "\",\"name\":\"Tablet\",\"doseAmount\":1,\"doseUnit\":\"tablet\"}",
        CareRequests.FOOD);
    rejectMedicine(medicineBody("\"food\":1"), CareRequests.FOOD);
    rejectMedicine(medicineBody("\"food\":\"with\""), CareRequests.FOOD);
    rejectMedicine(
        "{\"memberId\":\""
            + MEMBER
            + "\",\"name\":\"Tablet\",\"doseAmount\":1,\"doseUnit\":\"tablet\",\"food\":\"after\"}",
        CareRequests.DAYS);
    rejectMedicine(medicineBody("\"weekdays\":1"), CareRequests.DAYS);
    rejectMedicine(medicineBody("\"weekdays\":\"0000000\""), CareRequests.DAYS);
    rejectMedicine(medicineBody("\"weekdays\":\"111\""), CareRequests.DAYS);
    rejectMedicine(
        "{\"memberId\":\""
            + MEMBER
            + "\",\"name\":\"Tablet\",\"doseAmount\":1,\"doseUnit\":\"tablet\",\"food\":\"after\",\"weekdays\":\"1111111\"}",
        CareRequests.START);
    rejectMedicine(medicineBody("\"startsOn\":null"), CareRequests.START);
    rejectMedicine(medicineBody("\"startsOn\":\"soon\""), CareRequests.START_BAD);
    rejectMedicine(medicineBody("\"endsOn\":1"), CareRequests.END_BAD);
    rejectMedicine(medicineBody("\"endsOn\":\"soon\""), CareRequests.END_BAD);
    rejectMedicine(medicineBody("\"endsOn\":\"2026-12-01\""), CareRequests.END_BEFORE);
    rejectMedicine(
        "{\"memberId\":\""
            + MEMBER
            + "\",\"name\":\"Tablet\",\"doseAmount\":1,\"doseUnit\":\"tablet\",\"food\":\"after\",\"weekdays\":\"1111111\",\"startsOn\":\"2026-12-08\"}",
        CareRequests.STOCK);
    rejectMedicine(medicineBody("\"stockUnits\":-1"), CareRequests.STOCK);
    rejectMedicine(medicineBody("\"stockUnits\":1001"), CareRequests.STOCK);
    rejectMedicine(medicineBody("\"stockUnits\":true"), CareRequests.STOCK);
    rejectMedicine(medicineBody("\"note\":1"), CareRequests.NOTE);
    rejectMedicine(medicineBody("\"note\":\"" + "n".repeat(121) + "\""), CareRequests.NOTE);
    rejectMedicine(
        "{\"memberId\":\""
            + MEMBER
            + "\",\"name\":\"Tablet\",\"doseAmount\":1,\"doseUnit\":\"tablet\",\"food\":\"after\",\"weekdays\":\"1111111\",\"startsOn\":\"2026-12-08\",\"stockUnits\":4}",
        CareRequests.TIME);
    rejectMedicine(medicineBody("\"times\":\"no\""), CareRequests.TIME);
    rejectMedicine(medicineBody("\"times\":[1]"), CareRequests.TIME);
    rejectMedicine(medicineBody("\"times\":[]"), CareRequests.TIME);
    rejectMedicine(medicineBody("\"times\":[\"8:00\"]"), CareRequests.TIME);
    rejectMedicine(
        medicineBody(
            "\"times\":[\"01:00\",\"02:00\",\"03:00\",\"04:00\",\"05:00\",\"06:00\",\"07:00\"]"),
        CareRequests.TIMES);
    rejectMedicine(medicineBody("\"reminders\":\"yes\""), CareRequests.MEDICINE);
    assertThatThrownBy(() -> CareRequests.medicine(json("[]"), null, TODAY))
        .hasMessage(CareRequests.MEDICINE);

    assertThatThrownBy(() -> CareRequests.prescription(null)).hasMessage(CareRequests.PRESCRIPTION);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json("{\"source\":\"Clinic\",\"issuedOn\":\"2026-12-01\"}")))
        .hasMessage(CareRequests.LINE);
    assertThatThrownBy(() -> CareRequests.prescription(json("{\"lines\":[]}")))
        .hasMessage(CareRequests.LINE);
    assertThatThrownBy(() -> CareRequests.prescription(json("{\"lines\":\"no\"}")))
        .hasMessage(CareRequests.LINE);
    assertThatThrownBy(() -> CareRequests.prescription(json("{\"lines\":[\"no\"]}")))
        .hasMessage(CareRequests.LINE);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\" \",\"issuedOn\":\"2026-12-01\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\"1\"}]}")))
        .hasMessage(CareRequests.SOURCE);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\""
                            + "n".repeat(81)
                            + "\",\"issuedOn\":\"2026-12-01\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\"1\"}]}")))
        .hasMessage(CareRequests.SOURCE_LONG);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\"Clinic\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\"1\"}]}")))
        .hasMessage(CareRequests.ISSUED);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\"Clinic\",\"issuedOn\":\"soon\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\"1\"}]}")))
        .hasMessage(CareRequests.ISSUED_BAD);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\"Clinic\",\"issuedOn\":\"2026-12-01\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\" \"}]}")))
        .hasMessage(CareRequests.LABEL);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\"Clinic\",\"issuedOn\":\"2026-12-01\",\"lines\":[{\"name\":\"A\",\"doseLabel\":\""
                            + "n".repeat(81)
                            + "\"}]}")))
        .hasMessage(CareRequests.LABEL_LONG);
    assertThatThrownBy(
            () ->
                CareRequests.prescription(
                    json(
                        "{\"source\":\"Clinic\",\"issuedOn\":\"2026-12-01\",\"lines\":[{\"productId\":1,\"name\":\"A\",\"doseLabel\":\"1\"}]}")))
        .hasMessage("Medicine was not found in the catalogue");

    assertThatThrownBy(() -> CareRequests.schedule(null)).hasMessage(CareRequests.SCHEDULE);
    assertThatThrownBy(() -> CareRequests.schedule(json("{\"lines\":[]}")))
        .hasMessage(CareRequests.SCHEDULE);
    assertThatThrownBy(() -> CareRequests.schedule(json("{\"lines\":null}")))
        .hasMessage(CareRequests.SCHEDULE);
    assertThatThrownBy(() -> CareRequests.schedule(json("{\"lines\":[\"no\"]}")))
        .hasMessage(CareRequests.SCHEDULE);
    assertThatThrownBy(
            () ->
                CareRequests.schedule(
                    json(
                        "{\"lines\":[{\"lineId\":\""
                            + LINE
                            + "\",\"doseAmount\":1,\"doseUnit\":\"ml\",\"food\":\"any\",\"weekdays\":\"1111111\",\"days\":0,\"stockUnits\":1,\"times\":[\"08:00\"]}]}")))
        .hasMessage(CareRequests.COURSE);
    assertThatThrownBy(
            () ->
                CareRequests.schedule(
                    json(
                        "{\"lines\":[{\"lineId\":\""
                            + LINE
                            + "\",\"doseAmount\":1,\"doseUnit\":\"ml\",\"food\":\"any\",\"weekdays\":\"1111111\",\"days\":366,\"stockUnits\":1,\"times\":[\"08:00\"]}]}")))
        .hasMessage(CareRequests.COURSE);
    assertThatThrownBy(
            () ->
                CareRequests.schedule(
                    json(
                        "{\"lines\":[{\"lineId\":\""
                            + LINE
                            + "\",\"doseAmount\":1,\"doseUnit\":\"ml\",\"food\":\"any\",\"weekdays\":\"1111111\",\"days\":1.5,\"stockUnits\":1,\"times\":[\"08:00\"]}]}")))
        .hasMessage(CareRequests.COURSE);
    assertThatThrownBy(
            () ->
                CareRequests.schedule(
                    json(
                        "{\"lines\":[{\"lineId\":\""
                            + LINE
                            + "\",\"doseAmount\":1,\"doseUnit\":\"ml\",\"food\":\"any\",\"weekdays\":\"1111111\",\"days\":\"five\",\"stockUnits\":1,\"times\":[\"08:00\"]}]}")))
        .hasMessage(CareRequests.COURSE);
    assertThatThrownBy(
            () ->
                CareRequests.schedule(
                    json(
                        "{\"memberId\":\"nope\",\"lines\":[{\"lineId\":\""
                            + LINE
                            + "\",\"doseAmount\":1,\"doseUnit\":\"ml\",\"food\":\"any\",\"weekdays\":\"1111111\",\"days\":1,\"stockUnits\":1,\"times\":[\"08:00\"]}]}")))
        .hasMessage(CareRequests.SCHEDULE_WHO);
    assertThatThrownBy(() -> CareRequests.memberFilter("nope"))
        .isInstanceOf(Invalid.class)
        .hasMessage(CareRequests.BOARD_WHO);
  }

  private static void reject(String body, LocalDate today, String message) throws Exception {
    assertThatThrownBy(() -> CareRequests.member(json(body), today))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }

  private static void rejectMedicine(String body, String message) throws Exception {
    assertThatThrownBy(
            () ->
                CareRequests.medicine(json(body.startsWith("{") ? body : "{" + body + "}"), TODAY))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }

  private static String member(String fields) {
    return "{" + fields + "}";
  }

  private static String medicine(String fields) {
    if (fields.startsWith("{")) {
      return fields;
    }
    return "{" + fields + "}";
  }

  private static String medicineBody(String field) {
    return """
        {"memberId":"%s","name":"Tablet","doseAmount":1,"doseUnit":"tablet","food":"after","weekdays":"1111111","startsOn":"2026-12-08","stockUnits":4,"times":["08:00"],%s}
        """
        .formatted(MEMBER, field);
  }

  private static JsonNode json(String body) throws Exception {
    return JSON.readTree(body);
  }
}
