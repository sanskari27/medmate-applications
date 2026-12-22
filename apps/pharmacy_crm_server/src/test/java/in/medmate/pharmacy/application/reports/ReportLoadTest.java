package in.medmate.pharmacy.application.reports;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.reports.ReportLoad.Rows;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.BillLine;
import in.medmate.pharmacy.domain.billing.BillRules.Priced;
import in.medmate.pharmacy.domain.billing.BillRules.PricedLine;
import in.medmate.pharmacy.domain.billing.BillRules.Take;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.domain.billing.SaleReturnLine;
import in.medmate.pharmacy.domain.crm.CreditRepayment;
import in.medmate.pharmacy.domain.crm.PatientRules.Repayment;
import in.medmate.pharmacy.domain.crm.PatientUdhaar;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.expenses.Expense;
import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.hospital.Hospital;
import in.medmate.pharmacy.domain.hospital.HospitalRepayment;
import in.medmate.pharmacy.domain.hospital.HospitalRules;
import in.medmate.pharmacy.domain.offers.Offer;
import in.medmate.pharmacy.domain.offers.OfferRules;
import in.medmate.pharmacy.domain.stock.InventoryBatch;
import in.medmate.pharmacy.domain.stock.InventoryMovement;
import in.medmate.pharmacy.domain.stock.InventoryProduct;
import in.medmate.pharmacy.domain.stock.Purchase;
import in.medmate.pharmacy.domain.stock.PurchaseLine;
import in.medmate.pharmacy.domain.stock.PurchaseReturn;
import in.medmate.pharmacy.domain.stock.PurchaseReturnLine;
import in.medmate.pharmacy.domain.stock.StockRules;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportLoadTest {

  private static final Instant NOW = Instant.parse("2026-11-13T08:00:00Z");
  private static final AppClock CLOCK = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));

  @Test
  void rowsBecomeBooksAndSkipInactiveOffersAndOtherLedgerTypes() {
    new ReportLoad();
    UUID pharmacyId = UUID.randomUUID();
    UUID actor = UUID.randomUUID();
    PricedLine priced =
        new PricedLine(
            0,
            "med-a",
            "Crocin",
            null,
            "B1",
            "2027-06",
            2,
            new BigDecimal("118.00"),
            new BigDecimal("118.00"),
            18,
            BigDecimal.ZERO,
            null,
            null,
            new BigDecimal("236.00"));
    Bill bill =
        Bill.create(
            pharmacyId,
            "INV-1",
            "counter",
            null,
            new Priced(
                "Ada",
                "9886012345",
                "cash",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                new BigDecimal("236.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("236.00"),
                List.of(priced)),
            null,
            actor,
            NOW);
    Bill bare =
        Bill.create(
            pharmacyId,
            "INV-0",
            "counter",
            null,
            new Priced(
                "Beena",
                "9886011111",
                "udhaar",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of()),
            null,
            actor,
            NOW);
    BillLine line = BillLine.create(pharmacyId, bill.getId(), priced, new BigDecimal("50.00"));
    SaleReturn returned =
        SaleReturn.create(
            pharmacyId, bill.getId(), "RET-001", new BigDecimal("118.00"), actor, NOW);
    SaleReturn header =
        SaleReturn.create(
            pharmacyId, UUID.randomUUID(), "RET-002", new BigDecimal("1.00"), actor, NOW);
    SaleReturnLine returnLine =
        SaleReturnLine.create(
            pharmacyId,
            returned.getId(),
            new Take(0, 0, "med-a", "Crocin", "B1", 1, new BigDecimal("118.00")));
    Distributor distributor =
        Distributor.create(
            pharmacyId,
            1,
            new Draft(
                "Bengaluru",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "30 days credit",
                0,
                true,
                true));
    StockRules.Bill totals =
        new StockRules.Bill(
            new BigDecimal("100.00"), new BigDecimal("12.00"), new BigDecimal("112.00"), 112);
    Purchase purchase =
        Purchase.create(
            pharmacyId,
            1,
            new StockRules.PurchaseDraft(
                "DST-001", "INV-9", LocalDate.of(2026, 11, 3), List.of(), totals),
            actor,
            NOW);
    Purchase missing =
        Purchase.create(
            pharmacyId,
            2,
            new StockRules.PurchaseDraft(
                "NOPE", "INV-8", LocalDate.of(2026, 11, 3), List.of(), totals),
            actor,
            NOW);
    PurchaseLine purchaseLine =
        PurchaseLine.create(
            pharmacyId,
            purchase.getId(),
            0,
            new StockRules.Line(
                "med-a",
                "B1",
                "2027-06",
                10,
                2,
                new BigDecimal("10.00"),
                new BigDecimal("30.00"),
                12,
                new BigDecimal("100.00")));
    PurchaseReturn purchaseReturn =
        PurchaseReturn.create(pharmacyId, 1, purchase, totals, actor, NOW, "Damaged");
    PurchaseReturn orphanReturn =
        PurchaseReturn.create(pharmacyId, 2, missing, totals, actor, NOW, "Damaged");
    PurchaseReturnLine purchaseReturnLine =
        PurchaseReturnLine.create(
            pharmacyId, purchaseReturn.getId(), new StockRules.Asked(0, 4, 0));
    Expense expense =
        Expense.create(
            pharmacyId,
            1001,
            new ExpenseRules.Draft(
                LocalDate.of(2026, 11, 10),
                "Landlord",
                "Rent Expense",
                "cash",
                new BigDecimal("118.00"),
                18,
                null),
            "exp-1",
            actor,
            NOW);
    CreditRepayment repayment =
        CreditRepayment.create(
            pharmacyId,
            "9886011111",
            "CR-001",
            new Repayment(new BigDecimal("50.00"), "upi", null),
            "cr-1",
            actor,
            NOW);
    DistributorTransaction payment =
        DistributorTransaction.create(
            pharmacyId,
            distributor.getId(),
            1,
            "payment",
            20,
            null,
            null,
            "cash",
            null,
            actor,
            NOW);
    DistributorTransaction purchaseTxn =
        DistributorTransaction.create(
            pharmacyId, UUID.randomUUID(), 2, "purchase", 10, null, null, "cash", null, actor, NOW);
    InventoryProduct product =
        InventoryProduct.create(
            pharmacyId, "med-a", "Crocin", null, null, null, "10's", "Tablet", false, 20);
    product.hsn("300490");
    product.locate("A1", null);
    InventoryProduct plain =
        InventoryProduct.create(pharmacyId, "zinc", "Zinc", null, null, null, null, null, false, 5);
    InventoryBatch batch =
        InventoryBatch.open(
            pharmacyId,
            new StockRules.Line(
                "med-a",
                "B1",
                "2027-06",
                5,
                0,
                new BigDecimal("999.00"),
                new BigDecimal("118.00"),
                18,
                new BigDecimal("4995.00")));
    Offer active =
        Offer.create(
            pharmacyId,
            "OFR-002",
            new OfferRules.Draft(
                "Flat", "OFF", "flat", new BigDecimal("6.00"), "product", "med-a", true),
            NOW);
    Offer inactive =
        Offer.create(
            pharmacyId,
            "OFR-003",
            new OfferRules.Draft("Off", "OFF2", "flat", new BigDecimal("1.00"), "all", null, false),
            NOW);
    PatientUdhaar udhaar =
        PatientUdhaar.open(pharmacyId, "9886011111", "INV-0", NOW, new BigDecimal("118.00"));
    Hospital hospital =
        Hospital.open(
            pharmacyId,
            HospitalRules.draft(
                Map.of("name", "City Care", "phone", "9999999999", "contactName", "Ada")),
            NOW);
    Hospital phoneOnly =
        Hospital.open(
            pharmacyId,
            HospitalRules.draft(
                Map.of("name", "Night Ward", "phone", "7777777777", "contactName", "Bea")),
            NOW);
    Bill hospitalBill =
        Bill.create(
            pharmacyId,
            "INV-H",
            "hospital",
            null,
            new Priced(
                "City Care",
                "8888888888",
                "udhaar",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of()),
            null,
            actor,
            NOW);
    hospitalBill.assignHospital(hospital.getId());
    Bill hospitalWithoutId =
        Bill.create(
            pharmacyId,
            "INV-HN",
            "hospital",
            null,
            new Priced(
                "Ward",
                "6666666666",
                "udhaar",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of()),
            null,
            actor,
            NOW);
    HospitalRepayment repaid =
        HospitalRepayment.create(
            pharmacyId,
            hospital.getId(),
            "HR-001",
            HospitalRules.repayment(Map.of("amount", "40.00", "mode", "cash")),
            "hr-1",
            actor,
            NOW);
    HospitalRepayment missingHospital =
        HospitalRepayment.create(
            pharmacyId,
            UUID.randomUUID(),
            "HR-002",
            HospitalRules.repayment(Map.of("amount", "10.00", "mode", "upi")),
            "hr-2",
            actor,
            NOW);
    HospitalRepayment fromHospitalPhone =
        HospitalRepayment.create(
            pharmacyId,
            phoneOnly.getId(),
            "HR-003",
            HospitalRules.repayment(Map.of("amount", "5.00", "mode", "cash")),
            "hr-3",
            actor,
            NOW);

    ReportBooks books =
        ReportLoad.books(
            new Rows(
                List.of(bill, bare, hospitalBill, hospitalWithoutId),
                List.of(line),
                List.of(returned, header),
                List.of(returnLine),
                List.of(purchase, missing),
                List.of(purchaseLine),
                List.of(purchaseReturn, orphanReturn),
                List.of(purchaseReturnLine),
                List.of(expense),
                List.of(repayment),
                List.of(distributor),
                List.of(payment, purchaseTxn),
                List.of(product, plain),
                List.of(batch),
                List.of(active, inactive),
                List.of(udhaar),
                List.of(hospital, phoneOnly),
                List.of(repaid, missingHospital, fromHospitalPhone)),
            CLOCK);

    assertThat(books.bills()).hasSize(4);
    assertThat(books.bills().get(0).lines()).hasSize(1);
    assertThat(books.bills().get(0).lines().get(0).rate()).isEqualByComparingTo("50.00");
    assertThat(books.bills().get(1).lines()).isEmpty();
    assertThat(books.saleReturns()).extracting(ReportBooks.SaleReturn::party).contains("Ada", "");
    assertThat(books.purchases())
        .extracting(ReportBooks.Purchase::supplier)
        .contains("Bengaluru", "NOPE");
    assertThat(books.purchaseReturns())
        .extracting(ReportBooks.PurchaseReturn::supplier)
        .contains("Bengaluru", "PUR-002");
    assertThat(books.purchaseReturns().get(1).lines()).isEmpty();
    assertThat(books.payments()).hasSize(1);
    assertThat(books.payments().get(0).party()).isEqualTo("Bengaluru");
    DistributorTransaction unknown =
        DistributorTransaction.create(
            pharmacyId, UUID.randomUUID(), 3, "payment", 5, null, null, "upi", null, actor, NOW);
    ReportBooks unnamed =
        ReportLoad.books(
            new Rows(
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(unknown),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()),
            CLOCK);
    assertThat(unnamed.payments().get(0).party()).isEqualTo("Distributor");
    assertThat(books.offers()).extracting(ReportBooks.Offer::code).containsExactly("OFR-002");
    assertThat(books.products().get(0).hsn()).isEqualTo("300490");
    assertThat(books.products().get(1).hsn()).isNull();
    assertThat(books.products().get(0).batches()).hasSize(1);
    assertThat(books.products().get(1).batches()).isEmpty();
    assertThat(books.udhaar()).hasSize(1);
    assertThat(books.expenses()).hasSize(1);
    assertThat(books.repayments()).hasSize(1);
    assertThat(books.repayments().get(0).phone()).isEqualTo("9886011111");
    assertThat(books.hospitalReceipts())
        .extracting(ReportBooks.HospitalReceipt::code)
        .containsExactly("HR-001", "HR-002", "HR-003");
    assertThat(books.hospitalReceipts().get(0).hospitalId()).isEqualTo(hospital.getId());
    assertThat(books.hospitalReceipts().get(0).party()).isEqualTo("City Care");
    assertThat(books.hospitalReceipts().get(0).phone()).isEqualTo("8888888888");
    assertThat(books.hospitalReceipts().get(1).party()).isEqualTo("Hospital");
    assertThat(books.hospitalReceipts().get(1).phone()).isEmpty();
    assertThat(books.hospitalReceipts().get(2).party()).isEqualTo("Night Ward");
    assertThat(books.hospitalReceipts().get(2).phone()).isEqualTo("7777777777");
    assertThat(books.bills().get(0).channel()).isEqualTo("counter");
    assertThat(books.bills().get(0).hospitalId()).isNull();
    assertThat(books.bills().get(2).channel()).isEqualTo("hospital");
    assertThat(books.bills().get(2).hospitalId()).isEqualTo(hospital.getId());
    assertThat(books.bills().get(3).channel()).isEqualTo("hospital");
    assertThat(books.bills().get(3).hospitalId()).isNull();
    assertThat(books.bills().get(0).soldOn()).isEqualTo(LocalDate.of(2026, 11, 13));
    BillLine tagged =
        BillLine.create(pharmacyId, bill.getId(), priced, new BigDecimal("50.00"), "300490", 2, 0);
    BillLine blankBatch = org.mockito.Mockito.mock(BillLine.class);
    org.mockito.Mockito.when(blankBatch.getBillId()).thenReturn(bill.getId());
    org.mockito.Mockito.when(blankBatch.getPosition()).thenReturn(1);
    org.mockito.Mockito.when(blankBatch.getProductId()).thenReturn("med-a");
    org.mockito.Mockito.when(blankBatch.getName()).thenReturn("Crocin");
    org.mockito.Mockito.when(blankBatch.getQty()).thenReturn(1);
    org.mockito.Mockito.when(blankBatch.getReturnedQty()).thenReturn(0);
    org.mockito.Mockito.when(blankBatch.getGst()).thenReturn(18);
    org.mockito.Mockito.when(blankBatch.getAmount()).thenReturn(new BigDecimal("10.00"));
    org.mockito.Mockito.when(blankBatch.getRate()).thenReturn(new BigDecimal("10.00"));
    org.mockito.Mockito.when(blankBatch.getHsn()).thenReturn(null);
    org.mockito.Mockito.when(blankBatch.getBatchNo()).thenReturn(null);
    Distributor coded =
        Distributor.create(
            pharmacyId,
            1,
            new Draft(
                "Coded",
                null,
                "9999999999",
                null,
                "29ABCDE1234F1Z5",
                null,
                null,
                null,
                null,
                "30 days credit",
                0,
                true,
                true));
    ReportBooks filled =
        ReportLoad.books(
            new Rows(
                List.of(bill),
                List.of(tagged, blankBatch),
                List.of(),
                List.of(),
                List.of(purchase),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(coded),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()),
            CLOCK);
    assertThat(filled.bills().get(0).lines().get(0).hsn()).isEqualTo("300490");
    assertThat(filled.bills().get(0).lines().get(1).batchNo()).isEmpty();
    assertThat(filled.purchases().get(0).gstin()).isEqualTo("29ABCDE1234F1Z5");
    assertThat(filled.suppliers().get(0).phone()).isEqualTo("9999999999");
  }

  @Test
  void feesLooseFieldsAndMissingReturnAmountsStayOnTheBooks() {
    UUID pharmacyId = UUID.randomUUID();
    UUID actor = UUID.randomUUID();
    PricedLine first =
        new PricedLine(
            0,
            "med-a",
            "Crocin",
            null,
            "B1",
            "2027-06",
            1,
            new BigDecimal("118.00"),
            new BigDecimal("118.00"),
            18,
            BigDecimal.ZERO,
            "OFR-1",
            "Offer",
            new BigDecimal("118.00"));
    PricedLine second =
        new PricedLine(
            1,
            "zinc",
            "Zinc",
            null,
            "Z1",
            "2027-06",
            1,
            new BigDecimal("10.00"),
            new BigDecimal("10.00"),
            0,
            BigDecimal.ZERO,
            null,
            null,
            new BigDecimal("10.00"));
    Bill billed =
        Bill.create(
            pharmacyId,
            "INV-F",
            "counter",
            null,
            new Priced(
                "Ada",
                "9886012345",
                "cash",
                "Dr Rao",
                "RX-1",
                "none",
                BigDecimal.ZERO,
                new BigDecimal("128.00"),
                new BigDecimal("1.00"),
                new BigDecimal("8.00"),
                new BigDecimal("135.00"),
                List.of(first, second)),
            null,
            actor,
            NOW);
    Bill zero =
        Bill.create(
            pharmacyId,
            "INV-Z",
            "counter",
            null,
            new Priced(
                "Beena",
                "9886011111",
                "cash",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("5.00"),
                new BigDecimal("5.00"),
                List.of()),
            null,
            actor,
            NOW);
    BillLine lineA = BillLine.create(pharmacyId, billed.getId(), first, new BigDecimal("50.00"));
    BillLine lineB = BillLine.create(pharmacyId, billed.getId(), second, new BigDecimal("4.00"));
    BillLine zeroA = org.mockito.Mockito.mock(BillLine.class);
    org.mockito.Mockito.when(zeroA.getBillId()).thenReturn(zero.getId());
    org.mockito.Mockito.when(zeroA.getPosition()).thenReturn(0);
    org.mockito.Mockito.when(zeroA.getProductId()).thenReturn("med-a");
    org.mockito.Mockito.when(zeroA.getName()).thenReturn("Crocin");
    org.mockito.Mockito.when(zeroA.getQty()).thenReturn(1);
    org.mockito.Mockito.when(zeroA.getReturnedQty()).thenReturn(0);
    org.mockito.Mockito.when(zeroA.getGst()).thenReturn(0);
    org.mockito.Mockito.when(zeroA.getAmount()).thenReturn(BigDecimal.ZERO);
    org.mockito.Mockito.when(zeroA.getRate()).thenReturn(BigDecimal.ZERO);
    org.mockito.Mockito.when(zeroA.getHsn()).thenReturn("");
    org.mockito.Mockito.when(zeroA.getBatchNo()).thenReturn("B1");
    BillLine zeroB = org.mockito.Mockito.mock(BillLine.class);
    org.mockito.Mockito.when(zeroB.getBillId()).thenReturn(zero.getId());
    org.mockito.Mockito.when(zeroB.getPosition()).thenReturn(1);
    org.mockito.Mockito.when(zeroB.getProductId()).thenReturn("zinc");
    org.mockito.Mockito.when(zeroB.getName()).thenReturn("Zinc");
    org.mockito.Mockito.when(zeroB.getQty()).thenReturn(1);
    org.mockito.Mockito.when(zeroB.getReturnedQty()).thenReturn(0);
    org.mockito.Mockito.when(zeroB.getGst()).thenReturn(0);
    org.mockito.Mockito.when(zeroB.getAmount()).thenReturn(BigDecimal.ZERO);
    org.mockito.Mockito.when(zeroB.getRate()).thenReturn(BigDecimal.ZERO);
    org.mockito.Mockito.when(zeroB.getHsn()).thenReturn("");
    org.mockito.Mockito.when(zeroB.getBatchNo()).thenReturn("Z1");
    SaleReturn returned =
        SaleReturn.create(pharmacyId, billed.getId(), "RET-F", new BigDecimal("10.00"), actor, NOW);
    SaleReturnLine matched =
        SaleReturnLine.create(
            pharmacyId,
            returned.getId(),
            new Take(0, 0, "med-a", "Crocin", "B1", 1, new BigDecimal("118.00")));
    SaleReturnLine missingPos =
        SaleReturnLine.create(
            pharmacyId,
            returned.getId(),
            new Take(1, 9, "zinc", "Zinc", "Z1", 1, new BigDecimal("10.00")));
    SaleReturn zeroReturn =
        SaleReturn.create(pharmacyId, zero.getId(), "RET-Z", new BigDecimal("1.00"), actor, NOW);
    SaleReturnLine zeroLine =
        SaleReturnLine.create(
            pharmacyId,
            zeroReturn.getId(),
            new Take(0, 0, "med-a", "Crocin", "B1", 1, new BigDecimal("1.00")));
    Purchase undated = org.mockito.Mockito.mock(Purchase.class);
    UUID purchaseId = UUID.randomUUID();
    org.mockito.Mockito.when(undated.getId()).thenReturn(purchaseId);
    org.mockito.Mockito.when(undated.getCode()).thenReturn("PUR-U");
    org.mockito.Mockito.when(undated.getDistributorCode()).thenReturn("DST-U");
    org.mockito.Mockito.when(undated.getInvoiceNo()).thenReturn("U");
    org.mockito.Mockito.when(undated.getRecordedAt()).thenReturn(NOW);
    org.mockito.Mockito.when(undated.getLedgerAmount()).thenReturn(1);
    org.mockito.Mockito.when(undated.getInvoiceDate()).thenReturn(null);
    PurchaseReturn blankReturn = org.mockito.Mockito.mock(PurchaseReturn.class);
    UUID returnId = UUID.randomUUID();
    org.mockito.Mockito.when(blankReturn.getId()).thenReturn(returnId);
    org.mockito.Mockito.when(blankReturn.getCode()).thenReturn("PRET-U");
    org.mockito.Mockito.when(blankReturn.getPurchaseCode()).thenReturn("PUR-U");
    org.mockito.Mockito.when(blankReturn.getRecordedAt()).thenReturn(NOW);
    org.mockito.Mockito.when(blankReturn.getLedgerAmount()).thenReturn(1);
    org.mockito.Mockito.when(blankReturn.getTaxable()).thenReturn(null);
    org.mockito.Mockito.when(blankReturn.getGst()).thenReturn(null);
    org.mockito.Mockito.when(blankReturn.getTotal()).thenReturn(null);
    InventoryMovement movement =
        InventoryMovement.create(
            pharmacyId,
            "med-a",
            "B1",
            "sale",
            1,
            0,
            new BigDecimal("50.00"),
            "INV-F",
            actor,
            NOW,
            2,
            0);
    ReportBooks books =
        ReportLoad.books(
            new Rows(
                List.of(billed, zero),
                List.of(lineA, lineB, zeroA, zeroB),
                List.of(returned, zeroReturn),
                List.of(matched, missingPos, zeroLine),
                List.of(undated),
                List.of(),
                List.of(blankReturn),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(movement),
                null,
                true),
            CLOCK);
    assertThat(books.bills().get(0).fee()).isEqualByComparingTo("8.00");
    assertThat(books.bills().get(0).prescribedBy()).isEqualTo("Dr Rao");
    assertThat(books.bills().get(0).lines().get(0).amount()).isLessThan(new BigDecimal("118.00"));
    assertThat(books.bills().get(1).lines().get(0).amount()).isEqualByComparingTo("0.00");
    assertThat(books.saleReturns().get(0).lines()).hasSize(2);
    assertThat(books.purchases().get(0).invoiceDate()).isEqualTo(LocalDate.of(2026, 11, 13));
    assertThat(books.purchaseReturns().get(0).taxable()).isEqualByComparingTo("0.00");
    assertThat(books.movements()).hasSize(1);
    assertThat(books.cashOpening()).isEqualByComparingTo("0.00");
    assertThat(books.cashOpeningSet()).isTrue();
  }

  @Test
  void feeOnAnEmptyBillAndANullOriginalAmountStayOnTheReturn() {
    UUID pharmacyId = UUID.randomUUID();
    UUID actor = UUID.randomUUID();
    Bill empty =
        Bill.create(
            pharmacyId,
            "INV-E",
            "counter",
            null,
            new Priced(
                "Ada",
                "9886012345",
                "cash",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("8.00"),
                new BigDecimal("8.00"),
                List.of()),
            null,
            actor,
            NOW);
    Bill billed =
        Bill.create(
            pharmacyId,
            "INV-N",
            "counter",
            null,
            new Priced(
                "Ada",
                "9886012345",
                "cash",
                null,
                null,
                "none",
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                List.of(
                    new PricedLine(
                        0,
                        "med-a",
                        "Crocin",
                        null,
                        "B1",
                        "2027-06",
                        1,
                        new BigDecimal("10.00"),
                        new BigDecimal("10.00"),
                        0,
                        BigDecimal.ZERO,
                        null,
                        null,
                        new BigDecimal("10.00")))),
            null,
            actor,
            NOW);
    BillLine blankAmount = org.mockito.Mockito.mock(BillLine.class);
    org.mockito.Mockito.when(blankAmount.getBillId()).thenReturn(billed.getId());
    org.mockito.Mockito.when(blankAmount.getPosition()).thenReturn(0);
    org.mockito.Mockito.when(blankAmount.getProductId()).thenReturn("med-a");
    org.mockito.Mockito.when(blankAmount.getName()).thenReturn("Crocin");
    org.mockito.Mockito.when(blankAmount.getQty()).thenReturn(1);
    org.mockito.Mockito.when(blankAmount.getReturnedQty()).thenReturn(0);
    org.mockito.Mockito.when(blankAmount.getGst()).thenReturn(0);
    org.mockito.Mockito.when(blankAmount.getAmount()).thenReturn(null);
    org.mockito.Mockito.when(blankAmount.getRate()).thenReturn(BigDecimal.ZERO);
    org.mockito.Mockito.when(blankAmount.getHsn()).thenReturn("");
    org.mockito.Mockito.when(blankAmount.getBatchNo()).thenReturn("B1");
    SaleReturn returned =
        SaleReturn.create(pharmacyId, billed.getId(), "RET-N", new BigDecimal("10.00"), actor, NOW);
    SaleReturnLine taken =
        SaleReturnLine.create(
            pharmacyId,
            returned.getId(),
            new Take(0, 0, "med-a", "Crocin", "B1", 1, new BigDecimal("10.00")));
    ReportBooks books =
        ReportLoad.books(
            new Rows(
                List.of(empty, billed),
                List.of(blankAmount),
                List.of(returned),
                List.of(taken),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()),
            CLOCK);
    assertThat(books.bills().get(0).lines()).isEmpty();
    assertThat(books.bills().get(0).fee()).isEqualByComparingTo("8.00");
    assertThat(books.saleReturns().get(0).lines().get(0).amount()).isEqualByComparingTo("10.00");
  }
}
