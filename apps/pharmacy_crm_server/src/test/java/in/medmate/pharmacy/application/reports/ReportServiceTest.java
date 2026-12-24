package in.medmate.pharmacy.application.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.persistence.billing.BillLineRepository;
import in.medmate.pharmacy.persistence.billing.BillRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnLineRepository;
import in.medmate.pharmacy.persistence.billing.SaleReturnRepository;
import in.medmate.pharmacy.persistence.crm.CreditRepaymentRepository;
import in.medmate.pharmacy.persistence.crm.PatientUdhaarRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorTransactionRepository;
import in.medmate.pharmacy.persistence.expenses.ExpenseRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepaymentRepository;
import in.medmate.pharmacy.persistence.hospital.HospitalRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.persistence.offers.OfferRepository;
import in.medmate.pharmacy.persistence.reports.PharmacyCashOpeningRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryMovementRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReportServiceTest {

  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final BillRepository bills = mock(BillRepository.class);
  private final BillLineRepository billLines = mock(BillLineRepository.class);
  private final SaleReturnRepository saleReturns = mock(SaleReturnRepository.class);
  private final SaleReturnLineRepository saleReturnLines = mock(SaleReturnLineRepository.class);
  private final PurchaseRepository purchases = mock(PurchaseRepository.class);
  private final PurchaseLineRepository purchaseLines = mock(PurchaseLineRepository.class);
  private final PurchaseReturnRepository purchaseReturns = mock(PurchaseReturnRepository.class);
  private final PurchaseReturnLineRepository purchaseReturnLines =
      mock(PurchaseReturnLineRepository.class);
  private final ExpenseRepository expenses = mock(ExpenseRepository.class);
  private final CreditRepaymentRepository repayments = mock(CreditRepaymentRepository.class);
  private final DistributorRepository distributors = mock(DistributorRepository.class);
  private final DistributorTransactionRepository transactions =
      mock(DistributorTransactionRepository.class);
  private final InventoryProductRepository products = mock(InventoryProductRepository.class);
  private final InventoryBatchRepository batches = mock(InventoryBatchRepository.class);
  private final OfferRepository offers = mock(OfferRepository.class);
  private final PatientUdhaarRepository udhaar = mock(PatientUdhaarRepository.class);
  private final HospitalRepository hospitals = mock(HospitalRepository.class);
  private final HospitalRepaymentRepository hospitalRepayments =
      mock(HospitalRepaymentRepository.class);
  private final InventoryMovementRepository movements = mock(InventoryMovementRepository.class);
  private final PharmacyCashOpeningRepository cashOpenings =
      mock(PharmacyCashOpeningRepository.class);
  private final AppClock clock =
      new AppClock(Clock.fixed(Instant.parse("2026-11-13T08:00:00Z"), ZoneId.of("Asia/Kolkata")));
  private final ReportService service =
      new ReportService(
          pharmacies,
          bills,
          billLines,
          saleReturns,
          saleReturnLines,
          purchases,
          purchaseLines,
          purchaseReturns,
          purchaseReturnLines,
          expenses,
          repayments,
          distributors,
          transactions,
          products,
          batches,
          offers,
          udhaar,
          hospitals,
          hospitalRepayments,
          movements,
          cashOpenings,
          clock);
  private final UUID pharmacyId = UUID.randomUUID();

  @BeforeEach
  void emptyBooks() {
    when(pharmacies.findById(any())).thenReturn(Optional.of(mock(Pharmacy.class)));
    when(bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(any())).thenReturn(List.of());
    when(bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(any(), any(), any()))
        .thenReturn(List.of());
    when(bills.findTop6ByPharmacyIdOrderBySoldAtDescNumberDesc(any())).thenReturn(List.of());
    when(bills.findByPharmacyIdAndIdIn(any(), any())).thenReturn(List.of());
    when(purchases.findByPharmacyIdAndCodeIn(any(), any())).thenReturn(List.of());
    when(billLines.findByPharmacyId(any())).thenReturn(List.of());
    when(billLines.findByPharmacyIdAndBillIdIn(any(), any())).thenReturn(List.of());
    when(saleReturns.findByPharmacyId(any())).thenReturn(List.of());
    when(saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(saleReturnLines.findByPharmacyId(any())).thenReturn(List.of());
    when(saleReturnLines.findByPharmacyIdAndReturnIdIn(any(), any())).thenReturn(List.of());
    when(purchases.findByPharmacyId(any())).thenReturn(List.of());
    when(purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(purchaseLines.findByPharmacyId(any())).thenReturn(List.of());
    when(purchaseLines.findByPurchaseIdIn(any())).thenReturn(List.of());
    when(purchaseReturns.findByPharmacyId(any())).thenReturn(List.of());
    when(purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(purchaseReturnLines.findByPharmacyId(any())).thenReturn(List.of());
    when(purchaseReturnLines.findByReturnIdIn(any())).thenReturn(List.of());
    when(expenses.findByPharmacyIdAndVoidedAtIsNullOrderBySpentOnDescSeqDesc(any()))
        .thenReturn(List.of());
    when(expenses
            .findByPharmacyIdAndVoidedAtIsNullAndSpentOnGreaterThanEqualAndSpentOnLessThanEqual(
                any(), any(), any()))
        .thenReturn(List.of());
    when(repayments.findByPharmacyId(any())).thenReturn(List.of());
    when(distributors.findByPharmacyIdOrderByCodeNumberAsc(any())).thenReturn(List.of());
    when(transactions.findByPharmacyId(any())).thenReturn(List.of());
    when(products.findByPharmacyId(any())).thenReturn(List.of());
    when(batches.findByPharmacyId(any())).thenReturn(List.of());
    when(offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(any())).thenReturn(List.of());
    when(udhaar.findByPharmacyId(any())).thenReturn(List.of());
    when(hospitals.findByPharmacyIdOrderByNameAsc(any())).thenReturn(List.of());
    when(hospitalRepayments.findByPharmacyId(any())).thenReturn(List.of());
    when(movements.findByPharmacyId(any())).thenReturn(List.of());
    when(movements.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(cashOpenings.findById(any())).thenReturn(Optional.empty());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void ownerReadsAndExportsWithoutAKey() {
    owner();
    ReportSheet sheet = service.read("sales-summary", null, null);
    assertThat(sheet.worksheet()).isTrue();
    assertThat(sheet.disclaimer()).isEqualTo(ReportMoney.DISCLAIMER);
    assertThat(sheet.from()).hasToString("2026-11-01");
    assertThat(sheet.to()).hasToString("2026-11-30");
    assertThat(sheet.label()).isEqualTo("01 Nov 2026 – 30 Nov 2026");
    assertThat(sheet.asOfToday()).isFalse();
    assertThat(sheet.note()).isEqualTo("0 bills · 0 units");
    ReportSheet today = service.read("party-outstanding", "2026-01-01", "2026-01-01");
    assertThat(today.asOfToday()).isTrue();
    assertThat(today.label()).isEqualTo("As of today");
    assertThat(today.from()).hasToString("2026-01-01");
    String csv = service.export("gstr1", "2026-11-13", "2026-11-13");
    assertThat(csv)
        .contains("GSTIN,")
        .contains("HSN,GST slab,Qty,Taxable,CGST,SGST,IGST,Total tax,Total\n");
    assertThat(csv).contains("These figures are a management worksheet, not a filed return.");
    assertThat(sheet.firm()).isNotNull();
    Pharmacy named = mock(Pharmacy.class);
    when(named.getName()).thenReturn("Care");
    when(named.getGstin()).thenReturn("29ABCDE1234F1Z5");
    when(named.getPan()).thenReturn("ABCDE1234F");
    when(named.getAddress()).thenReturn("MG Road");
    when(named.getCity()).thenReturn(" ");
    when(named.getState()).thenReturn("KA");
    when(named.getPincode()).thenReturn(null);
    when(named.getDrugLicenceNo()).thenReturn("DL-1");
    when(pharmacies.findById(any())).thenReturn(Optional.of(named));
    assertThat(service.read("gstr1", null, null).firm().address()).isEqualTo("MG Road, KA");
    assertThat(sheet.kpis()).isNotNull();
  }

  @Test
  void staffNeedsTheReportKeyAndExpensesNeedASecondKey() {
    staff(List.of("reports:read"));
    assertThat(service.read("gstr1", null, null).id()).isEqualTo("gstr1");
    assertThatThrownBy(() -> service.export("gstr1", null, null))
        .isInstanceOf(ApiException.class)
        .extracting(exception -> ((ApiException) exception).getStatus())
        .isEqualTo(HttpStatus.FORBIDDEN);
    assertThatThrownBy(() -> service.read("expense-category", null, null))
        .hasMessage(ExpenseRules.CANNOT_READ);
    staff(List.of("reports:read", "expenses:read"));
    assertThat(service.read("expense-category", null, null).id()).isEqualTo("expense-category");
    assertThat(service.read("expense-transaction", null, null).id())
        .isEqualTo("expense-transaction");
    owner();
    assertThat(service.read("party-ledger", null, null).id()).isEqualTo("party-ledger");
    staff(List.of("reports:export", "expenses:read"));
    assertThat(service.export("expense-transaction", null, null)).contains("Expense no");
    staff(List.of());
    assertThatThrownBy(() -> service.read("gstr1", null, null)).hasMessage(ReportMoney.CANNOT_READ);
  }

  @Test
  void homeLoadsWithoutTheReportKey() {
    new DistributorDues();
    staff(List.of());
    ReportHome home = service.home();
    assertThat(home.distributorRupees()).isZero();
    assertThat(home.books().bills()).isEmpty();
    in.medmate.pharmacy.domain.billing.Bill recent =
        mock(in.medmate.pharmacy.domain.billing.Bill.class);
    UUID recentId = UUID.randomUUID();
    when(recent.getId()).thenReturn(recentId);
    when(recent.getNumber()).thenReturn("INV-OLD");
    when(recent.getPatientName()).thenReturn("Ada");
    when(recent.getPatientPhone()).thenReturn("9999999999");
    when(recent.getChannel()).thenReturn("counter");
    when(recent.getTender()).thenReturn("cash");
    when(recent.getSoldAt()).thenReturn(Instant.parse("2020-01-01T00:00:00Z"));
    when(recent.getPayable()).thenReturn(java.math.BigDecimal.ONE);
    when(recent.getPaid()).thenReturn(java.math.BigDecimal.ONE);
    when(bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(any())).thenReturn(List.of(recent));
    assertThat(service.home().books().bills()).isEmpty();
    when(bills.onCredit(any())).thenReturn(List.of(recent));
    assertThat(service.home().books().bills()).hasSize(1);
    when(bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(any(), any(), any()))
        .thenReturn(List.of(recent));
    in.medmate.pharmacy.domain.stock.Purchase bought =
        mock(in.medmate.pharmacy.domain.stock.Purchase.class);
    when(bought.getId()).thenReturn(UUID.randomUUID());
    when(bought.getCode()).thenReturn("PUR-1");
    when(bought.getDistributorCode()).thenReturn("DST-001");
    when(bought.getInvoiceNo()).thenReturn("INV");
    when(bought.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(bought.getLedgerAmount()).thenReturn(1);
    when(purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(bought));
    in.medmate.pharmacy.domain.billing.SaleReturn returned =
        mock(in.medmate.pharmacy.domain.billing.SaleReturn.class);
    when(returned.getId()).thenReturn(UUID.randomUUID());
    when(returned.getBillId()).thenReturn(recentId);
    when(returned.getCode()).thenReturn("RET-OLD");
    when(returned.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(returned.getAmount()).thenReturn(java.math.BigDecimal.ONE);
    when(returned.getRefunded()).thenReturn(java.math.BigDecimal.ONE);
    when(saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(returned));
    when(saleReturns.onCredit(any())).thenReturn(List.of(returned));
    in.medmate.pharmacy.domain.stock.PurchaseReturn purchaseReturn =
        mock(in.medmate.pharmacy.domain.stock.PurchaseReturn.class);
    when(purchaseReturn.getId()).thenReturn(UUID.randomUUID());
    when(purchaseReturn.getCode()).thenReturn("PRET-1");
    when(purchaseReturn.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(purchaseReturn.getPurchaseCode()).thenReturn("PUR-1");
    when(purchaseReturn.getLedgerAmount()).thenReturn(1);
    when(purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(purchaseReturn));
    assertThat(service.home().books().bills()).hasSize(1);
    when(pharmacies.findById(any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.home()).hasMessage(ReportMoney.PHARMACY_MISSING);
    when(pharmacies.findById(any())).thenReturn(Optional.of(mock(Pharmacy.class)));
    when(bills.onCredit(any())).thenReturn(List.of());
    when(bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(any())).thenReturn(List.of());
    when(bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(any(), any(), any()))
        .thenReturn(List.of());
    when(purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    when(purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    assertThat(service.load(pharmacyId).books().bills()).isEmpty();
    assertThat(
            service
                .home(java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 1, 31))
                .books()
                .bills())
        .isEmpty();
    in.medmate.pharmacy.domain.billing.SaleReturn orphan =
        mock(in.medmate.pharmacy.domain.billing.SaleReturn.class);
    UUID orphanBillId = UUID.randomUUID();
    when(orphan.getId()).thenReturn(UUID.randomUUID());
    when(orphan.getBillId()).thenReturn(orphanBillId);
    when(orphan.getCode()).thenReturn("RET-MISS");
    when(orphan.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(orphan.getAmount()).thenReturn(java.math.BigDecimal.ONE);
    when(orphan.getRefunded()).thenReturn(java.math.BigDecimal.ONE);
    when(saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(orphan));
    when(bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(any(), any(), any()))
        .thenReturn(List.of());
    in.medmate.pharmacy.domain.billing.Bill original =
        mock(in.medmate.pharmacy.domain.billing.Bill.class);
    when(original.getId()).thenReturn(orphanBillId);
    when(original.getNumber()).thenReturn("INV-OLD");
    when(original.getPatientName()).thenReturn("Ada");
    when(original.getPatientPhone()).thenReturn("9999999999");
    when(original.getChannel()).thenReturn("counter");
    when(original.getTender()).thenReturn("cash");
    when(original.getSoldAt()).thenReturn(Instant.parse("2026-10-01T00:00:00Z"));
    when(original.getPayable()).thenReturn(java.math.BigDecimal.ONE);
    when(original.getPaid()).thenReturn(java.math.BigDecimal.ONE);
    when(bills.findByPharmacyIdAndIdIn(any(), any())).thenReturn(List.of(original));
    in.medmate.pharmacy.domain.stock.PurchaseReturn missingGrn =
        mock(in.medmate.pharmacy.domain.stock.PurchaseReturn.class);
    when(missingGrn.getId()).thenReturn(UUID.randomUUID());
    when(missingGrn.getCode()).thenReturn("PRET-MISS");
    when(missingGrn.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(missingGrn.getPurchaseCode()).thenReturn("PUR-OLD");
    when(missingGrn.getLedgerAmount()).thenReturn(1);
    when(purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(missingGrn));
    when(purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of());
    in.medmate.pharmacy.domain.stock.Purchase oldBuy =
        mock(in.medmate.pharmacy.domain.stock.Purchase.class);
    when(oldBuy.getId()).thenReturn(UUID.randomUUID());
    when(oldBuy.getCode()).thenReturn("PUR-OLD");
    when(oldBuy.getDistributorCode()).thenReturn("DST-001");
    when(oldBuy.getInvoiceNo()).thenReturn("INV");
    when(oldBuy.getRecordedAt()).thenReturn(Instant.parse("2026-10-01T00:00:00Z"));
    when(oldBuy.getLedgerAmount()).thenReturn(1);
    when(purchases.findByPharmacyIdAndCodeIn(any(), any())).thenReturn(List.of(oldBuy));
    in.medmate.pharmacy.domain.reports.PharmacyCashOpening opening =
        mock(in.medmate.pharmacy.domain.reports.PharmacyCashOpening.class);
    when(opening.getAmount()).thenReturn(new java.math.BigDecimal("75.00"));
    when(cashOpenings.findById(any())).thenReturn(Optional.of(opening));
    owner();
    assertThat(service.read("cash-book", "2026-11-01", "2026-11-30").note())
        .contains("Opening cash is the stored");
    in.medmate.pharmacy.domain.billing.Bill periodBill =
        mock(in.medmate.pharmacy.domain.billing.Bill.class);
    UUID periodBillId = UUID.randomUUID();
    when(periodBill.getId()).thenReturn(periodBillId);
    when(periodBill.getNumber()).thenReturn("INV-P");
    when(periodBill.getPatientName()).thenReturn("Ada");
    when(periodBill.getPatientPhone()).thenReturn("9999999999");
    when(periodBill.getChannel()).thenReturn("counter");
    when(periodBill.getTender()).thenReturn("cash");
    when(periodBill.getSoldAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(periodBill.getPayable()).thenReturn(java.math.BigDecimal.ONE);
    when(periodBill.getPaid()).thenReturn(java.math.BigDecimal.ONE);
    when(bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(any(), any(), any()))
        .thenReturn(List.of(periodBill));
    in.medmate.pharmacy.domain.billing.SaleReturn periodReturn =
        mock(in.medmate.pharmacy.domain.billing.SaleReturn.class);
    when(periodReturn.getId()).thenReturn(UUID.randomUUID());
    when(periodReturn.getBillId()).thenReturn(periodBillId);
    when(periodReturn.getCode()).thenReturn("RET-P");
    when(periodReturn.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(periodReturn.getAmount()).thenReturn(java.math.BigDecimal.ONE);
    when(periodReturn.getRefunded()).thenReturn(java.math.BigDecimal.ONE);
    when(saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(periodReturn));
    in.medmate.pharmacy.domain.stock.Purchase periodBuy =
        mock(in.medmate.pharmacy.domain.stock.Purchase.class);
    when(periodBuy.getId()).thenReturn(UUID.randomUUID());
    when(periodBuy.getCode()).thenReturn("PUR-P");
    when(periodBuy.getDistributorCode()).thenReturn("DST-001");
    when(periodBuy.getInvoiceNo()).thenReturn("INV");
    when(periodBuy.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(periodBuy.getLedgerAmount()).thenReturn(1);
    when(purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(periodBuy));
    in.medmate.pharmacy.domain.stock.PurchaseReturn periodPret =
        mock(in.medmate.pharmacy.domain.stock.PurchaseReturn.class);
    when(periodPret.getId()).thenReturn(UUID.randomUUID());
    when(periodPret.getCode()).thenReturn("PRET-P");
    when(periodPret.getRecordedAt()).thenReturn(Instant.parse("2026-11-13T00:00:00Z"));
    when(periodPret.getPurchaseCode()).thenReturn("PUR-P");
    when(periodPret.getLedgerAmount()).thenReturn(1);
    when(purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
            any(), any(), any()))
        .thenReturn(List.of(periodPret));
    assertThat(service.read("gstr1", "2026-11-01", "2026-11-30").id()).isEqualTo("gstr1");
  }

  @Test
  void unknownIdMissingPharmacyAndBadRange() {
    owner();
    assertThatThrownBy(() -> service.read("balance-sheet", null, null))
        .hasMessage(ReportMoney.MISSING);
    when(pharmacies.findById(any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.read("gstr1", null, null))
        .hasMessage(ReportMoney.PHARMACY_MISSING);
    when(pharmacies.findById(any())).thenReturn(Optional.of(mock(Pharmacy.class)));
    assertThatThrownBy(() -> service.read("gstr1", "2026-11-30", "2026-11-01"))
        .hasMessage(ReportMoney.RANGE);
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.read("gstr1", null, null)).isInstanceOf(ApiException.class);
  }

  private void owner() {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            false,
            false,
            "approved",
            List.of(),
            List.of()));
  }

  private void staff(List<String> keys) {
    CurrentPrincipal.set(
        new Principal(
            UUID.randomUUID(),
            AccountKind.PHARMACY_STAFF,
            pharmacyId,
            false,
            false,
            "approved",
            keys,
            List.of()));
  }
}
