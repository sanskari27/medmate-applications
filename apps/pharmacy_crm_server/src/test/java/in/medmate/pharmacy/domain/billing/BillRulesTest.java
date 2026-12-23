package in.medmate.pharmacy.domain.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.billing.BillRules.Conflict;
import in.medmate.pharmacy.domain.billing.BillRules.Invalid;
import in.medmate.pharmacy.domain.billing.BillRules.Missing;
import in.medmate.pharmacy.domain.billing.BillRules.OnlineLine;
import in.medmate.pharmacy.domain.billing.BillRules.OnlineRequest;
import in.medmate.pharmacy.domain.billing.BillRules.Priced;
import in.medmate.pharmacy.domain.billing.BillRules.PricedLine;
import in.medmate.pharmacy.domain.billing.BillRules.Request;
import in.medmate.pharmacy.domain.billing.BillRules.Shelf;
import in.medmate.pharmacy.domain.billing.BillRules.Sold;
import in.medmate.pharmacy.domain.billing.BillRules.Take;
import in.medmate.pharmacy.domain.offers.OfferWinner;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BillRulesTest {

  private static final YearMonth MONTH = YearMonth.of(2026, 12);

  @Test
  void hospitalPriceUsesPurchaseRateAndHidesDiscountUntilMrp() {
    Shelf batch = shelf("10.00", 5, 12, "2027-06", false, null);
    Map<String, Object> body = new HashMap<>();
    body.put("lines", List.of(line(2, null)));
    Priced priced =
        BillRules.priceHospital(
            BillRules.hospital(body, "City Hospital", "9999999999"), List.of(batch), 100, MONTH);
    assertThat(priced.tender()).isEqualTo("udhaar");
    assertThat(priced.subtotal()).isEqualByComparingTo("22.40");
    assertThat(priced.payable()).isEqualByComparingTo("22.40");
    assertThat(priced.lines().get(0).mrp()).isEqualByComparingTo("30.00");
    assertThat(priced.lines().get(0).unitPrice()).isEqualByComparingTo("11.20");
    assertThat(priced.lines().get(0).offerId()).isNull();
    Map<String, Object> discounted = new HashMap<>();
    discounted.put("lines", List.of(line(2, discount("percent", "10"))));
    invalid(
        BillRules.DISCOUNT,
        () ->
            BillRules.priceHospital(
                BillRules.hospital(discounted, "City Hospital", "9999999999"),
                List.of(batch),
                100,
                MONTH));
    Map<String, Object> mrpLine = line(2, discount("percent", "10"));
    mrpLine.put("rate", "mrp");
    Map<String, Object> mrpBody = new HashMap<>();
    mrpBody.put("lines", List.of(mrpLine));
    Priced atMrp =
        BillRules.priceHospital(
            BillRules.hospital(mrpBody, "City Hospital", "9999999999"), List.of(batch), 100, MONTH);
    assertThat(atMrp.subtotal()).isEqualByComparingTo("60.00");
    assertThat(atMrp.payable()).isEqualByComparingTo("54.00");
    assertThat(atMrp.lines().get(0).unitPrice()).isEqualByComparingTo("27.00");
    Map<String, Object> below = line(1, discount("percent", "70"));
    below.put("rate", "mrp");
    invalid(
        BillRules.UNIT,
        () ->
            BillRules.priceHospital(
                BillRules.hospital(Map.of("lines", List.of(below)), "City Hospital", "9999999999"),
                List.of(batch),
                100,
                MONTH));
    Map<String, Object> badRate = line(1, null);
    badRate.put("rate", "wholesale");
    invalid(
        BillRules.RATE_KIND,
        () -> BillRules.hospital(Map.of("lines", List.of(badRate)), "City Hospital", "9999999999"));
    Map<String, Object> numericRate = line(1, null);
    numericRate.put("rate", 1);
    invalid(
        BillRules.RATE_KIND,
        () ->
            BillRules.hospital(
                Map.of("lines", List.of(numericRate)), "City Hospital", "9999999999"));
    Map<String, Object> blankRate = line(1, null);
    blankRate.put("rate", " ");
    assertThat(
            BillRules.priceHospital(
                    BillRules.hospital(
                        Map.of("lines", List.of(blankRate)), "City Hospital", "9999999999"),
                    List.of(batch),
                    100,
                    MONTH)
                .payable())
        .isEqualByComparingTo("11.20");
    Map<String, Object> namedPurchase = line(1, null);
    namedPurchase.put("rate", "purchase");
    assertThat(
            BillRules.priceHospital(
                    BillRules.hospital(
                        Map.of("lines", List.of(namedPurchase)), "City Hospital", "9999999999"),
                    List.of(batch),
                    100,
                    MONTH)
                .payable())
        .isEqualByComparingTo("11.20");
    Map<String, Object> billOff = new HashMap<>();
    billOff.put("lines", List.of(line(1, null)));
    billOff.put("discount", discount("percent", "10"));
    invalid(
        BillRules.DISCOUNT,
        () ->
            BillRules.priceHospital(
                BillRules.hospital(billOff, "City Hospital", "9999999999"),
                List.of(batch),
                100,
                MONTH));
    Map<String, Object> atCost = line(1, discount("flat", "20.00"));
    atCost.put("rate", "mrp");
    assertThat(
            BillRules.priceHospital(
                    BillRules.hospital(
                        Map.of("lines", List.of(atCost)), "City Hospital", "9999999999"),
                    List.of(batch),
                    100,
                    MONTH)
                .lines()
                .get(0)
                .unitPrice())
        .isEqualByComparingTo("10.00");
    Map<String, Object> freeMrp = line(1, null);
    freeMrp.put("rate", "mrp");
    assertThat(
            BillRules.priceHospital(
                    BillRules.hospital(
                        Map.of("lines", List.of(freeMrp)), "City Hospital", "9999999999"),
                    List.of(shelf("0.00", 5, 12, "2027-06", false, null)),
                    100,
                    MONTH)
                .payable())
        .isEqualByComparingTo("30.00");
    Map<String, Object> other = line("med-a", "B2", 1, null);
    other.put("rate", "mrp");
    Shelf second =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B2",
            "2027-06",
            5,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null);
    Priced mixed =
        BillRules.priceHospital(
            BillRules.hospital(
                Map.of("lines", List.of(line(1, null), other)), "City Hospital", "9999999999"),
            List.of(batch, second),
            100,
            MONTH);
    assertThat(mixed.payable()).isEqualByComparingTo("41.20");
    Map<String, Object> clash = line(1, null);
    clash.put("rate", "mrp");
    invalid(
        BillRules.DUPLICATE,
        () ->
            BillRules.hospital(
                Map.of("lines", List.of(line(1, null), clash)), "City Hospital", "9999999999"));
    Shelf free = shelf("0.00", 5, 12, "2027-06", false, null);
    assertThatThrownBy(
            () ->
                BillRules.priceHospital(
                    BillRules.hospital(body, "City Hospital", "9999999999"),
                    List.of(free),
                    100,
                    MONTH))
        .isInstanceOf(Invalid.class)
        .hasMessage(BillRules.RATE);
    invalid(BillRules.LINES, () -> BillRules.hospital(null, "City Hospital", "9999999999"));
    invalid(BillRules.NAME, () -> BillRules.hospital(body, " ", "9999999999"));
    invalid(BillRules.PHONE, () -> BillRules.hospital(body, "City Hospital", "12"));
    Shelf unknown = shelf("10.00", 5, 12, "2027-06", null, null);
    invalid(
        BillRules.PRESCRIPTION_UNKNOWN,
        () ->
            BillRules.priceHospital(
                BillRules.hospital(body, "City Hospital", "9999999999"),
                List.of(unknown),
                100,
                MONTH));
    Shelf script = shelf("10.00", 5, 12, "2027-06", true, null);
    Priced blankScript =
        BillRules.priceHospital(
            BillRules.hospital(body, "City Hospital", "9999999999"), List.of(script), 100, MONTH);
    assertThat(blankScript.prescribedBy()).isNull();
    assertThat(blankScript.prescriptionNumber()).isNull();
    Map<String, Object> written = new HashMap<>(body);
    written.put("prescribedBy", "Dr Rao");
    written.put("prescriptionNumber", "RX1");
    Priced scripted =
        BillRules.priceHospital(
            BillRules.hospital(written, "City Hospital", "9999999999"),
            List.of(script),
            100,
            MONTH);
    assertThat(scripted.prescribedBy()).isEqualTo("Dr Rao");
    assertThat(scripted.prescriptionNumber()).isEqualTo("RX1");
    assertThat(scripted.lines().get(0).offerId()).isNull();
    Map<String, Object> wipedLine = line(1, discount("percent", "100"));
    wipedLine.put("rate", "mrp");
    Map<String, Object> wiped = new HashMap<>();
    wiped.put("lines", List.of(wipedLine));
    invalid(
        BillRules.UNIT,
        () ->
            BillRules.priceHospital(
                BillRules.hospital(wiped, "City Hospital", "9999999999"),
                List.of(batch),
                100,
                MONTH));
    Shelf loose =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            5,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null,
            true,
            10,
            10);
    Map<String, Object> strip = line(1, null);
    strip.put("looseQty", 2);
    Priced loosePriced =
        BillRules.priceHospital(
            BillRules.hospital(Map.of("lines", List.of(strip)), "City Hospital", "9999999999"),
            List.of(loose),
            100,
            MONTH);
    assertThat(loosePriced.lines().get(0).looseQty()).isEqualTo(2);
    assertThat(loosePriced.payable()).isEqualByComparingTo("13.44");
  }

  @Test
  void looseLinePricesStripsAndAPartStrip() {
    Shelf batch =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            5,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null,
            true,
            0,
            10);
    Map<String, Object> row = line(2, null);
    row.put("looseQty", 3);
    Priced priced = price(request("Ada", "cash", List.of(row), null), batch, 100);
    PricedLine sold = priced.lines().get(0);
    assertThat(sold.qty()).isEqualTo(2);
    assertThat(sold.looseQty()).isEqualTo(3);
    assertThat(sold.looseUnitPrice()).isEqualByComparingTo("3.00");
    assertThat(priced.payable()).isEqualByComparingTo("69.00");
    row.put("looseQty", 10);
    invalid(
        BillRules.LOOSE_PART, () -> price(request("Ada", "cash", List.of(row), null), batch, 100));
    Shelf sealed =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            5,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null);
    invalid(
        BillRules.NOT_LOOSE, () -> price(request("Ada", "cash", List.of(row), null), sealed, 100));
    Shelf unpacked =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            5,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null,
            true,
            0,
            null);
    invalid(
        BillRules.NOT_LOOSE,
        () -> price(request("Ada", "cash", List.of(row), null), unpacked, 100));
    row.put("looseQty", 1);
    Shelf empty =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            0,
            new BigDecimal("10.00"),
            new BigDecimal("30.00"),
            12,
            null,
            true,
            0,
            10);
    assertThatThrownBy(() -> price(request("Ada", "cash", List.of(row), null), empty, 100))
        .isInstanceOf(Conflict.class)
        .hasMessage(BillRules.SHORT);
    Shelf dust =
        new Shelf(
            "med-a",
            "Para",
            "Paracetamol",
            false,
            "B1",
            "2027-06",
            1,
            new BigDecimal("0.00"),
            new BigDecimal("0.01"),
            0,
            null,
            true,
            0,
            999);
    Map<String, Object> tiny = line(0, null);
    tiny.put("looseQty", 1);
    invalid(BillRules.UNIT, () -> price(request("Ada", "cash", List.of(tiny), null), dust, 100));
    Map<String, Object> negative = line(1, null);
    negative.put("looseQty", -1);
    invalid(
        BillRules.QTY, () -> price(request("Ada", "cash", List.of(negative), null), batch, 100));
    Map<String, Object> overflow = line(0, null);
    overflow.put("looseQty", Integer.MAX_VALUE);
    invalid(
        BillRules.QTY,
        () -> price(request("Ada", "cash", List.of(overflow, overflow), null), batch, 100));
  }

  @Test
  void tenderStaysItselfAndUdhaarRefusesWalkInNames() {
    for (String tender : List.of("cash", "udhaar", "card", "upi", "cod")) {
      String name = "udhaar".equals(tender) ? "Ada" : "Walk-in";
      Priced priced = price(request(name, tender, List.of(line(1, null)), null), shelf(), 100);
      assertThat(priced.tender()).isEqualTo(tender);
      assertThat(priced.payable()).isEqualByComparingTo("30.00");
    }
    invalid(
        UDHAAR(),
        () -> price(request("Walk-in", "udhaar", List.of(line(1, null)), null), shelf(), 100));
    invalid(
        UDHAAR(),
        () ->
            price(
                request("  Kiosk (self-order)  ", "udhaar", List.of(line(1, null)), null),
                shelf(),
                100));
    Priced lower = price(request("walk-in", "udhaar", List.of(line(1, null)), null), shelf(), 100);
    assertThat(lower.tender()).isEqualTo("udhaar");
    assertThat(lower.patientName()).isEqualTo("walk-in");
    invalid(
        UDHAAR(),
        () -> price(request("Walk - In", "udhaar", List.of(line(1, null)), null), shelf(), 100));
    assertThat(BillRules.collected(null, "Ada", "cash", new BigDecimal("30.00")))
        .isEqualByComparingTo("30.00");
    assertThat(BillRules.collected(Map.of("paid", "  "), "Ada", "cash", new BigDecimal("30.00")))
        .isEqualByComparingTo("30.00");
    assertThat(BillRules.collected(Map.of("paid", "10.00"), "Ada", "cash", new BigDecimal("30.00")))
        .isEqualByComparingTo("10.00");
    assertThat(BillRules.collected(Map.of("paid", "40.00"), "Ada", "upi", new BigDecimal("30.00")))
        .isEqualByComparingTo("30.00");
    invalid(
        WALK_IN_PAY(),
        () ->
            BillRules.collected(
                Map.of("paid", "10.00"), "Walk - In", "cash", new BigDecimal("30.00")));
    invalid(
        PAID(),
        () -> BillRules.collected(Map.of("paid", "10.00"), "Ada", "cod", new BigDecimal("30.00")));
    invalid(
        TENDER(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "credit",
                    "lines",
                    List.of(line(1, null)))));
    invalid(
        TENDER(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "Cash",
                    "lines",
                    List.of(line(1, null)))));
    invalid(TENDER(), () -> counter(body("Ada", 1, Map.of("tender", 1))));
  }

  @Test
  void lineDiscountCapsStopStaffAtTenAndOwnerAtOneHundred() {
    Priced staff =
        price(
            request("Ada", "cash", List.of(line(1, discount("percent", "10.00"))), null),
            shelf(),
            10);
    assertThat(staff.lines().get(0).unitPrice()).isEqualByComparingTo("27.00");
    assertThat(staff.payable()).isEqualByComparingTo("27.00");
    invalid(
        CAP(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("percent", "10.01"))), null),
                shelf(),
                10));
    invalid(
        CAP(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("percent", "100.00"))), null),
                shelf(),
                10));
    Priced flat =
        price(
            request("Ada", "cash", List.of(line(1, discount("flat", "3.00"))), null), shelf(), 10);
    assertThat(flat.lines().get(0).unitPrice()).isEqualByComparingTo("27.00");
    invalid(
        CAP(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("flat", "3.01"))), null),
                shelf(),
                10));
    invalid(
        UNIT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("percent", "100.00"))), null),
                shelf(),
                100));
    invalid(
        CAP(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("flat", "30.01"))), null),
                shelf(),
                100));
    Shelf dear = shelf("10.00", 5, 12, "2027-06", false, "28.00", "100.00");
    invalid(
        CAP(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("percent", "10.01")),
                dear,
                10));
    invalid(
        CAP(),
        () ->
            price(
                request(
                    "Ada",
                    "cash",
                    List.of(line(1, discount("percent", "10.00"))),
                    discount("flat", "0.01")),
                dear,
                10));
    Priced bill =
        price(
            request("Ada", "cash", List.of(line(1, null)), discount("percent", "50.00")),
            dear,
            100);
    assertThat(bill.payable()).isEqualByComparingTo("50.00");
    assertThat(bill.extraType()).isEqualTo("percent");
    assertThat(bill.extraValue()).isEqualByComparingTo("50.00");
    assertThat(bill.lines().get(0).unitPrice()).isEqualByComparingTo("100.00");
  }

  @Test
  void billExtraCannotPassTheCostFloor() {
    Shelf batch = shelf("20.00", 5, 12, "2027-06", false, "28.00");
    Priced onFloor =
        price(
            request("Ada", "cash", List.of(line(1, null)), discount("flat", "10.00")), batch, 100);
    assertThat(onFloor.payable()).isEqualByComparingTo("20.00");
    assertThat(onFloor.discount()).isEqualByComparingTo("10.00");
    assertThat(onFloor.subtotal()).isEqualByComparingTo("30.00");
    assertThat(onFloor.fee()).isEqualByComparingTo("0.00");
    invalid(
        FLOOR(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("flat", "11.00")),
                batch,
                100));
    Shelf free = shelf("0.00", 5, 12, "2027-06", false, "28.00");
    Priced cleared =
        price(
            request("Ada", "cash", List.of(line(1, null)), discount("percent", "100.00")),
            free,
            100);
    assertThat(cleared.payable()).isEqualByComparingTo("0.00");
    assertThat(cleared.lines().get(0).unitPrice()).isEqualByComparingTo("30.00");
    assertThat(cleared.lines().get(0).amount()).isEqualByComparingTo("0.00");
    invalid(
        UNIT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("percent", "50.00"))), null),
                shelf("80.00", 5, 12, "2027-06", false, "28.00", "100.00"),
                100));
    Priced atRate =
        price(
            request("Ada", "cash", List.of(line(1, null)), null),
            shelf("30.00", 5, 12, "2027-06", false, "28.00"),
            100);
    assertThat(atRate.payable()).isEqualByComparingTo("30.00");
  }

  @Test
  void gstSlabsAndExpiryAreRejectedBeforeAPrice() {
    for (int gst : List.of(0, 5, 12, 18)) {
      Priced priced =
          price(
              request("Ada", "cash", List.of(line(1, null)), null),
              shelf("10.00", 5, gst, "2026-12", false, "28.00"),
              100);
      assertThat(priced.lines().get(0).gst()).isEqualTo(gst);
    }
    invalid(
        GST_UNKNOWN(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, null, "2027-06", false, "28.00"),
                100));
    invalid(
        GST(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 28, "2027-06", false, "28.00"),
                100));
    invalid(
        GST(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 3, "2027-06", false, "28.00"),
                100));
    invalid(
        EXPIRED(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 12, "2026-11", false, "28.00"),
                100));
    invalid(
        EXPIRED(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 12, "soon", false, "28.00"),
                100));
    invalid(
        EXPIRED(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 12, null, false, "28.00"),
                100));
    invalid(
        EXPIRED(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 12, "  ", false, "28.00"),
                100));
    invalid(
        PRESCRIPTION(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), null),
                shelf("10.00", 5, 12, "2027-06", null, "28.00"),
                100));
  }

  @Test
  void offerThenCashierDiscountAndDuplicateLines() {
    List<OfferWinner.Candidate> offers =
        List.of(
            new OfferWinner.Candidate(
                "OFR-002", "flat", new BigDecimal("6.00"), "product", "med-a"));
    Priced priced =
        BillRules.price(
            request("Ada", "cash", List.of(line(2, null)), null),
            List.of(shelf()),
            offers,
            Map.of("OFR-002", "Six off"),
            100,
            MONTH);
    PricedLine line = priced.lines().get(0);
    assertThat(line.unitPrice()).isEqualByComparingTo("24.00");
    assertThat(line.discount()).isEqualByComparingTo("12.00");
    assertThat(line.offerId()).isEqualTo("OFR-002");
    assertThat(line.offerTitle()).isEqualTo("Six off");
    assertThat(line.qty()).isEqualTo(2);
    assertThat(priced.subtotal()).isEqualByComparingTo("60.00");
    assertThat(priced.discount()).isEqualByComparingTo("12.00");
    assertThat(priced.payable()).isEqualByComparingTo("48.00");
    assertThat(line.amount()).isEqualByComparingTo("48.00");
    assertThat(priced.prescribedBy()).isNull();
    Priced merged =
        price(
            request(
                "Ada",
                "cash",
                List.of(
                    line(1, discount("percent", "10.00")), line(2, discount("percent", "10.0"))),
                null),
            shelf(),
            100);
    assertThat(merged.lines()).hasSize(1);
    assertThat(merged.lines().get(0).qty()).isEqualTo(3);
    invalid(
        DUPLICATE(),
        () ->
            price(
                request(
                    "Ada",
                    "cash",
                    List.of(
                        line(1, discount("percent", "10.00")), line(1, discount("flat", "1.00"))),
                    null),
                shelf(),
                100));
    invalid(
        DUPLICATE(),
        () ->
            price(
                request(
                    "Ada",
                    "cash",
                    List.of(
                        line(1, discount("percent", "10.00")),
                        line(1, discount("percent", "5.00"))),
                    null),
                shelf(),
                100));
    invalid(
        QTY(),
        () ->
            price(
                request(
                    "Ada",
                    "cash",
                    List.of(line(Integer.MAX_VALUE, null), line(Integer.MAX_VALUE, null)),
                    null),
                shelf("10.00", Integer.MAX_VALUE, 12, "2027-06", false, "28.00"),
                100));
  }

  @Test
  void prescriptionFieldsAreStoredOnlyWhenRequired() {
    Map<String, Object> body = body("Ada", 1, Map.of());
    body.put("prescribedBy", "  Dr Ada  ");
    body.put("prescriptionNumber", "RX-1");
    Priced plain = price(BillRules.counter(body), shelf(), 100);
    assertThat(plain.prescribedBy()).isNull();
    assertThat(plain.prescriptionNumber()).isNull();
    Shelf rx = shelf("10.00", 5, 12, "2027-06", true, "28.00");
    assertThatThrownBy(() -> price(request("Ada", "cash", List.of(line(1, null)), null), rx, 100))
        .hasMessage(BillRules.DOCTOR);
    Map<String, Object> blank = body("Ada", 1, Map.of());
    blank.put("prescribedBy", "  ");
    assertThatThrownBy(() -> price(BillRules.counter(blank), rx, 100)).hasMessage(BillRules.DOCTOR);
    Map<String, Object> number = body("Ada", 1, Map.of());
    number.put("prescribedBy", "Dr Ada");
    Priced partial = price(BillRules.counter(number), rx, 100);
    assertThat(partial.prescribedBy()).isEqualTo("Dr Ada");
    assertThat(partial.prescriptionNumber()).isNull();
    Map<String, Object> ready = body("Ada", 1, Map.of());
    ready.put("prescribedBy", " Dr Ada ");
    ready.put("prescriptionNumber", " RX-9 ");
    Priced priced = price(BillRules.counter(ready), rx, 100);
    assertThat(priced.prescribedBy()).isEqualTo("Dr Ada");
    assertThat(priced.prescriptionNumber()).isEqualTo("RX-9");
    assertThat(priced.lines().get(0).composition()).isEqualTo("Paracetamol");
  }

  @Test
  void returnSplitsPaiseOntoTheEarliestUnits() {
    assertThat(BillRules.refund(new BigDecimal("10.00"), 3, 0, 1)).isEqualByComparingTo("3.34");
    assertThat(BillRules.refund(new BigDecimal("10.00"), 3, 1, 2)).isEqualByComparingTo("6.66");
    assertThat(BillRules.refund(new BigDecimal("10.00"), 3, 0, 3)).isEqualByComparingTo("10.00");
    invalid(RETURN_OVER(), () -> BillRules.refund(new BigDecimal("10.00"), 3, 0, 0));
    invalid(RETURN_OVER(), () -> BillRules.refund(new BigDecimal("10.00"), 3, -1, 1));
    invalid(RETURN_OVER(), () -> BillRules.refund(new BigDecimal("10.00"), 3, 2, 2));
    Sold sold = new Sold(0, "med-a", "Para", "B1", 3, 0, new BigDecimal("10.00"));
    List<Take> first =
        BillRules.quote(Map.of("lines", List.of(Map.of("position", 0, "qty", 1))), List.of(sold));
    assertThat(first).hasSize(1);
    assertThat(first.get(0).position()).isZero();
    assertThat(first.get(0).billPosition()).isZero();
    assertThat(first.get(0).qty()).isEqualTo(1);
    assertThat(first.get(0).amount()).isEqualByComparingTo("3.34");
    assertThat(first.get(0).productId()).isEqualTo("med-a");
    assertThat(first.get(0).name()).isEqualTo("Para");
    assertThat(first.get(0).batchNo()).isEqualTo("B1");
    Sold later = new Sold(0, "med-a", "Para", "B1", 3, 1, new BigDecimal("10.00"));
    assertThat(
            BillRules.quote(
                    Map.of("lines", List.of(Map.of("position", 0, "qty", 2))), List.of(later))
                .get(0)
                .amount())
        .isEqualByComparingTo("6.66");
    Sold mixed =
        new Sold(
            0,
            "med-a",
            "Para",
            "B1",
            2,
            0,
            new BigDecimal("69.00"),
            3,
            0,
            new BigDecimal("30.00"),
            new BigDecimal("3.00"),
            3,
            0);
    Take both =
        BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "qty", 1, "looseQty", 1))),
                List.of(mixed))
            .get(0);
    assertThat(both.qty()).isEqualTo(1);
    assertThat(both.looseQty()).isEqualTo(1);
    assertThat(both.loosePaidQty()).isEqualTo(1);
    assertThat(both.amount()).isEqualByComparingTo("33.00");
    Take tabletsOnly =
        BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "looseQty", 3))), List.of(mixed))
            .get(0);
    assertThat(tabletsOnly.qty()).isZero();
    assertThat(tabletsOnly.amount()).isEqualByComparingTo("9.00");
    Sold free =
        new Sold(
            0,
            "med-a",
            "Para",
            "B1",
            1,
            0,
            new BigDecimal("0.00"),
            2,
            0,
            new BigDecimal("0.00"),
            new BigDecimal("0.00"),
            0,
            2);
    assertThat(
            BillRules.quote(
                    Map.of("lines", List.of(Map.of("position", 0, "qty", 0, "looseQty", 2))),
                    List.of(free))
                .get(0)
                .amount())
        .isEqualByComparingTo("0.00");
    assertThat(
            BillRules.quote(
                    Map.of("lines", List.of(Map.of("position", 0, "qty", 1))), List.of(mixed))
                .get(0)
                .qty())
        .isEqualTo(1);
    Sold pricedOnly =
        new Sold(
            0,
            "med-a",
            "Para",
            "B1",
            1,
            0,
            new BigDecimal("10.00"),
            2,
            0,
            new BigDecimal("10.00"),
            null,
            2,
            0);
    assertThat(
            BillRules.quote(
                    Map.of("lines", List.of(Map.of("position", 0, "qty", 1, "looseQty", 1))),
                    List.of(pricedOnly))
                .get(0)
                .amount())
        .isEqualByComparingTo("10.00");
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "looseQty", 4))), List.of(mixed)));
    invalid(LINES(), () -> BillRules.quote(null, List.of(sold)));
    invalid(LINES(), () -> BillRules.quote(Map.of(), List.of(sold)));
    invalid(LINES(), () -> BillRules.quote(Map.of("lines", List.of()), List.of(sold)));
    invalid(RETURN_OVER(), () -> BillRules.quote(Map.of("lines", List.of("nope")), List.of(sold)));
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", "0", "qty", 1))), List.of(sold)));
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", -1, "qty", 1))), List.of(sold)));
    invalid(
        QTY(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "qty", 0))), List.of(sold)));
    invalid(
        QTY(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "qty", 1.5))), List.of(sold)));
    invalid(
        QTY(),
        () -> BillRules.quote(Map.of("lines", List.of(Map.of("position", 0))), List.of(sold)));
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of(
                    "lines",
                    List.of(Map.of("position", 0, "qty", 1), Map.of("position", 0, "qty", 1))),
                List.of(sold)));
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 4, "qty", 1))), List.of(sold)));
    invalid(
        RETURN_OVER(),
        () ->
            BillRules.quote(
                Map.of("lines", List.of(Map.of("position", 0, "qty", 4))), List.of(sold)));
    assertThat(BillRules.nextReturn(List.of())).isEqualTo(1);
    assertThat(BillRules.nextReturn(List.of("RET-004", "RET-001"))).isEqualTo(5);
    assertThat(BillRules.returnCode(1)).isEqualTo("RET-001");
    assertThat(BillRules.returnCode(999)).isEqualTo("RET-999");
    assertThat(BillRules.returnCode(1000)).isEqualTo("RET-1000");
    assertThat(BillRules.returnSplit(1, 2, 0, 1)).containsExactly(0, 1);
    assertThat(BillRules.returnSplit(1, 2, 1, 2)).containsExactly(1, 1);
    assertThat(BillRules.returnSplit(3, 2, 0, 5)).containsExactly(3, 2);
    assertThat(BillRules.returnSplit(null, null, 0, 2)).containsExactly(2, 0);
  }

  @Test
  void onlineCardStaysCardAndFeeDiscountAddToPayable() {
    Priced card =
        online(
            "card",
            new BigDecimal("2.00"),
            new BigDecimal("1.50"),
            List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
            List.of(shelf()));
    assertThat(card.tender()).isEqualTo("card");
    assertThat(card.subtotal()).isEqualByComparingTo("28.00");
    assertThat(card.discount()).isEqualByComparingTo("2.00");
    assertThat(card.fee()).isEqualByComparingTo("1.50");
    assertThat(card.payable()).isEqualByComparingTo("27.50");
    assertThat(card.extraType()).isEqualTo("flat");
    assertThat(card.lines().get(0).unitPrice()).isEqualByComparingTo("28.00");
    assertThat(card.lines().get(0).mrp()).isEqualByComparingTo("30.00");
    assertThat(card.lines().get(0).discount()).isEqualByComparingTo("0.00");
    assertThat(card.lines().get(0).amount()).isEqualByComparingTo("27.50");
    assertThat(card.lines().get(0).offerId()).isNull();
    Priced upi =
        online(
            "upi",
            null,
            null,
            List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
            List.of(shelf()));
    assertThat(upi.tender()).isEqualTo("upi");
    assertThat(upi.payable()).isEqualByComparingTo("28.00");
    assertThat(upi.extraType()).isEqualTo("none");
    assertThat(upi.discount()).isEqualByComparingTo("0.00");
    Priced cod =
        online(
            "cod",
            BigDecimal.ZERO.setScale(2),
            new BigDecimal("0.00"),
            List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
            List.of(shelf()));
    assertThat(cod.tender()).isEqualTo("cod");
    Shelf second =
        new Shelf(
            "med-b",
            "Other",
            null,
            false,
            "B2",
            "2027-06",
            4,
            new BigDecimal("4.00"),
            new BigDecimal("10.00"),
            5,
            new BigDecimal("10.00"));
    Priced split =
        online(
            "card",
            BigDecimal.ZERO.setScale(2),
            new BigDecimal("0.01"),
            List.of(
                new OnlineLine("med-a", "B1", 1, new BigDecimal("10.00")),
                new OnlineLine("med-b", "B2", 1, new BigDecimal("10.00"))),
            List.of(shelf("10.00", 5, 12, "2027-06", false, "10.00"), second));
    assertThat(split.payable()).isEqualByComparingTo("20.01");
    assertThat(split.lines()).hasSize(2);
    assertThat(split.lines().get(0).amount().add(split.lines().get(1).amount()))
        .isEqualByComparingTo("20.01");
    assertThat(split.lines().get(0).composition()).isEqualTo("Paracetamol");
    assertThat(split.lines().get(1).composition()).isNull();
    Priced merged =
        online(
            "card",
            null,
            null,
            List.of(
                new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00")),
                new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
            List.of(shelf()));
    assertThat(merged.lines()).hasSize(1);
    assertThat(merged.lines().get(0).qty()).isEqualTo(2);
    invalid(
        TENDER(),
        () ->
            online(
                "udhaar",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        TENDER(),
        () ->
            online(
                "cash",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        EXPIRED(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf("10.00", 5, 12, "2020-01", false, null))));
    invalid(
        GST_UNKNOWN(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf("10.00", 5, null, "2027-06", false, "28.00"))));
    invalid(
        ONLINE_PRICE(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, null)),
                List.of(shelf("10.00", 5, 12, "2027-06", false, null))));
    invalid(
        ONLINE_PRICE(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, BigDecimal.ZERO)),
                List.of(shelf("10.00", 5, 12, "2027-06", false, "0.00"))));
    invalid(
        BillRules.ABOVE_MRP,
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("30.01"))),
                List.of(shelf())));
    invalid(
        DISCOUNT(),
        () ->
            online(
                "card",
                new BigDecimal("100.00"),
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        DISCOUNT(),
        () ->
            online(
                "card",
                new BigDecimal("-1.00"),
                null,
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        FEE(),
        () ->
            online(
                "card",
                null,
                new BigDecimal("1.555"),
                List.of(new OnlineLine("med-a", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(LINES(), () -> online("card", null, null, null, List.of(shelf())));
    invalid(LINES(), () -> online("card", null, null, List.of(), List.of(shelf())));
    invalid(
        QTY(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 0, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        PRODUCT(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine(" ", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    invalid(
        BATCH(),
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    missing(
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("missing", "B1", 1, new BigDecimal("28.00"))),
                List.of(shelf())));
    conflict(
        () ->
            online(
                "card",
                null,
                null,
                List.of(new OnlineLine("med-a", "B1", 9, new BigDecimal("28.00"))),
                List.of(shelf())));
    conflict(() -> price(request("Ada", "cash", List.of(line(9, null)), null), shelf(), 100));
    missing(
        () ->
            price(
                request("Ada", "cash", List.of(line("missing", "B1", 1, null)), null),
                shelf(),
                100));
  }

  @Test
  void parsingRejectsABadBillBeforeStockIsRead() throws Exception {
    assertThat(BillRules.idempotency("  bill-1  ")).isEqualTo("bill-1");
    assertThat(BillRules.idempotency("k".repeat(64))).hasSize(64);
    invalid(KEY_REQUIRED(), () -> BillRules.idempotency(null));
    invalid(KEY_REQUIRED(), () -> BillRules.idempotency("   "));
    invalid(KEY_LONG(), () -> BillRules.idempotency("k".repeat(65)));
    assertThat(BillRules.number(null, 1)).isEqualTo("0001");
    assertThat(BillRules.number("INV-", 1)).isEqualTo("INV-0001");
    assertThat(BillRules.money(new BigDecimal("10"))).isEqualTo("10.00");
    invalid(NAME(), () -> BillRules.counter(null));
    invalid(
        NAME(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "  ",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(1, null)))));
    invalid(NAME(), () -> counter(body(1, 1, Map.of())));
    invalid(
        PHONE(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(1, null)))));
    invalid(PHONE(), () -> counter(body("Ada", 1, Map.of("patientPhone", 9999999999L))));
    assertThat(BillRules.customerPhone(" 9999999999 ")).isEqualTo("9999999999");
    invalid(PHONE(), () -> BillRules.customerPhone("999"));
    Priced trimmed =
        price(
            BillRules.counter(body(" Ada ", 1, Map.of("patientPhone", " 9999999999 "))),
            shelf(),
            100);
    assertThat(trimmed.patientName()).isEqualTo("Ada");
    assertThat(trimmed.patientPhone()).isEqualTo("9999999999");
    invalid(
        LINES(),
        () ->
            counter(Map.of("patientName", "Ada", "patientPhone", "9999999999", "tender", "cash")));
    invalid(
        LINES(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of())));
    invalid(
        LINES(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    "nope")));
    invalid(
        BATCH(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of("x"))));
    invalid(
        PRODUCT(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(" ", "B1", 1, null)))));
    invalid(
        BATCH(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line("med-a", " ", 1, null)))));
    invalid(
        QTY(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(0, null)))));
    invalid(
        QTY(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line("med-a", "B1", new BigDecimal("1.5"), null)))));
    invalid(
        DISCOUNT(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(1, null)),
                    "discount",
                    "10")));
    invalid(
        DISCOUNT(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(1, null)),
                    "discount",
                    Map.of("type", 1))));
    invalid(
        DISCOUNT(),
        () ->
            counter(
                Map.of(
                    "patientName",
                    "Ada",
                    "patientPhone",
                    "9999999999",
                    "tender",
                    "cash",
                    "lines",
                    List.of(line(1, null)),
                    "discount",
                    Map.of("type", "bogus"))));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("percent", "100.01")),
                shelf(),
                100));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("flat", "-1.00")),
                shelf(),
                100));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("flat", "1.001")),
                shelf(),
                100));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("flat", "")),
                shelf(),
                100));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, null)), discount("flat", "nope")),
                shelf(),
                100));
    invalid(
        DISCOUNT(),
        () ->
            price(
                request("Ada", "cash", List.of(line(1, discount("percent", 10))), null),
                shelf(),
                100));
    Map<String, Object> untyped = new HashMap<>();
    untyped.put("value", "5.00");
    Priced untypedDiscount =
        price(request("Ada", "cash", List.of(line(1, null)), untyped), shelf(), 100);
    assertThat(untypedDiscount.payable()).isEqualByComparingTo("30.00");
    assertThat(untypedDiscount.extraType()).isEqualTo("none");
    Priced none =
        price(
            request(
                "Ada", "cash", List.of(line(1, discount("", "5.00"))), discount("none", "9.00")),
            shelf(),
            100);
    assertThat(none.payable()).isEqualByComparingTo("30.00");
    assertThat(none.extraType()).isEqualTo("none");
    Priced zero =
        price(
            request("Ada", "cash", List.of(line(1, discount("percent", "0.00"))), null),
            shelf(),
            10);
    assertThat(zero.payable()).isEqualByComparingTo("30.00");
    Constructor<?> constructor = BillRules.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static Priced price(Request request, Shelf shelf, int cap) {
    return BillRules.price(request, List.of(shelf), List.of(), Map.of(), cap, MONTH);
  }

  private static Priced online(
      String tender,
      BigDecimal discount,
      BigDecimal fee,
      List<OnlineLine> lines,
      List<Shelf> shelf) {
    return BillRules.priceOnline(
        new OnlineRequest("Ada", "9999999999", tender, discount, fee, "Dr Rao", "RX-1", lines),
        shelf,
        MONTH);
  }

  private static Request request(
      String name, String tender, List<Map<String, Object>> lines, Map<String, Object> discount) {
    Map<String, Object> body = body(name, 1, Map.of());
    body.put("tender", tender);
    body.put("lines", lines);
    if (discount != null) {
      body.put("discount", discount);
    }
    return BillRules.counter(body);
  }

  private static Request counter(Map<String, Object> body) {
    return BillRules.counter(body);
  }

  private static Map<String, Object> body(Object name, int qty, Map<String, Object> extra) {
    Map<String, Object> body = new HashMap<>();
    body.put("patientName", name);
    body.put("patientPhone", "9999999999");
    body.put("tender", "cash");
    body.put("lines", List.of(line(qty, null)));
    body.putAll(extra);
    return body;
  }

  private static Map<String, Object> line(int qty, Map<String, Object> discount) {
    return line("med-a", "B1", qty, discount);
  }

  private static Map<String, Object> line(
      String productId, String batchNo, Object qty, Map<String, Object> discount) {
    Map<String, Object> row = new HashMap<>();
    row.put("productId", productId);
    row.put("batchNo", batchNo);
    row.put("qty", qty);
    if (discount != null) {
      row.put("discount", discount);
    }
    return row;
  }

  private static Map<String, Object> discount(String type, Object value) {
    Map<String, Object> row = new HashMap<>();
    row.put("type", type);
    if (value != null) {
      row.put("value", value);
    }
    return row;
  }

  private static Shelf shelf() {
    return shelf("10.00", 5, 12, "2027-06", false, "28.00");
  }

  @Test
  void listQueryPagesTodayAndMatchesAPayLabel() {
    assertThat(BillRules.page(null, null)).isEqualTo(new BillRules.PageQuery(1, 25));
    assertThat(BillRules.page(" ", " ")).isEqualTo(new BillRules.PageQuery(1, 25));
    assertThat(BillRules.page("2", "1000").size()).isEqualTo(50);
    assertThat(BillRules.page(" 3 ", " 10 ").page()).isEqualTo(3);
    invalid(BillRules.PAGE, () -> BillRules.page("0", "25"));
    invalid(BillRules.PAGE, () -> BillRules.page("1", "nope"));
    invalid(BillRules.RANGE, () -> BillRules.dates("2026-12-18", "2026-12-01"));
    invalid(BillRules.RANGE, () -> BillRules.dates("yesterday", null));
    assertThat(BillRules.dates(" ", " ").from()).isNull();
    assertThat(BillRules.dates("2026-12-18", " ").to()).isNull();
    BillRules.Window window =
        BillRules.window(BillRules.dates("2026-12-18", "2026-12-18"), ZoneId.of("Asia/Kolkata"));
    assertThat(window.from()).isEqualTo(Instant.parse("2026-12-17T18:30:00Z"));
    assertThat(window.to()).isEqualTo(Instant.parse("2026-12-18T18:30:00Z"));
    assertThat(BillRules.window(BillRules.dates(null, null), ZoneId.of("Asia/Kolkata")).from())
        .isNull();
    assertThat(BillRules.channels(null)).containsExactly("counter", "online", "hospital");
    assertThat(BillRules.channels(" ")).containsExactly("counter", "online", "hospital");
    assertThat(BillRules.channels("hospital")).containsExactly("hospital");
    assertThat(BillRules.channels("counter")).containsExactly("counter");
    assertThat(BillRules.channels("online")).containsExactly("online");
    invalid(BillRules.CHANNEL, () -> BillRules.channels("shop"));
    assertThat(BillRules.tenderFilter(null)).isNull();
    assertThat(BillRules.tenderFilter(" ")).isNull();
    assertThat(BillRules.tenderFilter("upi")).isEqualTo("upi");
    assertThat(BillRules.tenderFilter("return")).isEqualTo("return");
    invalid(BillRules.TENDER, () -> BillRules.tenderFilter("cheque"));
    assertThat(BillRules.settlement(null)).isNull();
    assertThat(BillRules.settlement(" ")).isNull();
    assertThat(BillRules.settlement("paid")).isEqualTo("paid");
    assertThat(BillRules.settlement("unpaid")).isEqualTo("unpaid");
    assertThat(BillRules.settlement("partial")).isEqualTo("partial");
    invalid(BillRules.SETTLEMENT, () -> BillRules.settlement("owing"));
    assertThat(BillRules.needle("  ")).isNull();
    assertThat(BillRules.like("100%")).isEqualTo("%100!%%");
    assertThat(BillRules.like("a_b!")).isEqualTo("%a!_b!!%");
    invalid(BillRules.QUERY, () -> BillRules.needle("x".repeat(81)));
    assertThat(BillRules.tenderHits("cash")).contains("cash", "cod");
    assertThat(BillRules.tenderHits("upi")).containsExactly("upi");
    assertThat(BillRules.tenderHits("return")).containsExactly("return");
    assertThat(BillRules.tenderHits(null)).isEmpty();
    assertThat(BillRules.hit("Udhaar", "INV-0002", "Bea", "9999999999", "udhaar")).isTrue();
    assertThat(BillRules.hit("cash on delivery", "INV-0001", "Ada", "9999999999", "cod")).isTrue();
    assertThat(BillRules.hit("98860", "INV-0001", "Ada", "9886012345", "cash")).isTrue();
    assertThat(BillRules.hit("Bea", "INV-0001", "Bea", "9999999999", "cash")).isTrue();
    assertThat(BillRules.hit("nobody", "INV-0001", "Ada", "9999999999", "cash")).isFalse();
    assertThat(BillRules.hit("nobody", "INV-0001", "Ada", "9999999999", null)).isFalse();
    assertThat(BillRules.hit("zzz", "INV-0001", null, "9999999999", "cash")).isFalse();
    assertThat(BillRules.hit(null, "INV-0001", "Ada", "9999999999", "cash")).isTrue();
    assertThat(BillRules.hit("ret", "RET-001", "Ada", "9999999999", null)).isTrue();
  }

  private static Shelf shelf(
      String rate, int qty, Integer gst, String expiry, Boolean prescription, String online) {
    return shelf(rate, qty, gst, expiry, prescription, online, "30.00");
  }

  private static Shelf shelf(
      String rate,
      int qty,
      Integer gst,
      String expiry,
      Boolean prescription,
      String online,
      String mrp) {
    return new Shelf(
        "med-a",
        "Para",
        "Paracetamol",
        prescription,
        "B1",
        expiry,
        qty,
        new BigDecimal(rate),
        new BigDecimal(mrp),
        gst,
        online == null ? null : new BigDecimal(online));
  }

  private static void invalid(String message, Runnable call) {
    assertThatThrownBy(call::run).isInstanceOf(Invalid.class).hasMessage(message);
  }

  private static void missing(Runnable call) {
    assertThatThrownBy(call::run).isInstanceOf(Missing.class).hasMessage(BillRules.BATCH_MISSING);
  }

  private static void conflict(Runnable call) {
    assertThatThrownBy(call::run).isInstanceOf(Conflict.class).hasMessage(BillRules.SHORT);
  }

  private static String UDHAAR() {
    return BillRules.UDHAAR;
  }

  private static String WALK_IN_PAY() {
    return BillRules.WALK_IN_PAY;
  }

  private static String PAID() {
    return BillRules.PAID;
  }

  private static String TENDER() {
    return BillRules.TENDER;
  }

  private static String CAP() {
    return BillRules.CAP;
  }

  private static String UNIT() {
    return BillRules.UNIT;
  }

  private static String FLOOR() {
    return BillRules.FLOOR;
  }

  private static String GST() {
    return BillRules.GST;
  }

  private static String GST_UNKNOWN() {
    return BillRules.GST_UNKNOWN;
  }

  private static String EXPIRED() {
    return BillRules.EXPIRED;
  }

  private static String PRESCRIPTION() {
    return BillRules.PRESCRIPTION_UNKNOWN;
  }

  private static String DUPLICATE() {
    return BillRules.DUPLICATE;
  }

  private static String QTY() {
    return BillRules.QTY;
  }

  private static String RETURN_OVER() {
    return BillRules.RETURN_OVER;
  }

  private static String LINES() {
    return BillRules.LINES;
  }

  private static String DISCOUNT() {
    return BillRules.DISCOUNT;
  }

  private static String FEE() {
    return BillRules.FEE;
  }

  private static String ONLINE_PRICE() {
    return BillRules.ONLINE_PRICE;
  }

  private static String KEY_REQUIRED() {
    return BillRules.KEY_REQUIRED;
  }

  private static String KEY_LONG() {
    return BillRules.KEY_LONG;
  }

  private static String NAME() {
    return BillRules.NAME;
  }

  private static String PHONE() {
    return BillRules.PHONE;
  }

  private static String BATCH() {
    return BillRules.BATCH;
  }

  private static String PRODUCT() {
    return BillRules.PRODUCT;
  }

  @Test
  void csvQuotesSaleRows() {
    assertThat(BillRules.csv(List.of()))
        .isEqualTo("channel,number,customer,phone,tender,soldAt,items,payable\n");
    String csv =
        BillRules.csv(
            List.of(
                new BillRules.SaleCsvRow(
                    "counter",
                    "INV-1",
                    "A\"da",
                    "9886012345",
                    "cash",
                    "2026-12-20T00:00:00Z",
                    2,
                    "60.00"),
                new BillRules.SaleCsvRow(
                    "counter",
                    "RET-1",
                    "Ada",
                    "9886012345",
                    null,
                    "2026-12-20T00:00:00Z",
                    1,
                    "30.00")));
    assertThat(csv).contains("\"A\"\"da\"").contains("INV-1");
  }
}
