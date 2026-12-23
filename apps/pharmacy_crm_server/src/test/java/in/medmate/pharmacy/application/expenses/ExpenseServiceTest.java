package in.medmate.pharmacy.application.expenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpenseBody;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpensePage;
import in.medmate.pharmacy.application.expenses.ExpenseService.ExpenseRow;
import in.medmate.pharmacy.domain.expenses.Expense;
import in.medmate.pharmacy.domain.expenses.ExpenseRules;
import in.medmate.pharmacy.domain.expenses.ExpenseRules.Draft;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.expenses.ExpenseRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class ExpenseServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-13T20:30:00Z");
  private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final ExpenseRepository expenses = mock(ExpenseRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final ExpenseService service = new ExpenseService(expenses, pharmacies, clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    when(expenses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(expenses.findByPharmacyIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
    when(expenses.findByPharmacyIdOrderBySpentOnDescSeqDesc(any())).thenReturn(List.of());
    when(expenses.maxSeq(any())).thenReturn(0);
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void ownerListsAndExportsWithoutAPermissionKey() {
    owner();
    ExpensePage empty = service.list(null, null, null, null, null, null);
    assertThat(empty.expenses()).isEmpty();
    assertThat(empty.summary().count()).isZero();
    assertThat(empty.summary().total()).isEqualTo("0.00");
    assertThat(empty.summary().gst()).isEqualTo("0.00");
    assertThat(empty.categories()).hasSize(11);
    assertThat(empty.page()).isEqualTo(1);
    assertThat(empty.size()).isEqualTo(25);
    assertThat(empty.total()).isZero();
    assertThat(service.export(null, null, null, null))
        .isEqualTo(
            "number,spentOn,party,category,paymentMode,amount,gst,gstAmount,note,voidReason\n");
    verify(pharmacies, never()).lockById(any());

    Expense older = row(1, "2025-11-14", "Canteen", "10.00", 0, null);
    Expense rent = row(2, "2026-11-14", "Rent Expense", "118.00", 18, "November rent");
    Expense material = row(3, "2026-11-14", "Raw Material", "50.00", 28, null);
    when(expenses.findByPharmacyIdOrderBySpentOnDescSeqDesc(pharmacyId))
        .thenReturn(List.of(material, rent, older));
    ExpensePage page = service.list("1", "1", null, null, null, null);
    ExpenseRow first = page.expenses().get(0);
    assertThat(first.number()).isEqualTo("EXP-1003");
    assertThat(first.spentOn()).isEqualTo(TODAY);
    assertThat(first.party()).isEqualTo("Example Vendor");
    assertThat(first.category()).isEqualTo("Raw Material");
    assertThat(first.paymentMode()).isEqualTo("cash");
    assertThat(first.amount()).isEqualTo("50.00");
    assertThat(first.gst()).isEqualTo(28);
    assertThat(first.note()).isNull();
    assertThat(page.summary().count()).isEqualTo(2);
    assertThat(page.summary().total()).isEqualTo("168.00");
    assertThat(page.summary().gst()).isEqualTo("28.94");
    assertThat(page.total()).isEqualTo(2);
    assertThat(page.categories()).hasSize(12).endsWith("Canteen");
    assertThat(service.list("3", "1", null, null, null, null).expenses()).isEmpty();
    ExpensePage rentOnly = service.list(null, null, null, null, "Rent Expense", "november");
    assertThat(rentOnly.expenses()).extracting(ExpenseRow::number).containsExactly("EXP-1002");
    assertThat(rentOnly.summary().total()).isEqualTo("118.00");
    assertThat(rentOnly.summary().gst()).isEqualTo("18.00");
    assertThat(rentOnly.categories()).contains("Canteen");
    assertThat(service.list(null, null, null, null, null, "cash").total()).isZero();
    String csv = service.export(null, null, null, null);
    assertThat(csv.indexOf("EXP-1003")).isLessThan(csv.indexOf("EXP-1002"));
    assertThat(csv).contains("18.00").contains("10.94").doesNotContain("EXP-1001");
    assertStatus(
        () -> service.list("1", "101", null, null, null, null),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.PAGE);
    assertStatus(
        () -> service.export("2026-11-01", null, null, null),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.RANGE);

    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.list(null, null, null, null, null, null),
        HttpStatus.NOT_FOUND,
        ExpenseRules.PHARMACY_MISSING);
    assertStatus(
        () -> service.export(null, null, null, null),
        HttpStatus.NOT_FOUND,
        ExpenseRules.PHARMACY_MISSING);
  }

  @Test
  void permissionIsCheckedBeforeThePharmacyRow() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of());
    assertStatus(
        () -> service.list(null, null, null, null, null, null),
        HttpStatus.FORBIDDEN,
        ExpenseRules.CANNOT_READ);
    assertStatus(
        () -> service.export(null, null, null, null),
        HttpStatus.FORBIDDEN,
        ExpenseRules.CANNOT_READ);
    assertStatus(
        () -> service.create(null, json("{}")), HttpStatus.FORBIDDEN, ExpenseRules.CANNOT_CREATE);
    verify(pharmacies, never()).lockById(any());
    verify(pharmacies, never()).findById(any());
    verify(expenses, never()).saveAndFlush(any());

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(ExpenseRules.READ));
    ready();
    assertThat(service.list(null, null, null, null, null, null).total()).isZero();
    assertStatus(
        () -> service.create("exp-1", json(valid("2026-11-14", "118.00", 18))),
        HttpStatus.FORBIDDEN,
        ExpenseRules.CANNOT_CREATE);
    verify(expenses, never()).saveAndFlush(any());

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(ExpenseRules.CREATE));
    assertStatus(
        () -> service.export(null, null, null, null),
        HttpStatus.FORBIDDEN,
        ExpenseRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_OWNER, "pending", List.of());
    assertStatus(
        () -> service.list(null, null, null, null, null, null),
        HttpStatus.FORBIDDEN,
        ExpenseRules.CANNOT_READ);
  }

  @Test
  void createIsIdempotentAndUsesTheKolkataClock() {
    owner();
    assertStatus(
        () -> service.create("exp-future", json(valid("2026-11-15", "118.00", 18))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.SPENT_ON_FUTURE);
    assertStatus(
        () -> service.create(null, json(valid("2026-11-14", "118.00", 18))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.KEY_REQUIRED);
    assertStatus(
        () -> service.create("  ", json(valid("2026-11-14", "118.00", 18))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.KEY_REQUIRED);
    verify(expenses, never()).saveAndFlush(any());

    ExpenseBody created =
        service.create(" exp-1 ", json(valid("2026-11-14", "118.00", 18, "November rent")));
    assertThat(created.expense().number()).isEqualTo("EXP-1001");
    assertThat(created.expense().amount()).isEqualTo("118.00");
    assertThat(created.expense().gst()).isEqualTo(18);
    assertThat(created.expense().spentOn()).isEqualTo(TODAY);
    ArgumentCaptor<Expense> saved = ArgumentCaptor.forClass(Expense.class);
    verify(expenses).saveAndFlush(saved.capture());
    verify(pharmacies, atLeastOnce()).lockById(pharmacyId);
    Expense stored = saved.getValue();
    assertThat(stored.getSeq()).isEqualTo(1);
    assertThat(stored.getNumber()).isEqualTo("EXP-1001");
    assertThat(stored.getAmount()).isEqualByComparingTo("118.00");
    assertThat(stored.getGst()).isEqualTo(18);
    assertThat(stored.getNote()).isEqualTo("November rent");
    assertThat(stored.getParty()).isEqualTo("Example Vendor");
    assertThat(stored.getCategory()).isEqualTo("Rent Expense");
    assertThat(stored.getPaymentMode()).isEqualTo("cash");
    assertThat(stored.getSpentOn()).isEqualTo(TODAY);
    assertThat(stored.getActorAccountId()).isEqualTo(accountId);
    assertThat(stored.getInsertedAt()).isEqualTo(NOW);
    assertThat(stored.getIdempotencyKey()).isEqualTo("exp-1");

    when(expenses.findByPharmacyIdAndIdempotencyKey(pharmacyId, "exp-1"))
        .thenReturn(Optional.of(stored));
    ExpenseRow retry = service.create("exp-1", json(valid("2026-11-14", "1.00", 0))).expense();
    assertThat(retry.number()).isEqualTo("EXP-1001");
    assertThat(retry.amount()).isEqualTo("118.00");
    assertThat(service.create("exp-1", null).expense().note()).isEqualTo("November rent");
    verify(expenses, times(1)).saveAndFlush(any());
    verify(expenses, times(1)).maxSeq(pharmacyId);
  }

  @Test
  void rejectedFieldsAndJsonAmountsDoNotInsert() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(ExpenseRules.CREATE));
    ready();
    assertStatus(
        () -> service.create("exp-2", null), HttpStatus.BAD_REQUEST, ExpenseRules.NOT_OBJECT);
    assertStatus(
        () -> service.create("exp-3", json("[]")), HttpStatus.BAD_REQUEST, ExpenseRules.NOT_OBJECT);
    assertStatus(
        () ->
            service.create("exp-4", json(valid("2026-11-14", "118.00", 18).replace("118.00", ""))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.AMOUNT_REQUIRED);
    String missingAmount =
        "{\"spentOn\":\"2026-11-14\",\"party\":\"Example Vendor\",\"category\":\"Rent Expense\","
            + "\"paymentMode\":\"cash\",\"gst\":18}";
    assertStatus(
        () -> service.create("exp-5", json(missingAmount)),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.AMOUNT_REQUIRED);
    assertStatus(
        () ->
            service.create(
                "exp-6", json(missingAmount.replace("\"gst\":18", "\"amount\":true,\"gst\":18"))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.AMOUNT);
    assertStatus(
        () -> service.create("exp-7", json(valid("2026-11-14", "118.00", 3))),
        HttpStatus.BAD_REQUEST,
        ExpenseRules.GST);
    verify(expenses, never()).saveAndFlush(any());

    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.create("exp-8", json(valid("2026-11-14", "118.00", 18))),
        HttpStatus.NOT_FOUND,
        ExpenseRules.PHARMACY_MISSING);

    ready();
    ExpenseBody numeric =
        service.create(
            "exp-9",
            json(
                "{\"spentOn\":\"2026-11-14\",\"party\":\"Example Vendor\",\"category\":\"Raw Material\","
                    + "\"paymentMode\":\"upi\",\"amount\":118.5,\"gst\":28}"));
    assertThat(numeric.expense().amount()).isEqualTo("118.50");
    assertThat(numeric.expense().gst()).isEqualTo(28);
    assertThat(numeric.expense().category()).isEqualTo("Raw Material");
    assertThat(numeric.expense().paymentMode()).isEqualTo("upi");
    assertThat(numeric.expense().note()).isNull();
  }

  @Test
  void aLostRaceReturnsTheStoredExpense() {
    owner();
    Expense existing = row(1, "2026-11-14", "Rent Expense", "118.00", 18, "November rent");
    when(expenses.findByPharmacyIdAndIdempotencyKey(any(), any()))
        .thenReturn(Optional.empty(), Optional.of(existing));
    doThrow(new DataIntegrityViolationException("expense_idempotency"))
        .when(expenses)
        .saveAndFlush(any());
    ExpenseRow raced = service.create("exp-1", json(valid("2026-11-14", "10.00", 5))).expense();
    assertThat(raced.number()).isEqualTo("EXP-1001");
    assertThat(raced.amount()).isEqualTo("118.00");

    when(expenses.findByPharmacyIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.create("exp-3", json(valid("2026-11-14", "10.00", 5))))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void entityHasAPersistenceConstructor() throws Exception {
    Constructor<?> constructor = Expense.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of());
    ready();
  }

  private void ready() {
    Pharmacy pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
  }

  private void signIn(AccountKind kind, String status, List<String> permissions) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, false, false, status, permissions, List.of()));
  }

  private Expense row(int seq, String date, String category, String amount, int gst, String note) {
    return Expense.create(
        pharmacyId,
        seq,
        new Draft(
            LocalDate.parse(date),
            "Example Vendor",
            category,
            "cash",
            new BigDecimal(amount),
            gst,
            note),
        "exp-" + seq,
        accountId,
        NOW);
  }

  private static String valid(String date, String amount, int gst) {
    return valid(date, amount, gst, null);
  }

  private static String valid(String date, String amount, int gst, String note) {
    return "{\"spentOn\":\""
        + date
        + "\",\"party\":\"Example Vendor\",\"category\":\"Rent Expense\",\"paymentMode\":\"cash\","
        + "\"amount\":\""
        + amount
        + "\",\"gst\":"
        + gst
        + ",\"note\":"
        + (note == null ? "null" : "\"" + note + "\"")
        + "}";
  }

  private static JsonNode json(String body) {
    try {
      return JSON.readTree(body);
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private static void assertStatus(Runnable call, HttpStatus status, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(error -> ((ApiException) error).getStatus())
        .isEqualTo(status);
  }
}
