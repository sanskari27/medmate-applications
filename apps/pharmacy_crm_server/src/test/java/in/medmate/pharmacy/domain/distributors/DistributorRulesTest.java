package in.medmate.pharmacy.domain.distributors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Invalid;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Line;
import in.medmate.pharmacy.domain.distributors.DistributorRules.PageQuery;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Payment;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DistributorRulesTest {

  @Test
  void createDefaultsAndUpdateKeepsStoredValues() throws Exception {
    new DistributorRules();
    touch(Distributor.class);
    touch(DistributorTransaction.class);

    Draft created = DistributorRules.create(body("name", " North Wind ", "phone", " 9000000000 "));
    assertThat(created.name()).isEqualTo("North Wind");
    assertThat(created.phone()).isEqualTo("9000000000");
    assertThat(created.contactPerson()).isNull();
    assertThat(created.email()).isNull();
    assertThat(created.gstin()).isNull();
    assertThat(created.drugLicenceNumber()).isNull();
    assertThat(created.address()).isNull();
    assertThat(created.city()).isNull();
    assertThat(created.state()).isNull();
    assertThat(created.paymentTerms()).isEqualTo("30 days credit");
    assertThat(created.openingBalanceRupees()).isZero();
    assertThat(created.active()).isTrue();
    assertThat(created.showInPurchases()).isTrue();

    Draft full =
        DistributorRules.create(
            body(
                "name",
                "North Wind",
                "phone",
                "9000000000",
                "contactPerson",
                " Ann ",
                "email",
                " a@b.c ",
                "gstin",
                " 29aaaaa0000a1z5 ",
                "drugLicenceNumber",
                " dl-12 ",
                "address",
                " 1 Road ",
                "city",
                " Bengaluru ",
                "state",
                " Karnataka ",
                "paymentTerms",
                " 7 days credit ",
                "openingBalanceRupees",
                10000,
                "active",
                false,
                "showInPurchases",
                false));
    assertThat(full.contactPerson()).isEqualTo("Ann");
    assertThat(full.email()).isEqualTo("a@b.c");
    assertThat(full.gstin()).isEqualTo("29AAAAA0000A1Z5");
    assertThat(full.drugLicenceNumber()).isEqualTo("DL-12");
    assertThat(full.address()).isEqualTo("1 Road");
    assertThat(full.city()).isEqualTo("Bengaluru");
    assertThat(full.state()).isEqualTo("Karnataka");
    assertThat(full.paymentTerms()).isEqualTo("7 days credit");
    assertThat(full.openingBalanceRupees()).isEqualTo(10000);
    assertThat(full.active()).isFalse();
    assertThat(full.showInPurchases()).isFalse();

    Draft kept = DistributorRules.update(body(), full);
    assertThat(kept).isEqualTo(full);
    Draft cleared =
        DistributorRules.update(
            body(
                "email",
                "  ",
                "city",
                "",
                "contactPerson",
                null,
                "paymentTerms",
                null,
                "openingBalanceRupees",
                null,
                "active",
                null,
                "showInPurchases",
                null),
            full);
    assertThat(cleared.email()).isNull();
    assertThat(cleared.city()).isNull();
    assertThat(cleared.contactPerson()).isEqualTo("Ann");
    assertThat(cleared.paymentTerms()).isEqualTo("7 days credit");
    assertThat(cleared.openingBalanceRupees()).isEqualTo(10000);
    assertThat(cleared.active()).isFalse();
    assertThat(cleared.showInPurchases()).isFalse();

    Draft inactive = DistributorRules.update(body(), created);
    assertThat(inactive.active()).isTrue();
    assertThat(inactive.showInPurchases()).isTrue();
    assertThat(
            DistributorRules.update(body("active", true, "showInPurchases", true), full).active())
        .isTrue();
  }

  @Test
  void textMoneyTermsAndGstinAreRejectedWhenTheyAreNotAllowed() {
    assertInvalid(() -> DistributorRules.create(null), DistributorRules.NAME_REQUIRED);
    assertInvalid(() -> DistributorRules.create(body()), DistributorRules.NAME_REQUIRED);
    assertInvalid(
        () -> DistributorRules.create(body("name", null)), DistributorRules.NAME_REQUIRED);
    assertInvalid(() -> DistributorRules.create(body("name", 1)), DistributorRules.NAME_REQUIRED);
    assertInvalid(
        () -> DistributorRules.create(body("name", "  ")), DistributorRules.NAME_REQUIRED);
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", null)),
        DistributorRules.PHONE_REQUIRED);
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", " ")),
        DistributorRules.PHONE_REQUIRED);
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", "0000000000")),
        DistributorRules.PHONE_INVALID);
    assertThat(DistributorRules.create(body("name", "North", "phone", "+919000000000")).phone())
        .isEqualTo("9000000000");
    assertThat(DistributorRules.create(body("name", "North", "phone", "09000000000")).phone())
        .isEqualTo("9000000000");
    assertThat(DistributorRules.create(body("name", "North", "phone", "919000000000")).phone())
        .isEqualTo("9000000000");
    assertThat(DistributorRules.create(body("name", "North", "phone", "9190000000")).phone())
        .isEqualTo("9190000000");
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "gstin", "00AAAAA0000A1Z5")),
        DistributorRules.GSTIN_INVALID);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "gstin", "99AAAAA0000A1Z5")),
        DistributorRules.GSTIN_INVALID);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "gstin", "97aaaaa0000a1z5"))
                .gstin())
        .isEqualTo("97AAAAA0000A1Z5");
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "drugLicenceNumber", "AB")),
        DistributorRules.LICENCE);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "drugLicenceNumber", "A".repeat(41))),
        DistributorRules.LICENCE);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "drugLicenceNumber", "abcde"))
                .drugLicenceNumber())
        .isEqualTo("ABCDE");
    assertThat(DistributorRules.update(body("name", null), sample()).name()).isEqualTo("North");
    assertInvalid(
        () -> DistributorRules.update(body("name", " "), sample()), DistributorRules.NAME_REQUIRED);

    Draft named =
        DistributorRules.create(body("name", "North", "phone", "9000000000", "email", null));
    assertThat(named.email()).isNull();
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", "9000000000", "email", 4)),
        DistributorRules.EMAIL);
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", "9000000000", "gstin", "bad")),
        DistributorRules.GSTIN_INVALID);
    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", "9000000000", "gstin", 4)),
        DistributorRules.GSTIN_INVALID);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "drugLicenceNumber", "  "))
                .drugLicenceNumber())
        .isNull();

    for (String terms :
        List.of(
            "Advance",
            "On delivery",
            "7 days credit",
            "15 days credit",
            "30 days credit",
            "45 days credit")) {
      assertThat(
              DistributorRules.create(
                      body("name", "North", "phone", "9000000000", "paymentTerms", terms))
                  .paymentTerms())
          .isEqualTo(terms);
    }
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "paymentTerms", "")),
        DistributorRules.TERMS);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "paymentTerms", "30 Days Credit")),
        DistributorRules.TERMS);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "paymentTerms", 30)),
        DistributorRules.TERMS);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "paymentTerms", null))
                .paymentTerms())
        .isEqualTo("30 days credit");

    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "openingBalanceRupees", -1)),
        DistributorRules.OPENING);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "openingBalanceRupees", "10000")),
        DistributorRules.OPENING);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "openingBalanceRupees", 1.5)),
        DistributorRules.OPENING);
    assertInvalid(
        () ->
            DistributorRules.create(
                body(
                    "name",
                    "North",
                    "phone",
                    "9000000000",
                    "openingBalanceRupees",
                    Integer.MAX_VALUE + 1L)),
        DistributorRules.OPENING);
    assertThat(
            DistributorRules.create(
                    body(
                        "name",
                        "North",
                        "phone",
                        "9000000000",
                        "openingBalanceRupees",
                        Integer.MAX_VALUE))
                .openingBalanceRupees())
        .isEqualTo(Integer.MAX_VALUE);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "openingBalanceRupees", 12L))
                .openingBalanceRupees())
        .isEqualTo(12);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "openingBalanceRupees", null))
                .openingBalanceRupees())
        .isZero();
    assertThat(
            DistributorRules.update(body("openingBalanceRupees", null), sample())
                .openingBalanceRupees())
        .isEqualTo(10000);
    assertThat(
            DistributorRules.create(
                    body("name", "North", "phone", "9000000000", "openingBalance", 80))
                .openingBalanceRupees())
        .isZero();

    assertInvalid(
        () -> DistributorRules.create(body("name", "North", "phone", "9000000000", "active", "no")),
        DistributorRules.ACTIVE);
    assertInvalid(
        () ->
            DistributorRules.create(
                body("name", "North", "phone", "9000000000", "showInPurchases", "no")),
        DistributorRules.SHOW);
    assertThat(
            DistributorRules.create(body("name", "North", "phone", "9000000000", "active", null))
                .active())
        .isTrue();
    assertThat(
            DistributorRules.create(
                    body(
                        "name",
                        "North",
                        "phone",
                        "9000000000",
                        "active",
                        false,
                        "showInPurchases",
                        false))
                .showInPurchases())
        .isFalse();
  }

  @Test
  void openingBalanceLocksAfterTheFirstLineAndCodesSkipGaps() {
    Draft current = sample();
    assertThat(DistributorRules.keepOpening(current, 10000, false).openingBalanceRupees())
        .isEqualTo(10000);
    Draft changed =
        new Draft(
            current.name(),
            current.contactPerson(),
            current.phone(),
            current.email(),
            current.gstin(),
            current.drugLicenceNumber(),
            current.address(),
            current.city(),
            current.state(),
            current.paymentTerms(),
            20,
            current.active(),
            current.showInPurchases());
    assertThat(DistributorRules.keepOpening(changed, 10000, false).openingBalanceRupees())
        .isEqualTo(20);
    assertThat(DistributorRules.keepOpening(current, 10000, true)).isEqualTo(current);
    assertInvalid(
        () -> DistributorRules.keepOpening(changed, 10000, true), DistributorRules.OPENING_LOCKED);

    assertThat(DistributorRules.nextNumber(List.of())).isEqualTo(1);
    assertThat(DistributorRules.nextNumber(List.of(4, 2))).isEqualTo(5);
    assertThat(DistributorRules.nextNumber(List.of(1, 3))).isEqualTo(4);
    assertThat(DistributorRules.code("DST", 1)).isEqualTo("DST-001");
    assertThat(DistributorRules.code("DST", 999)).isEqualTo("DST-999");
    assertThat(DistributorRules.code("TXN", 1000)).isEqualTo("TXN-1000");
    assertInvalid(
        () -> DistributorRules.nextNumber(List.of(Integer.MAX_VALUE)), DistributorRules.CODES);

    UUID pharmacyId = UUID.randomUUID();
    Distributor row = Distributor.create(pharmacyId, 1, current);
    assertThat(row.getCode()).isEqualTo("DST-001");
    assertThat(row.draft()).isEqualTo(current);
    assertThat(row.getId()).isNotNull();
  }

  @Test
  void paymentsAndTheLedgerUseWholeRupees() {
    assertThat(DistributorRules.idempotency(" pay-1 ")).isEqualTo("pay-1");
    assertThat(DistributorRules.idempotency("k".repeat(64))).hasSize(64);
    assertInvalid(() -> DistributorRules.idempotency(null), DistributorRules.KEY_REQUIRED);
    assertInvalid(() -> DistributorRules.idempotency("  "), DistributorRules.KEY_REQUIRED);
    assertInvalid(() -> DistributorRules.idempotency("k".repeat(65)), DistributorRules.KEY_LONG);

    Payment paid =
        DistributorRules.payment(
            body("amountRupees", 40, "mode", " upi ", "note", "  paid "), "pay-1", 40);
    assertThat(paid.amountRupees()).isEqualTo(40);
    assertThat(paid.mode()).isEqualTo("upi");
    assertThat(paid.note()).isEqualTo("paid");
    assertThat(paid.idempotencyKey()).isEqualTo("pay-1");
    for (String mode : List.of("cash", "upi", "card", "bank_transfer")) {
      assertThat(DistributorRules.payment(body("amountRupees", 1, "mode", mode), "k", 10).mode())
          .isEqualTo(mode);
    }
    assertThat(
            DistributorRules.payment(body("amountRupees", 1, "mode", "cash", "note", " "), "k", 10)
                .note())
        .isNull();
    assertThat(
            DistributorRules.payment(body("amountRupees", 1, "mode", "cash", "note", null), "k", 10)
                .note())
        .isNull();
    assertInvalid(() -> DistributorRules.payment(null, "k", 10), DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () -> DistributorRules.payment(body("amount", 5, "mode", "cash"), "k", 10),
        DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", null, "mode", "cash"), "k", 10),
        DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 0, "mode", "cash"), "k", 10),
        DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1.2, "mode", "cash"), "k", 10),
        DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () ->
            DistributorRules.payment(
                body("amountRupees", Integer.MAX_VALUE + 1L, "mode", "cash"),
                "k",
                Integer.MAX_VALUE),
        DistributorRules.PAYMENT_MIN);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 11, "mode", "cash"), "k", 10),
        DistributorRules.PAYMENT_CAP);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1, "mode", "cash"), "k", -1),
        DistributorRules.PAYMENT_CAP);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1), "k", 10), DistributorRules.MODE);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1, "mode", null), "k", 10),
        DistributorRules.MODE);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1, "mode", 1), "k", 10),
        DistributorRules.MODE);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1, "mode", "UPI"), "k", 10),
        DistributorRules.MODE);
    assertInvalid(
        () -> DistributorRules.payment(body("amountRupees", 1, "mode", "cash", "note", 1), "k", 10),
        DistributorRules.NOTE);

    DistributorRules.movement(DistributorRules.PURCHASE, Integer.MAX_VALUE);
    DistributorRules.movement(DistributorRules.RETURN, 1);
    assertInvalid(
        () -> DistributorRules.movement(DistributorRules.PAYMENT, 1), DistributorRules.TYPE);
    assertInvalid(() -> DistributorRules.movement(null, 1), DistributorRules.TYPE);
    assertInvalid(
        () -> DistributorRules.movement(DistributorRules.PURCHASE, 0), DistributorRules.AMOUNT);

    List<Line> lines =
        List.of(
            new Line(DistributorRules.PURCHASE, 40),
            new Line(DistributorRules.PAYMENT, 10),
            new Line(DistributorRules.RETURN, 5),
            new Line("fee", 99));
    assertThat(DistributorRules.outstanding(100, lines)).isEqualTo(125);
    assertThat(DistributorRules.outstanding(100, List.of())).isEqualTo(100);
    assertThat(DistributorRules.running(100, List.of())).isEmpty();
    assertThat(DistributorRules.running(100, List.of(lines.get(0), lines.get(1))))
        .containsExactly(140, 130);
    assertThat(DistributorRules.total(lines, DistributorRules.PURCHASE)).isEqualTo(40);
    assertThat(DistributorRules.total(List.of(), DistributorRules.PAYMENT)).isZero();
    assertThat(
            DistributorRules.outstanding(
                Integer.MAX_VALUE, List.of(new Line(DistributorRules.PURCHASE, 1))))
        .isEqualTo(Integer.MAX_VALUE);
    assertThat(
            DistributorRules.outstanding(
                0,
                List.of(
                    new Line(DistributorRules.PAYMENT, Integer.MAX_VALUE),
                    new Line(DistributorRules.RETURN, Integer.MAX_VALUE))))
        .isEqualTo(Integer.MIN_VALUE);

    Instant recordedAt = Instant.parse("2026-05-13T04:30:00Z");
    DistributorTransaction transaction =
        DistributorTransaction.create(
            UUID.randomUUID(),
            UUID.randomUUID(),
            1,
            DistributorRules.PAYMENT,
            40,
            null,
            "paid",
            "upi",
            "pay-1",
            UUID.randomUUID(),
            recordedAt);
    assertThat(transaction.getCode()).isEqualTo("TXN-001");
    assertThat(transaction.getDistributorId()).isNotNull();
    assertThat(transaction.getType()).isEqualTo("payment");
    assertThat(transaction.getAmountRupees()).isEqualTo(40);
    assertThat(transaction.getReference()).isNull();
    assertThat(transaction.getNote()).isEqualTo("paid");
    assertThat(transaction.getMode()).isEqualTo("upi");
    assertThat(transaction.getIdempotencyKey()).isEqualTo("pay-1");
    assertThat(transaction.getActorAccountId()).isNotNull();
    assertThat(transaction.getRecordedAt()).isEqualTo(recordedAt);
  }

  @Test
  void statementWindowAndPageRejectABadRange() {
    assertThat(DistributorRules.page(null, null, null, null))
        .isEqualTo(new PageQuery(1, 25, null, null));
    assertThat(DistributorRules.page(" 2 ", null, "2026-05-01", null))
        .isEqualTo(new PageQuery(2, 25, LocalDate.parse("2026-05-01"), null));
    assertThat(DistributorRules.page(null, " 10 ", null, "2026-05-02"))
        .isEqualTo(new PageQuery(1, 10, null, LocalDate.parse("2026-05-02")));
    PageQuery sameDay = DistributorRules.page("1", "100", "2026-05-02", "2026-05-02");
    assertThat(sameDay.page()).isEqualTo(1);
    assertThat(sameDay.size()).isEqualTo(100);
    assertThat(sameDay.from()).isEqualTo(sameDay.to());
    assertInvalid(() -> DistributorRules.page("0", "25", null, null), DistributorRules.PAGE);
    assertInvalid(() -> DistributorRules.page("x", "25", null, null), DistributorRules.PAGE);
    assertInvalid(() -> DistributorRules.page("1", "0", null, null), DistributorRules.PAGE);
    assertInvalid(() -> DistributorRules.page("1", "101", null, null), DistributorRules.PAGE);
    assertInvalid(() -> DistributorRules.page("1", "n", null, null), DistributorRules.PAGE);
    assertInvalid(
        () -> DistributorRules.page("1", "25", "2026-05-02", "2026-05-01"), DistributorRules.RANGE);
    assertInvalid(() -> DistributorRules.page("1", "25", "nope", null), DistributorRules.RANGE);
    assertInvalid(() -> DistributorRules.page("1", "25", null, ""), DistributorRules.RANGE);

    LocalDate day = LocalDate.parse("2026-05-02");
    assertThat(DistributorRules.inWindow(day, null, null)).isTrue();
    assertThat(DistributorRules.inWindow(day, day, null)).isTrue();
    assertThat(DistributorRules.inWindow(day.minusDays(1), day, null)).isFalse();
    assertThat(DistributorRules.inWindow(day, null, day)).isTrue();
    assertThat(DistributorRules.inWindow(day.plusDays(1), null, day)).isFalse();
    assertThat(DistributorRules.inWindow(day, day, day)).isTrue();

    List<String> rows = List.of("a", "b", "c");
    assertThat(DistributorRules.slice(rows, 1, 1)).containsExactly("a");
    assertThat(DistributorRules.slice(rows, 2, 2)).containsExactly("c");
    assertThat(DistributorRules.slice(rows, 3, 2)).isEmpty();
    assertThat(DistributorRules.slice(List.of(), 1, 25)).isEmpty();
  }

  private static Draft sample() {
    return new Draft(
        "North",
        "Ann",
        "9000000000",
        "a@b.c",
        "29AAAAA0000A1Z5",
        "DL-12",
        "1 Road",
        "Bengaluru",
        "Karnataka",
        "30 days credit",
        10000,
        true,
        true);
  }

  private static Map<String, Object> body(Object... pairs) {
    Map<String, Object> fields = new HashMap<>();
    for (int index = 0; index < pairs.length; index += 2) {
      fields.put((String) pairs[index], pairs[index + 1]);
    }
    return fields;
  }

  private static void assertInvalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }

  private static void touch(Class<?> type) throws Exception {
    Constructor<?> constructor = type.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  @Test
  void csvQuotesDistributorRows() {
    assertThat(DistributorRules.csv(List.of()))
        .startsWith(
            "name,contactPerson,phone,gstin,drugLicenceNumber,paymentTerms,outstanding,status\n");
    assertThat(
            DistributorRules.csv(
                List.of(
                    new DistributorRules.DistributorCsvRow(
                        "North \"Wind\"",
                        "Ada",
                        "9000000000",
                        "29ABCDE1234F1Z5",
                        "DL1",
                        "cash",
                        100,
                        true),
                    new DistributorRules.DistributorCsvRow(
                        "South", null, null, null, null, null, 0, false))))
        .contains("\"North \"\"Wind\"\"\"")
        .contains("active")
        .contains("inactive");
  }
}
