package in.medmate.pharmacy.application.expenses;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.expenses.Expense;
import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Draft;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.PageQuery;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Stored;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Totals;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Window;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.expenses.ExpenseRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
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
public class ExpenseService {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final ExpenseRepository expenses;
  private final PharmacyRepository pharmacies;
  private final AppClock clock;

  public ExpenseService(ExpenseRepository expenses, PharmacyRepository pharmacies, AppClock clock) {
    this.expenses = expenses;
    this.pharmacies = pharmacies;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public ExpensePage list(
      String page, String size, String from, String to, String category, String q) {
    UUID pharmacyId = open(ExpenseRules.READ, ExpenseRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    List<Stored> rows = storedRows(pharmacyId);
    PageQuery query = check(() -> ExpenseRules.page(page, size));
    List<Stored> matched = matched(rows, from, to, category, q);
    Totals totals = ExpenseRules.summarize(matched);
    List<ExpenseRow> visible = new ArrayList<>();
    for (Stored row : ExpenseRules.slice(matched, query.page(), query.size())) {
      visible.add(row(row));
    }
    return new ExpensePage(
        visible,
        new Summary(
            totals.count(), ExpenseRules.money(totals.total()), ExpenseRules.money(totals.gst())),
        ExpenseRules.categories(rows),
        query.page(),
        query.size(),
        matched.size());
  }

  // The expenses module has no expenses:export key, so export uses expenses:read.
  @Transactional(readOnly = true)
  public String export(String from, String to, String category, String q) {
    UUID pharmacyId = open(ExpenseRules.READ, ExpenseRules.CANNOT_READ).pharmacyId();
    pharmacy(pharmacyId, false);
    return ExpenseRules.csv(matched(storedRows(pharmacyId), from, to, category, q));
  }

  @Transactional
  public ExpenseBody create(String idempotencyKey, JsonNode body) {
    Principal actor = open(ExpenseRules.CREATE, ExpenseRules.CANNOT_CREATE);
    UUID pharmacyId = actor.pharmacyId();
    pharmacy(pharmacyId, true);
    String key = check(() -> ExpenseRules.idempotency(idempotencyKey));
    Optional<Expense> existing = expenses.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
    if (existing.isPresent()) {
      return new ExpenseBody(row(stored(existing.get())));
    }
    if (body == null || !body.isObject()) {
      throw ApiException.badRequest(ExpenseRules.NOT_OBJECT);
    }
    Draft draft = check(() -> ExpenseRules.create(fields(body), clock.today()));
    int seq = expenses.maxSeq(pharmacyId) + 1;
    Expense row = Expense.create(pharmacyId, seq, draft, key, actor.accountId(), clock.instant());
    try {
      expenses.saveAndFlush(row);
    } catch (DataIntegrityViolationException exception) {
      Optional<Expense> raced = expenses.findByPharmacyIdAndIdempotencyKey(pharmacyId, key);
      if (raced.isEmpty()) {
        throw exception;
      }
      return new ExpenseBody(row(stored(raced.get())));
    }
    return new ExpenseBody(row(stored(row)));
  }

  /** The row keeps its place in the book, so the owner sees who removed what and why. */
  @Transactional
  public ExpenseBody cancel(String number, JsonNode body) {
    Principal actor = open(ExpenseRules.CREATE, ExpenseRules.CANNOT_CREATE);
    pharmacy(actor.pharmacyId(), true);
    Expense row =
        expenses
            .findByPharmacyIdAndNumber(actor.pharmacyId(), number)
            .orElseThrow(() -> ApiException.notFound(ExpenseRules.MISSING));
    if (row.getVoidReason() != null) {
      throw ApiException.conflict(ExpenseRules.VOIDED);
    }
    String reason =
        check(
            () -> ExpenseRules.voidReason(body == null ? null : body.path("reason").asText(null)));
    row.cancel(reason, actor.accountId(), clock.instant());
    expenses.save(row);
    return new ExpenseBody(row(stored(row)));
  }

  public record ExpenseRow(
      String number,
      LocalDate spentOn,
      String party,
      String category,
      String paymentMode,
      String amount,
      int gst,
      String note,
      String voidReason) {}

  public record Summary(int count, String total, String gst) {}

  public record ExpensePage(
      List<ExpenseRow> expenses,
      Summary summary,
      List<String> categories,
      int page,
      int size,
      int total) {}

  public record ExpenseBody(ExpenseRow expense) {}

  private List<Stored> matched(
      List<Stored> rows, String from, String to, String category, String q) {
    Window window = check(() -> ExpenseRules.window(from, to, clock.today()));
    return ExpenseRules.select(rows, window, category, q);
  }

  private List<Stored> storedRows(UUID pharmacyId) {
    List<Stored> stored = new ArrayList<>();
    for (Expense row : expenses.findByPharmacyIdOrderBySpentOnDescSeqDesc(pharmacyId)) {
      stored.add(stored(row));
    }
    return stored;
  }

  private static Stored stored(Expense row) {
    return new Stored(
        row.getSeq(),
        row.getSpentOn(),
        row.getNumber(),
        row.getParty(),
        row.getCategory(),
        row.getPaymentMode(),
        row.getAmount(),
        row.getGst(),
        row.getNote(),
        row.getVoidReason());
  }

  private static ExpenseRow row(Stored stored) {
    return new ExpenseRow(
        stored.number(),
        stored.spentOn(),
        stored.party(),
        stored.category(),
        stored.paymentMode(),
        ExpenseRules.money(stored.amount()),
        stored.gst(),
        stored.note(),
        stored.voidReason());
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
      throw ApiException.notFound(ExpenseRules.PHARMACY_MISSING);
    }
  }

  private static Map<String, Object> fields(JsonNode body) {
    Map<String, Object> values = new HashMap<>(JSON.convertValue(body, MAP));
    JsonNode amount = body.get("amount");
    if (amount != null && amount.isNumber()) {
      values.put("amount", amount.decimalValue().toPlainString());
    }
    return values;
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (ExpenseRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
