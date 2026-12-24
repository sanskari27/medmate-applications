package in.medmate.pharmacy.domain.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import in.medmate.pharmacy.domain.audit.StaffAuditRow.Origin;
import in.medmate.pharmacy.domain.audit.StaffAuditRow.Person;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AuditFieldsTest {

  private static StaffAuditRow row(AuditEntry entry) {
    return StaffAuditRow.of(
        entry,
        new Person(null, "Asha", "admin"),
        new Origin(null, null),
        null,
        null,
        Instant.EPOCH);
  }

  @Test
  void keepsOnlyTheFieldsThatChanged() {
    StaffAuditRow row =
        row(
            AuditEntry.of("coupon.change", "coupon", 7)
                .change("title", "May", "June")
                .change("minOrder", new BigDecimal("10.0"), new BigDecimal("10.00"))
                .change("maxDiscount", null, new BigDecimal("1E+2"))
                .change("maxRedemptions", 5, null)
                .change("discountValue", new BigDecimal("5"), null)
                .change("active", true, true));

    assertThat(row.getRecordId()).isEqualTo("7");
    assertThat(row.getBeforeValues())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of("title", "May", "maxRedemptions", 5, "discountValue", "5"));
    assertThat(row.getAfterValues())
        .containsExactlyInAnyOrderEntriesOf(Map.of("title", "June", "maxDiscount", "100"));
  }

  @Test
  void nothingAndEmptyAreTheSame() {
    for (Object empty : List.of("", List.of(), Map.of())) {
      assertThat(AuditEntry.of("coupon.change", "coupon", 1).change("title", null, empty).changed())
          .isFalse();
    }
    for (Object filled : List.of("New", List.of("a"), Map.of("a", 1))) {
      assertThat(AuditEntry.of("coupon.change", "coupon", 1).change("title", "", filled).changed())
          .isTrue();
    }
  }

  @Test
  void aNumberKeepsItsLastFourDigits() { // 02 AC-6
    StaffAuditRow row =
        row(
            AuditEntry.of("rider.change", "rider", 1)
                .change("accountNumber", "123456789012", "998877665544")
                .change("upiId", "ravi@okaxis", "asha@okaxis")
                .change("panNumber", null, "ABCDE1234F"));

    assertThat(row.getBeforeValues())
        .isEqualTo(Map.of("accountNumber", "•••• 9012", "upiId", "ra•••@okaxis"));
    assertThat(row.getAfterValues())
        .isEqualTo(
            Map.of(
                "accountNumber", "•••• 5544", "upiId", "as•••@okaxis", "panNumber", "•••• 234F"));
  }

  @Test
  void aFieldThatNobodyListedIsHidden() {
    StaffAuditRow row =
        row(
            AuditEntry.of("order.change", "order", 1)
                .change("deliveryCode", "1234", "5678")
                .change("medicineName", null, "Metformin")
                // Known for the public catalogue only.
                .change("productName", null, "Metformin")
                .change("lines", List.of(), List.of(Map.of("diagnosis", "Asthma", "qty", 2))));

    assertThat(row.getBeforeValues())
        .isEqualTo(Map.of("deliveryCode", "Hidden", "lines", List.of()));
    assertThat(row.getAfterValues())
        .isEqualTo(
            Map.of(
                "deliveryCode",
                "Hidden",
                "medicineName",
                "Hidden",
                "productName",
                "Hidden",
                "lines",
                List.of(Map.of("diagnosis", "Hidden", "qty", 2))));
  }

  @Test
  void theCatalogueIsStoredInWords() {
    Map<String, Object> gap = new LinkedHashMap<>();
    gap.put("name", "Paracetamol");
    gap.put("strength", null);
    StaffAuditRow row =
        row(
            AuditEntry.of("catalog.change", AuditFields.PRODUCT, "DR100")
                .change(Map.of(), Map.of("productName", "Crocin", "ingredients", List.of(gap)))
                .change("costPrice", null, "9"));

    assertThat(row.getBeforeValues()).isNull();
    assertThat(row.getAfterValues())
        .isEqualTo(
            Map.of("productName", "Crocin", "ingredients", List.of(gap), "costPrice", "Hidden"));
  }

  @Test
  void aNumberInTheReasonIsMasked() {
    assertThat(new AuditFields()).isNotNull();
    assertThat(AuditFields.text(null)).isNull();
    assertThat(AuditFields.text("  ")).isNull();
    assertThat(
            AuditFields.text(
                "Old 123456789012, PAN ABCDE1234F, Aadhaar 1234 5678 9012, call 98765 43210"))
        .isEqualTo("Old •••• 9012, PAN •••• 234F, Aadhaar •••• 9012, call •••• 3210");
    assertThat(AuditFields.text("Order 1042 of 12-05-2026")).isEqualTo("Order 1042 of 12-05-2026");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "GSTIN 29ABCDE1234F1Z5 is wrong|GSTIN •••• F1Z5 is wrong",
        "GSTIN29ABCDE1234F1Z5|GSTIN•••• F1Z5",
        "gstin 29 ABCDE1234F 1Z5|gstin 29 •••• 234F 1Z5",
        "Licence KA0120110012345 ended|Licence KA•••• 2345 ended",
        "Licence KA-01 2011 0012345 ended|Licence KA-•••• 2345 ended",
        "DL-0420110149646|DL-•••• 9646",
        "pay to ravi@okhdfc|pay to ra•••@okhdfc",
        "pay to 9876543210@ybl, now|pay to 98•••@ybl, now",
        "pay to a@ybl|pay to •••@ybl",
        // fix round 2, N5: the domain can name the person too. A UPI handle names only the bank.
        "write to ravi.k@shop.example.com.|write to ra•••@•••.com.",
        "me@ravikumar.in|m•••@•••.in",
        "a@ravi-kumar.co.in, now|•••@•••.in, now",
        "again ra•••@•••.com and ra•••@okhdfc|again ra•••@•••.com and ra•••@okhdfc",
        "Aadhaar 1234.5678.9012|Aadhaar •••• 9012",
        "Aadhaar 1234 5678 9012|Aadhaar •••• 9012",
        "Aadhaar 1234 - 5678 - 9012|Aadhaar •••• 9012",
        "Aadhaar 123456789012|Aadhaar •••• 9012",
        "Aadhaar १२३४ ५६७८ ९०१२|Aadhaar •••• ९०१२",
        "PAN ABCDE 1234F|PAN •••• 234F",
        "PAN ABCDE-1234-F|PAN •••• 234F",
        "PAN ABCDE1234 F|PAN •••• 234F",
        "pan abcde1234f|pan •••• 234f",
        "acct 12345678|acct •••• 5678",
        "acct12345678 closed|acct•••• 5678 closed",
        "acct 12-34-56-78-90|acct •••• 7890",
        "acct 12-05-2026-8877|acct •••• 8877",
        "acct 1234567.8901|acct •••• 8901",
        "call +91 98765 43210|call +•••• 3210",
        "call 987-654-3210|call •••• 3210",
        "vehicle KA01AB1234 or ka 01|vehicle •••• 1234 or ka 01",
        "vehicle KA 01 AB 1234|vehicle •••• 1234",
        "passport M1234567|passport •••• 4567",
        "voter ABC1234567|voter •••• 4567",
        "NEFT HDFCN52026122412345678|NEFT HDFCN•••• 5678",
        "call (98765) 43210|call (•••• 3210",
        "call +91 (98765)-43210 now|call +•••• 3210 now",
        "call 98765, 43210|call •••• 3210",
        "call 98,765 43210|call •••• 3210",
        "call 98765 43,210|call •••• 3210",
        "call 9876,543,210|call •••• 3210",
        "call 987,654,3210|call •••• 3210",
        "call 98765–43210|call •••• 3210",
        "call 98765 — 43210|call •••• 3210",
        "call 98765      43210|call •••• 3210",
        "call 9876543210, 2 times, order 1042|call •••• 3210, 2 times, order 1042",
        "order 1042, 98765 43210 (2 times)|order 1042, •••• 3210 (2 times)",
        "acct 12345678, 2 times|acct •••• 5678, 2 times",
        "Aadhaar 1234,5678,9012|Aadhaar •••• 9012",
        "Aadhaar 1234 5678, 9012|Aadhaar •••• 9012",
        "Aadhaar १२३४, ५६७८, ९०१२|Aadhaar •••• ९०१२",
        "vehicle mh 12 ab 1234|vehicle •••• 1234",
        "vehicle Mh-12-Ab-1234|vehicle •••• 1234",
        "vehicle mh12at1234|vehicle •••• 1234",
        "vehicle 22BH1234AA|vehicle •••• 34AA",
        "passport M 1234567|passport •••• 4567",
        "pay to 12.50.ravi@okhdfc|pay to 12.50.r•••@okhdfc",
      })
  void aFullNumberInTypedTextIsMasked(String typed, String stored) { // 02 AC-6
    assertThat(AuditFields.text(typed)).isEqualTo(stored);
    for (String id : List.of(PHOTO, PHOTO.toUpperCase(), "12345678-1234-4234-8234-123456789012")) {
      for (String gap : List.of("", " ", ", ", "/", "\n")) {
        assertThat(AuditFields.text(typed + gap + id)).isEqualTo(stored + gap + id);
        assertThat(AuditFields.text(id + gap + typed)).isEqualTo(id + gap + stored);
      }
    }
  }

  /** The gate found this one: "photo 0279c" was taken for a PAN. */
  private static final String PHOTO = "0279c443-d3ad-4b1b-9d91-f266f24804fd";

  /** The first is the one above. The seed is fixed, so that a failure can be repeated. */
  private static List<String> ids() {
    Random random = new Random(20261224);
    return Stream.concat(
            Stream.of(PHOTO),
            Stream.generate(() -> new UUID(random.nextLong(), random.nextLong()).toString()))
        .limit(20_000)
        .flatMap(id -> Stream.of(id, id.toUpperCase()))
        .toList();
  }

  @Test
  void anIdStaysWholeBesideEveryWord() { // 02 AC-6, Task 4 fix round 3
    List<String> words =
        List.of(
            "", "photo", "PHOTO", "order", "ABCDE", "M", "KA", "ka", "KA 01", "or", "as 12", "ravi",
            "TKT", "RX", "+91", "98765", "1234", "12-05", "1,20", "a.b", "id=", "(", "#", "a@");
    List<String> gaps = List.of("", " ", "-", ":", "/", "_", "\n");
    Random random = new Random(20261224);
    for (String id : ids()) {
      String gap = gaps.get(random.nextInt(gaps.size()));
      String before = words.get(random.nextInt(words.size())) + gap;
      String after = gap + words.get(random.nextInt(words.size())) + ".";
      for (String text : List.of("photo " + id, "x " + before + id + after, id + id + "," + id)) {
        assertThat(AuditFields.text(text)).isEqualTo(text);
      }
    }
  }

  /**
   * Lists show the first 8 characters, and staff type those. Some have the form of a bank account,
   * a passport or a vehicle of Daman. Nobody can tell them apart, so they are masked.
   */
  @Test
  void theStartOfAnIdStaysWhole() { // 02 AC-6, Task 4 fix round 3
    for (String id : ids()) {
      String cut = id.substring(0, 8);
      if (!cut.matches("\\d{8}|[A-Fa-f]\\d{7}|[Dd]{2}\\d{1,2}[A-Fa-f]{1,3}\\d{4}")) {
        for (String text : List.of(cut, "photo " + cut + ", 3 times", "Photo:" + cut + ".")) {
          assertThat(AuditFields.text(text)).isEqualTo(text);
        }
      }
    }
    assertThat(AuditFields.text("photo 0279c")).as("a full PAN by its form").isEqualTo("•••• 279c");
    assertThat(AuditFields.text("GSTIN 29 ABCDE 1234F1Z5")).doesNotContain("ABCDE");
  }

  @Test
  void aPanWithThreeMoreCharactersIsMasked() { // 02 AC-6, Task 4 re-review R3-3
    assertThat(AuditFields.text("PAN ABCDE 1234F123 is wrong"))
        .isEqualTo("PAN •••• 234F123 is wrong");
    assertThat(AuditFields.text("GSTIN 29 ABCDE 1234F1C5")).doesNotContain("ABCDE");
    assertThat(AuditFields.text("ABCDE-1234F10b")).doesNotContain("ABCDE");
    // An id never has small letters and capitals, so this is no start of one.
    for (String typed : List.of("Abcde 1234F1c5", "abcde-1234F1c5", "Abcde 1234f1C5")) {
      assertThat(AuditFields.text("pan " + typed)).startsWithIgnoringCase("pan •••• 234F");
    }
    // The known limit: these have the form of a word before the start of an id.
    for (String typed : List.of("abcde 1234f1c5", "Abcde 1234F1C5", "Since 2026Dec")) {
      assertThat(AuditFields.text(typed)).isEqualTo(typed);
    }
  }

  /** Characters that a table of texts does not show. */
  @Test
  void aNumberOverTwoLinesOrWithInvisibleCharactersIsMasked() { // 02 AC-6
    for (String gap : List.of("\n", "\r\n", " \n", "\u00a0", "\u200b", "\u00ad")) {
      assertThat(AuditFields.text("call 98765" + gap + "43210")).isEqualTo("call •••• 3210");
      assertThat(AuditFields.text("PAN ABCDE" + gap + "1234F")).isEqualTo("PAN •••• 234F");
      assertThat(AuditFields.text("PAN ABCDE1234" + gap + "F")).isEqualTo("PAN •••• 234F");
      assertThat(AuditFields.text("pan abcde" + gap + "1234f")).isEqualTo("pan •••• 234f");
      assertThat(AuditFields.text("on mh 12" + gap + "ab 1234")).isEqualTo("on •••• 1234");
    }
  }

  @Test
  void aVeryLongTextIsReadToItsEnd() {
    for (String part :
        List.of(
            "1 ",
            "1, ",
            "(1) ",
            "1.5 ",
            "1,",
            "12345678, ",
            "1    ",
            "a",
            "a.",
            "a1@",
            "@",
            "A ")) {
      String typed = part.repeat(50_000 / part.length() + 1) + " call 98765 43210";
      assertTimeoutPreemptively(
          Duration.ofSeconds(5), () -> assertThat(AuditFields.text(typed)).endsWith("•••• 3210"));
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Order 550e8400-e29b-41d4-a716-446655440000 came twice",
        "Order 4F2A8B1C, prescription RX-12345678",
        "See ticket TKT-4418760327.",
        "Order 1042 of 12-05-2026",
        "Closed from 01/05/2026 to 31/05/2026, open on 1.6.26.",
        "Licence ended 2026-05-12 10:30, shop closed 500 2026-05-12",
        "Refund of 1,20,000.50 and 100000.50 and Rs 45000",
        "Price 1200.00 - 1500.00 for 10 strips of about 1000mg",
        "Pharmacy did not answer 3 calls between 10:00 and 18:30",
        "The rider @ gate 5 asked for block B12",
        "Orders 1042, 1043 came late (2 days), 3 more are open",
        "Shop closed on 1, 2, 3, 15 and 26 January",
        "Paid 1,20,000, then 1,30,000.50, then 12,34,56,789.00 (3 parts)",
        "Refund between 10,00,000 – 12,00,000 or 120,000-150,000",
        "Order 1042 (12-05-2026), 1043 (14-05-2026)",
        "Call again on 11 or 12 may 2026, or 5 x 1000 mg",
        "Asked 10 strips (500 mg), got 5",
        "Open 10:00–18:30, closed 5–9 May 2026",
      })
  void aNormalSentenceStaysReadable(String typed) {
    assertThat(AuditFields.text(typed)).isEqualTo(typed);
  }

  @Test
  void typedValuesAreMaskedLikeAReason() {
    StaffAuditRow row =
        row(
            AuditEntry.of("payout.paid", "payout", 1)
                .change("reference", null, "NEFT 000123456789")
                .change("person", null, "98765 43210")
                .change("listName", " ", "Stock for ravi@okhdfc")
                .change("batchNo", null, "202612345678")
                .change("startsAt", null, Instant.EPOCH));

    assertThat(row.getBeforeValues()).isEqualTo(Map.of("listName", " "));
    assertThat(row.getAfterValues())
        .isEqualTo(
            Map.of(
                "reference",
                "NEFT •••• 6789",
                "person",
                "•••• 3210",
                "listName",
                "Stock for ra•••@okhdfc",
                "batchNo",
                "202612345678",
                "startsAt",
                "1970-01-01T00:00:00Z"));
  }

  @Test
  void anEntryWithoutAChangedFieldIsUnchanged() {
    assertThat(AuditEntry.of("case.reply", "case", 1).changed()).isTrue();
    assertThat(AuditEntry.of("lead.stage", "lead", 1).change("status", "new", "new").changed())
        .isFalse();
    assertThat(AuditEntry.of("lead.stage", "lead", 1).change("status", "new", "won").changed())
        .isTrue();
    assertThat(
            AuditEntry.of("lead.stage", "lead", 1)
                .change(Map.of("status", "a"), Map.of())
                .changed())
        .isTrue();
  }
}
