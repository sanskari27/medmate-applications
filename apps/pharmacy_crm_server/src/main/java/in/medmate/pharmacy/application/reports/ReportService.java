package in.medmate.pharmacy.application.reports;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.reports.ReportLoad.Rows;
import in.medmate.pharmacy.application.reports.ReportWorksheets.View;
import in.medmate.pharmacy.domain.billing.Bill;
import in.medmate.pharmacy.domain.billing.SaleReturn;
import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.reports.PharmacyCashOpening;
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
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

  private static final int CHUNK = 10_000;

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
  private final InventoryMovementRepository movements;
  private final PharmacyCashOpeningRepository cashOpenings;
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
      InventoryMovementRepository movements,
      PharmacyCashOpeningRepository cashOpenings,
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
    this.movements = movements;
    this.cashOpenings = cashOpenings;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ReportSheet read(String id, String from, String to) {
    return read(id, from, to, null, null, null, null);
  }

  @Transactional(readOnly = true)
  public ReportSheet read(
      String id,
      String from,
      String to,
      String channel,
      String tender,
      String productId,
      String party) {
    return sheet(
        id, from, to, channel, tender, productId, party, ReportMoney.READ, ReportMoney.CANNOT_READ);
  }

  @Transactional(readOnly = true)
  public String export(String id, String from, String to) {
    return export(id, from, to, null, null, null, null);
  }

  @Transactional(readOnly = true)
  public String export(
      String id,
      String from,
      String to,
      String channel,
      String tender,
      String productId,
      String party) {
    return sheet(
            id,
            from,
            to,
            channel,
            tender,
            productId,
            party,
            ReportMoney.EXPORT,
            ReportMoney.CANNOT_EXPORT)
        .csv();
  }

  @Transactional(readOnly = true)
  public ReportHome home() {
    LocalDate today = clock.today();
    YearMonth month = YearMonth.from(today);
    return home(month.minusMonths(11).atDay(1), month.atEndOfMonth());
  }

  @Transactional(readOnly = true)
  public ReportHome home(LocalDate from, LocalDate to) {
    return load(CurrentPrincipal.require().requirePharmacyId(), from, to);
  }

  @Transactional(readOnly = true)
  public ReportHome load(UUID pharmacyId) {
    LocalDate today = clock.today();
    YearMonth month = YearMonth.from(today);
    return load(pharmacyId, month.minusMonths(11).atDay(1), month.atEndOfMonth());
  }

  @Transactional(readOnly = true)
  public ReportHome load(UUID pharmacyId, LocalDate from, LocalDate to) {
    if (pharmacies.findById(pharmacyId).isEmpty()) {
      throw ApiException.notFound(ReportMoney.PHARMACY_MISSING);
    }
    LocalDate today = clock.today();
    LocalDate start = from;
    LocalDate monthStart = YearMonth.from(today).atDay(1);
    if (monthStart.isBefore(start)) {
      start = monthStart;
    }
    LocalDate end = to.isBefore(today) ? today : to;
    Rows loaded = rows(pharmacyId, start, end, false, true);
    return new ReportHome(
        ReportLoad.books(loaded, clock),
        DistributorDues.owed(loaded.distributors(), loaded.transactions()));
  }

  /** Only the shelf, for callers that need no sales. */
  @Transactional(readOnly = true)
  public ReportBooks shelf(UUID pharmacyId) {
    return ReportLoad.books(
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
            List.of(),
            products.findByPharmacyId(pharmacyId),
            batches.findByPharmacyId(pharmacyId),
            List.of(),
            List.of(),
            List.of(),
            List.of()),
        clock);
  }

  private ReportSheet sheet(
      String id,
      String from,
      String to,
      String channel,
      String tender,
      String productId,
      String party,
      String key,
      String denied) {
    UUID pharmacyId = open(key, denied);
    java.util.Optional<Pharmacy> pharmacy = pharmacies.findById(pharmacyId);
    if (pharmacy.isEmpty()) {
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
    boolean fullSales = meta.snapshot() || "party-ledger".equals(id);
    ReportBooks books =
        ReportSlice.keep(
            ReportLoad.books(rows(pharmacyId, window.from(), window.to(), fullSales, false), clock),
            channel,
            tender,
            productId,
            party);
    View view =
        ReportWorksheets.build(id, books, window.from(), window.to(), clock.today(), clock.zone());
    Pharmacy firm = pharmacy.get();
    String address = join(firm.getAddress(), firm.getCity(), firm.getState(), firm.getPincode());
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
        view.note(),
        new ReportSheet.Firm(
            firm.getName(), firm.getGstin(), firm.getPan(), address, firm.getDrugLicenceNo()),
        clock.instant(),
        view.kpis());
  }

  private static String join(String... parts) {
    StringBuilder out = new StringBuilder();
    for (String part : parts) {
      if (part == null || part.isBlank()) {
        continue;
      }
      if (out.length() > 0) {
        out.append(", ");
      }
      out.append(part.trim());
    }
    return out.toString();
  }

  /**
   * With {@code dues}, the bills sold on credit before the window come too, without their lines.
   *
   * <p>shortcut: settled credit bills are read as well, store what is still owed on each bill when
   * a shop has years of them
   */
  private Rows rows(
      UUID pharmacyId, LocalDate from, LocalDate to, boolean fullSales, boolean dues) {
    Instant start = from.atStartOfDay(clock.zone()).toInstant();
    Instant end = to.plusDays(1).atStartOfDay(clock.zone()).toInstant();
    Optional<PharmacyCashOpening> counted =
        cashOpenings.findById(new PharmacyCashOpening.Key(pharmacyId, from));
    List<Bill> saleRows =
        new ArrayList<>(
            fullSales
                ? bills.findByPharmacyIdOrderBySoldAtDescNumberDesc(pharmacyId)
                : bills.findByPharmacyIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(
                    pharmacyId, start, end));
    List<SaleReturn> returned =
        new ArrayList<>(
            fullSales
                ? saleReturns.findByPharmacyId(pharmacyId)
                : saleReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
                    pharmacyId, start, end));
    if (!fullSales) {
      Set<UUID> have = new LinkedHashSet<>();
      for (Bill sale : saleRows) {
        have.add(sale.getId());
      }
      Set<UUID> missing = new LinkedHashSet<>();
      for (SaleReturn row : returned) {
        if (!have.contains(row.getBillId())) {
          missing.add(row.getBillId());
        }
      }
      if (!missing.isEmpty()) {
        saleRows.addAll(bills.findByPharmacyIdAndIdIn(pharmacyId, missing));
      }
    }
    List<UUID> billIds = saleRows.stream().map(Bill::getId).toList();
    List<UUID> returnIds = returned.stream().map(SaleReturn::getId).toList();
    if (dues) {
      Set<UUID> seen = new HashSet<>(billIds);
      bills.onCredit(pharmacyId).stream()
          .filter(bill -> !seen.contains(bill.getId()))
          .forEach(saleRows::add);
      saleRows.sort(Comparator.comparing(Bill::getSoldAt, Comparator.reverseOrder()));
      Set<UUID> returnsSeen = new HashSet<>(returnIds);
      saleReturns.onCredit(pharmacyId).stream()
          .filter(row -> !returnsSeen.contains(row.getId()))
          .forEach(returned::add);
    }
    List<in.medmate.pharmacy.domain.stock.Purchase> bought =
        new ArrayList<>(
            fullSales
                ? purchases.findByPharmacyId(pharmacyId)
                : purchases.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
                    pharmacyId, start, end));
    List<in.medmate.pharmacy.domain.stock.PurchaseReturn> purchaseReturned =
        fullSales
            ? purchaseReturns.findByPharmacyId(pharmacyId)
            : purchaseReturns.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
                pharmacyId, start, end);
    if (!fullSales) {
      Set<String> have = new LinkedHashSet<>();
      for (in.medmate.pharmacy.domain.stock.Purchase purchase : bought) {
        have.add(purchase.getCode());
      }
      Set<String> missing = new LinkedHashSet<>();
      for (in.medmate.pharmacy.domain.stock.PurchaseReturn row : purchaseReturned) {
        if (!have.contains(row.getPurchaseCode())) {
          missing.add(row.getPurchaseCode());
        }
      }
      if (!missing.isEmpty()) {
        bought.addAll(purchases.findByPharmacyIdAndCodeIn(pharmacyId, missing));
      }
    }
    List<UUID> purchaseIds =
        bought.stream().map(in.medmate.pharmacy.domain.stock.Purchase::getId).toList();
    List<UUID> purchaseReturnIds =
        purchaseReturned.stream()
            .map(in.medmate.pharmacy.domain.stock.PurchaseReturn::getId)
            .toList();
    return new Rows(
        saleRows,
        chunks(billIds, ids -> billLines.findByPharmacyIdAndBillIdIn(pharmacyId, ids)),
        returned,
        chunks(returnIds, ids -> saleReturnLines.findByPharmacyIdAndReturnIdIn(pharmacyId, ids)),
        bought,
        chunks(purchaseIds, purchaseLines::findByPurchaseIdIn),
        purchaseReturned,
        chunks(purchaseReturnIds, purchaseReturnLines::findByReturnIdIn),
        fullSales
            ? expenses.findByPharmacyIdAndVoidedAtIsNullOrderBySpentOnDescSeqDesc(pharmacyId)
            : expenses
                .findByPharmacyIdAndVoidedAtIsNullAndSpentOnGreaterThanEqualAndSpentOnLessThanEqual(
                    pharmacyId, from, to),
        repayments.findByPharmacyId(pharmacyId),
        distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId),
        transactions.findByPharmacyId(pharmacyId),
        products.findByPharmacyId(pharmacyId),
        batches.findByPharmacyId(pharmacyId),
        offers.findByPharmacyIdOrderByCreatedAtDescCodeDesc(pharmacyId),
        udhaar.findByPharmacyId(pharmacyId),
        hospitals.findByPharmacyIdOrderByNameAsc(pharmacyId),
        hospitalRepayments.findByPharmacyId(pharmacyId),
        fullSales
            ? movements.findByPharmacyId(pharmacyId)
            : movements.findByPharmacyIdAndRecordedAtGreaterThanEqualAndRecordedAtLessThan(
                pharmacyId, start, end),
        counted.map(PharmacyCashOpening::getAmount).orElse(ReportMoney.ZERO),
        counted.isPresent());
  }

  /** Postgres refuses a statement with more than 65,535 values. */
  private static <T> List<T> chunks(List<UUID> ids, Function<List<UUID>, List<T>> load) {
    List<T> rows = new ArrayList<>();
    for (int from = 0; from < ids.size(); from += CHUNK) {
      rows.addAll(load.apply(ids.subList(from, Math.min(ids.size(), from + CHUNK))));
    }
    return rows;
  }

  private UUID open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor.pharmacyId();
  }

  /** The cash book of a day starts from the cash counted that morning. A new count replaces it. */
  @Transactional
  public void countCash(JsonNode body) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), ExpenseRules.CREATE)) {
      throw ApiException.forbidden(PharmacyCashOpening.CANNOT);
    }
    cashOpenings.save(
        PharmacyCashOpening.counted(
            actor.pharmacyId(),
            check(() -> PharmacyCashOpening.day(body, clock.today())),
            check(() -> PharmacyCashOpening.amount(body)),
            actor.accountId(),
            clock.instant()));
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (ReportMoney.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
