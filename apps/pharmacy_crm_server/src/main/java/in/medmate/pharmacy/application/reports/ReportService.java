package in.medmate.pharmacy.application.reports;

import in.medmate.pharmacy.application.reports.ReportLoad.Rows;
import in.medmate.pharmacy.application.reports.ReportWorksheets.View;
import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.reports.ReportMoney;
import in.medmate.pharmacy.domain.reports.ReportMoney.Meta;
import in.medmate.pharmacy.domain.reports.ReportMoney.Window;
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
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.persistence.stock.InventoryProductRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnLineRepository;
import in.medmate.pharmacy.persistence.stock.PurchaseReturnRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

  private final PharmacyRepository pharmacies;
  private final BillRepository bills;
  private final BillLineRepository billLines;
  private final SaleReturnRepository saleReturns;
  private final SaleReturnLineRepository saleReturnLines;
  private final PurchaseRepository purchases;
  private final PurchaseLineRepository purchaseLines;
  private final PurchaseReturnRepository purchaseReturns;
  private final PurchaseReturnLineRepository purchaseReturnLines;
  private final ExpenseRepository expenses;
  private final CreditRepaymentRepository repayments;
  private final DistributorRepository distributors;
  private final DistributorTransactionRepository transactions;
  private final InventoryProductRepository products;
  private final InventoryBatchRepository batches;
  private final OfferRepository offers;
  private final PatientUdhaarRepository udhaar;
  private final HospitalRepository hospitals;
  private final HospitalRepaymentRepository hospitalRepayments;
  private final AppClock clock;

  public ReportService(
      PharmacyRepository pharmacies,
      BillRepository bills,
      BillLineRepository billLines,
      SaleReturnRepository saleReturns,
      SaleReturnLineRepository saleReturnLines,
      PurchaseRepository purchases,
      PurchaseLineRepository purchaseLines,
      PurchaseReturnRepository purchaseReturns,
      PurchaseReturnLineRepository purchaseReturnLines,
      ExpenseRepository expenses,
      CreditRepaymentRepository repayments,
      DistributorRepository distributors,
      DistributorTransactionRepository transactions,
      InventoryProductRepository products,
      InventoryBatchRepository batches,
      OfferRepository offers,
      PatientUdhaarRepository udhaar,
      HospitalRepository hospitals,
      HospitalRepaymentRepository hospitalRepayments,
      AppClock clock) {
    this.pharmacies = pharmacies;
    this.bills = bills;
    this.billLines = billLines;
    this.saleReturns = saleReturns;
    this.saleReturnLines = saleReturnLines;
    this.purchases = purchases;
    this.purchaseLines = purchaseLines;
    this.purchaseReturns = purchaseReturns;
    this.purchaseReturnLines = purchaseReturnLines;
    this.expenses = expenses;
    this.repayments = repayments;
    this.distributors = distributors;
    this.transactions = transactions;
    this.products = products;
    this.batches = batches;
    this.offers = offers;
    this.udhaar = udhaar;
    this.hospitals = hospitals;
    this.hospitalRepayments = hospitalRepayments;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ReportSheet read(String id, String from, String to) {
    return sheet(id, from, to, ReportMoney.READ, ReportMoney.CANNOT_READ);
  }

  @Transactional(readOnly = true)
  public String export(String id, String from, String to) {
    return sheet(id, from, to, ReportMoney.EXPORT, ReportMoney.CANNOT_EXPORT).csv();
  }

  @Transactional(readOnly = true)
  public ReportHome home() {
    return load(CurrentPrincipal.require().requirePharmacyId());
  }

  @Transactional(readOnly = true)
  public ReportHome load(UUID pharmacyId) {
    if (pharmacies.findById(pharmacyId).isEmpty()) {
      throw ApiException.notFound(ReportMoney.PHARMACY_MISSING);
    }
    Rows loaded = rows(pharmacyId);
    return new ReportHome(
        ReportLoad.books(loaded, clock),
        DistributorDues.owed(loaded.distributors(), loaded.transactions()));
  }

  private ReportSheet sheet(String id, String from, String to, String key, String denied) {
    UUID pharmacyId = open(key, denied);
    if (pharmacies.findById(pharmacyId).isEmpty()) {
      throw ApiException.notFound(ReportMoney.PHARMACY_MISSING);
    }
    Meta meta = ReportMoney.meta(id);
    if (meta == null) {
      throw ApiException.notFound(ReportMoney.MISSING);
    }
    if (ReportMoney.expenses(id)) {
      open(ExpenseRules.READ, ExpenseRules.CANNOT_READ);
    }
    Window window = check(() -> ReportMoney.window(from, to, clock.today()));
    ReportBooks books = ReportLoad.books(rows(pharmacyId), clock);
    View view =
        ReportWorksheets.build(id, books, window.from(), window.to(), clock.today(), clock.zone());
    return new ReportSheet(
        true,
        ReportMoney.DISCLAIMER,
        meta.id(),
        meta.name(),
        meta.description(),
        window.from(),
        window.to(),
        meta.snapshot() ? "As of today" : ReportMoney.label(window.from(), window.to()),
        meta.snapshot(),
        view.columns(),
        view.rows(),
        view.totals(),
        view.note());
  }

  private Rows rows(UUID pharmacyId) {
    return new Rows(
        bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(pharmacyId),
        billLines.findByPharmacyId(pharmacyId),
        saleReturns.findByPharmacyId(pharmacyId),
        saleReturnLines.findByPharmacyId(pharmacyId),
        purchases.findByPharmacyId(pharmacyId),
        purchaseLines.findByPharmacyId(pharmacyId),
        purchaseReturns.findByPharmacyId(pharmacyId),
        purchaseReturnLines.findByPharmacyId(pharmacyId),
        expenses.findByPharmacyIdOrderBySpentOnDescSeqDesc(pharmacyId),
        repayments.findByPharmacyId(pharmacyId),
        distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId),
        transactions.findByPharmacyId(pharmacyId),
        products.findByPharmacyId(pharmacyId),
        batches.findByPharmacyId(pharmacyId),
        offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId),
        udhaar.findByPharmacyId(pharmacyId),
        hospitals.findByPharmacyIdOrderByNameAsc(pharmacyId),
        hospitalRepayments.findByPharmacyId(pharmacyId));
  }

  private UUID open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor.pharmacyId();
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (ReportMoney.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
