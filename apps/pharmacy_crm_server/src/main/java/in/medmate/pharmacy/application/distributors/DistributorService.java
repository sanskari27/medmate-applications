package in.medmate.pharmacy.application.distributors;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Line;
import in.medmate.pharmacy.domain.distributors.DistributorRules.PageQuery;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Payment;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.distributors.DistributorRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorTransactionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DistributorService {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final DistributorRepository distributors;
  private final DistributorTransactionRepository transactions;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;

  public DistributorService(
      DistributorRepository distributors,
      DistributorTransactionRepository transactions,
      PharmacyRepository pharmacies,
      AppClock clock) {
    this.distributors = distributors;
    this.transactions = transactions;
    this.pharmacies = pharmacies;
    this.clock = clock;
  }

  public record LineView(
      String id,
      String type,
      int amountRupees,
      String reference,
      String note,
      String mode,
      Instant recordedAt,
      int runningBalanceRupees) {}

  public record DistributorCard(
      String id,
      String name,
      String contactPerson,
      String phone,
      String email,
      String gstin,
      String drugLicenceNumber,
      String address,
      String city,
      String state,
      String paymentTerms,
      int openingBalanceRupees,
      int outstandingRupees,
      boolean active,
      boolean showInPurchases) {}

  public record DistributorView(
      String id,
      String name,
      String contactPerson,
      String phone,
      String email,
      String gstin,
      String drugLicenceNumber,
      String address,
      String city,
      String state,
      String paymentTerms,
      int openingBalanceRupees,
      int outstandingRupees,
      boolean active,
      boolean showInPurchases,
      List<LineView> transactions) {

    public DistributorView(DistributorCard card, List<LineView> transactions) {
      this(
          card.id(),
          card.name(),
          card.contactPerson(),
          card.phone(),
          card.email(),
          card.gstin(),
          card.drugLicenceNumber(),
          card.address(),
          card.city(),
          card.state(),
          card.paymentTerms(),
          card.openingBalanceRupees(),
          card.outstandingRupees(),
          card.active(),
          card.showInPurchases(),
          transactions);
    }
  }

  public record DistributorBody(DistributorView distributor) {}

  public record DistributorList(List<DistributorCard> distributors) {}

  public record Statement(
      List<LineView> payments,
      int page,
      int size,
      int total,
      int openingBalanceRupees,
      int purchaseTotalRupees,
      int paymentTotalRupees,
      int returnTotalRupees) {}

  @Transactional(readOnly = true)
  public DistributorList list() {
    Principal actor = open(DistributorRules.READ, DistributorRules.CANNOT_READ);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, false);
    Map<UUID, List<DistributorTransaction>> grouped = new HashMap<>();
    for (DistributorTransaction row : transactions.findByPharmacyId(pharmacyId)) {
      grouped.computeIfAbsent(row.getDistributorId(), id -> new ArrayList<>()).add(row);
    }
    List<DistributorCard> cards = new ArrayList<>();
    for (Distributor row : distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId)) {
      cards.add(card(row, grouped.getOrDefault(row.getId(), List.of())));
    }
    return new DistributorList(cards);
  }

  @Transactional(readOnly = true)
  public String export(String q) {
    String needle = q == null ? "" : q.trim().toLowerCase();
    List<DistributorRules.DistributorCsvRow> rows = new ArrayList<>();
    for (DistributorCard card : list().distributors()) {
      if (!needle.isEmpty() && !distributorHit(card, needle)) {
        continue;
      }
      rows.add(
          new DistributorRules.DistributorCsvRow(
              card.name(),
              card.contactPerson(),
              card.phone(),
              card.gstin(),
              card.drugLicenceNumber(),
              card.paymentTerms(),
              card.outstandingRupees(),
              card.active()));
    }
    return DistributorRules.csv(rows);
  }

  private static boolean distributorHit(DistributorCard card, String needle) {
    return contains(card.name(), needle)
        || contains(card.gstin(), needle)
        || contains(card.phone(), needle)
        || contains(card.contactPerson(), needle)
        || contains(card.city(), needle)
        || contains(card.email(), needle);
  }

  private static boolean contains(String value, String needle) {
    return value != null && value.toLowerCase().contains(needle);
  }

  @Transactional(readOnly = true)
  public DistributorBody get(String code) {
    Principal actor = open(DistributorRules.READ, DistributorRules.CANNOT_READ);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, false);
    Distributor row = find(pharmacyId, code);
    return new DistributorBody(view(row, ledger(row.getId())));
  }

  @Transactional
  public DistributorBody create(JsonNode body) {
    Principal actor = open(DistributorRules.CREATE, DistributorRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Draft draft = check(() -> DistributorRules.create(fields(body)));
    int number = check(() -> DistributorRules.nextNumber(distributors.codeNumbers(pharmacyId)));
    Distributor saved = distributors.saveAndFlush(Distributor.create(pharmacyId, number, draft));
    return new DistributorBody(view(saved, List.of()));
  }

  @Transactional
  public DistributorBody update(String code, JsonNode body) {
    Principal actor = CurrentPrincipal.require();
    UUID pharmacyId = actor.pharmacyId();
    if (!AccessPolicy.pharmacy(actor, pharmacyId, DistributorRules.UPDATE)
        && !AccessPolicy.pharmacy(actor, pharmacyId, DistributorRules.DELETE)) {
      throw ApiException.forbidden(DistributorRules.CANNOT_UPDATE);
    }
    pharmacy(pharmacyId, true);
    Distributor row = find(pharmacyId, code);
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(DistributorRules.NOT_OBJECT);
    }
    Draft current = row.draft();
    Draft next = check(() -> DistributorRules.update(fields(body), current));
    boolean hasLine = transactions.existsByDistributorId(row.getId());
    check(() -> DistributorRules.keepOpening(next, current.openingBalanceRupees(), hasLine));
    row.apply(next);
    distributors.saveAndFlush(row);
    return new DistributorBody(view(row, ledger(row.getId())));
  }

  @Transactional(readOnly = true)
  public Statement payments(String code, String page, String size, String from, String to) {
    Principal actor = open(DistributorRules.READ, DistributorRules.CANNOT_READ);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, false);
    Distributor row = find(pharmacyId, code);
    PageQuery query = check(() -> DistributorRules.page(page, size, from, to));
    List<DistributorTransaction> rows = ledger(row.getId());
    List<Integer> balances =
        DistributorRules.running(row.draft().openingBalanceRupees(), lines(rows));
    List<Integer> visible = new ArrayList<>();
    List<Line> window = new ArrayList<>();
    for (int index = 0; index < rows.size(); index++) {
      DistributorTransaction entry = rows.get(index);
      if (!DistributorRules.inWindow(clock.date(entry.getRecordedAt()), query.from(), query.to())) {
        continue;
      }
      visible.add(index);
      window.add(new Line(entry.getType(), entry.getAmountRupees()));
    }
    List<LineView> pageRows = new ArrayList<>();
    for (int index : DistributorRules.slice(visible, query.page(), query.size())) {
      pageRows.add(line(rows.get(index), balances.get(index)));
    }
    return new Statement(
        pageRows,
        query.page(),
        query.size(),
        visible.size(),
        row.draft().openingBalanceRupees(),
        DistributorRules.total(window, DistributorRules.PURCHASE),
        DistributorRules.total(window, DistributorRules.PAYMENT)
            - DistributorRules.total(window, DistributorRules.REVERSAL),
        DistributorRules.total(window, DistributorRules.RETURN));
  }

  @Transactional
  public DistributorBody pay(String code, String idempotencyKey, JsonNode body) {
    Principal actor = open(DistributorRules.PAY, DistributorRules.CANNOT_PAY);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Distributor row = find(pharmacyId, code);
    String key = check(() -> DistributorRules.idempotency(idempotencyKey));
    Optional<DistributorTransaction> existing =
        transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
    if (existing.isPresent()) {
      return replay(row, existing.get());
    }
    List<DistributorTransaction> ledger = ledger(row.getId());
    int outstanding =
        DistributorRules.outstanding(row.draft().openingBalanceRupees(), lines(ledger));
    Payment payment = check(() -> DistributorRules.payment(fields(body), key, outstanding));
    int number = check(() -> DistributorRules.nextNumber(transactions.codeNumbers(pharmacyId)));
    DistributorTransaction saved =
        DistributorTransaction.create(
            pharmacyId,
            row.getId(),
            number,
            DistributorRules.PAYMENT,
            payment.amountRupees(),
            null,
            payment.note(),
            payment.mode(),
            payment.idempotencyKey(),
            actor.accountId(),
            clock.instant());
    try {
      transactions.saveAndFlush(saved);
    } catch (DataIntegrityViolationException exception) {
      Optional<DistributorTransaction> raced =
          transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
      if (raced.isEmpty()) {
        throw exception;
      }
      return replay(row, raced.get());
    }
    List<DistributorTransaction> withPayment = new ArrayList<>(ledger);
    withPayment.add(saved);
    return new DistributorBody(view(row, withPayment));
  }

  /**
   * The ledger is never edited. The opposite entry keeps the payment and its correction visible.
   */
  @Transactional
  public DistributorBody reverse(String code, String payment, JsonNode body) {
    Principal actor = open(DistributorRules.PAY, DistributorRules.CANNOT_PAY);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    Distributor row = find(pharmacyId, code);
    DistributorTransaction paid =
        transactions
            .findByDistributorIdAndCodeAndType(row.getId(), payment, DistributorRules.PAYMENT)
            .orElseThrow(() -> ApiException.notFound(DistributorRules.PAYMENT_MISSING));
    if (transactions.existsByPharmacyIdAndReferenceAndType(
        pharmacyId, payment, DistributorRules.REVERSAL)) {
      throw ApiException.conflict(DistributorRules.REVERSED);
    }
    String reason = check(() -> DistributorRules.reason(fields(body)));
    int number = check(() -> DistributorRules.nextNumber(transactions.codeNumbers(pharmacyId)));
    transactions.saveAndFlush(
        DistributorTransaction.create(
            pharmacyId,
            row.getId(),
            number,
            DistributorRules.REVERSAL,
            paid.getAmountRupees(),
            payment,
            reason,
            paid.getMode(),
            null,
            actor.accountId(),
            clock.instant()));
    return new DistributorBody(view(row, ledger(row.getId())));
  }

  private DistributorBody replay(Distributor row, DistributorTransaction existing) {
    if (!existing.getDistributorId().equals(row.getId())) {
      throw ApiException.conflict(DistributorRules.KEY_USED);
    }
    return new DistributorBody(view(row, ledger(row.getId())));
  }

  private Principal open(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private void pharmacy(UUID pharmacyId, boolean lock) {
    Optional<Pharmacy> row =
        lock ? pharmacies.lockById(pharmacyId) : pharmacies.findById(pharmacyId);
    if (row.isEmpty()) {
      throw ApiException.notFound(DistributorRules.PHARMACY_MISSING);
    }
  }

  private Distributor find(UUID pharmacyId, String code) {
    return distributors
        .findByPharmacyIdAndCode(pharmacyId, code)
        .orElseThrow(() -> ApiException.notFound(DistributorRules.MISSING));
  }

  private List<DistributorTransaction> ledger(UUID distributorId) {
    return transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(distributorId);
  }

  private DistributorCard card(Distributor row, List<DistributorTransaction> ledger) {
    Draft current = row.draft();
    return new DistributorCard(
        row.getCode(),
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
        current.openingBalanceRupees(),
        DistributorRules.outstanding(current.openingBalanceRupees(), lines(ledger)),
        current.active(),
        current.showInPurchases());
  }

  private DistributorView view(Distributor row, List<DistributorTransaction> ledger) {
    return new DistributorView(card(row, ledger), lineViews(row, ledger));
  }

  private List<LineView> lineViews(Distributor row, List<DistributorTransaction> ledger) {
    List<Integer> balances =
        DistributorRules.running(row.draft().openingBalanceRupees(), lines(ledger));
    List<LineView> views = new ArrayList<>();
    for (int index = 0; index < ledger.size(); index++) {
      views.add(line(ledger.get(index), balances.get(index)));
    }
    return views;
  }

  private static LineView line(DistributorTransaction row, int runningBalanceRupees) {
    return new LineView(
        row.getCode(),
        row.getType(),
        row.getAmountRupees(),
        row.getReference(),
        row.getNote(),
        row.getMode(),
        row.getRecordedAt(),
        runningBalanceRupees);
  }

  private static List<Line> lines(List<DistributorTransaction> rows) {
    List<Line> lines = new ArrayList<>();
    for (DistributorTransaction row : rows) {
      lines.add(new Line(row.getType(), row.getAmountRupees()));
    }
    return lines;
  }

  private static Map<String, Object> fields(JsonNode body) {
    if (body == null || !body.isObject()) {
      return Map.of();
    }
    return JSON.convertValue(body, MAP);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (DistributorRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
