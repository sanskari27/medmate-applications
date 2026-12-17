package in.medmate.pharmacy.application.distributors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorCard;
import in.medmate.pharmacy.application.distributors.DistributorService.DistributorView;
import in.medmate.pharmacy.application.distributors.DistributorService.LineView;
import in.medmate.pharmacy.application.distributors.DistributorService.Statement;
import in.medmate.pharmacy.domain.distributors.Distributor;
import in.medmate.pharmacy.domain.distributors.DistributorRules;
import in.medmate.pharmacy.domain.distributors.DistributorRules.Draft;
import in.medmate.pharmacy.domain.distributors.DistributorTransaction;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.distributors.DistributorRepository;
import in.medmate.pharmacy.persistence.distributors.DistributorTransactionRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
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
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class DistributorServiceTest {

  private static final Instant NOW = Instant.parse("2026-05-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final DistributorRepository distributors = mock(DistributorRepository.class);
  private final DistributorTransactionRepository transactions =
      mock(DistributorTransactionRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final DistributorService service =
      new DistributorService(distributors, transactions, pharmacies, clock);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    when(distributors.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(transactions.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(distributors.codeNumbers(any())).thenReturn(List.of());
    when(transactions.codeNumbers(any())).thenReturn(List.of());
    when(transactions.findByPharmacyId(any())).thenReturn(List.of());
    when(transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(any()))
        .thenReturn(List.of());
    when(transactions.findByPharmacyIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
    when(transactions.existsByDistributorId(any())).thenReturn(false);
    when(distributors.findByPharmacyIdOrderByCodeNumberAsc(any())).thenReturn(List.of());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void directoryOutstandingComesFromTheSameLedgerLines() {
    staff(DistributorRules.READ);
    assertThat(service.list().distributors()).isEmpty();

    Distributor first = firm(1, 1000, true);
    Distributor second = firm(2, 50, true);
    DistributorTransaction purchase = line(first, 1, DistributorRules.PURCHASE, 400, null);
    when(distributors.findByPharmacyIdOrderByCodeNumberAsc(pharmacyId))
        .thenReturn(List.of(first, second));
    when(transactions.findByPharmacyId(pharmacyId)).thenReturn(List.of(purchase));
    List<DistributorCard> cards = service.list().distributors();
    assertThat(cards).extracting(DistributorCard::id).containsExactly("DST-001", "DST-002");
    assertThat(cards.get(0).outstandingRupees()).isEqualTo(1400);
    assertThat(cards.get(0).openingBalanceRupees()).isEqualTo(1000);
    assertThat(cards.get(0).name()).isEqualTo("North Wind");
    assertThat(cards.get(0).phone()).isEqualTo("9000000000");
    assertThat(cards.get(0).paymentTerms()).isEqualTo("30 days credit");
    assertThat(cards.get(0).active()).isTrue();
    assertThat(cards.get(0).showInPurchases()).isTrue();
    assertThat(cards.get(1).outstandingRupees()).isEqualTo(50);
    assertThat(cards.get(1).city()).isEqualTo("Bengaluru");

    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001"))
        .thenReturn(Optional.of(first));
    when(transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(first.getId()))
        .thenReturn(List.of(purchase));
    DistributorView one = service.get("DST-001").distributor();
    assertThat(one.transactions()).hasSize(1);
    assertThat(one.transactions().get(0).runningBalanceRupees()).isEqualTo(1400);
    assertThat(one.outstandingRupees()).isEqualTo(1400);
    assertThat(one.contactPerson()).isNull();
    assertThat(one.email()).isNull();
    assertThat(one.gstin()).isNull();
    assertThat(one.drugLicenceNumber()).isNull();
    assertThat(one.address()).isNull();
    assertThat(one.state()).isEqualTo("Karnataka");

    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-009")).thenReturn(Optional.empty());
    assertStatus(() -> service.get("DST-009"), HttpStatus.NOT_FOUND, DistributorRules.MISSING);
  }

  @Test
  void createAssignsTheNextCodeAndDoesNotNeedTheDeleteKey() {
    staff(DistributorRules.CREATE);
    DistributorView created =
        service
            .create(
                json(
                    "{\"name\":\" North \",\"phone\":\"9000000000\",\"active\":false,"
                        + "\"openingBalanceRupees\":10000,\"gstin\":\"29aaaaa0000a1z5\"}"))
            .distributor();
    assertThat(created.id()).isEqualTo("DST-001");
    assertThat(created.name()).isEqualTo("North");
    assertThat(created.gstin()).isEqualTo("29AAAAA0000A1Z5");
    assertThat(created.openingBalanceRupees()).isEqualTo(10000);
    assertThat(created.outstandingRupees()).isEqualTo(10000);
    assertThat(created.active()).isFalse();
    assertThat(created.paymentTerms()).isEqualTo("30 days credit");
    assertThat(created.showInPurchases()).isTrue();
    assertThat(created.transactions()).isEmpty();

    when(distributors.codeNumbers(pharmacyId)).thenReturn(List.of(1));
    assertThat(
            service
                .create(json("{\"name\":\"Second\",\"phone\":\"9000000001\"}"))
                .distributor()
                .id())
        .isEqualTo("DST-002");

    assertStatus(
        () -> service.create(null), HttpStatus.BAD_REQUEST, DistributorRules.NAME_REQUIRED);
    assertStatus(
        () -> service.create(json("[]")), HttpStatus.BAD_REQUEST, DistributorRules.NAME_REQUIRED);
    verify(pharmacies, never()).findById(any());
  }

  @Test
  void updateChecksTheKeyBeforeTheCodeAndLocksTheOpeningBalance() {
    Distributor row = firm(1, 1000, true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    staff(DistributorRules.READ);
    assertStatus(
        () -> service.update("DST-001", json("{\"city\":1}")),
        HttpStatus.FORBIDDEN,
        DistributorRules.CANNOT_UPDATE);
    verify(distributors, never()).findByPharmacyIdAndCode(any(), any());

    staff(DistributorRules.DELETE);
    DistributorView edited =
        service.update("DST-001", json("{\"city\":\"Hubli\",\"active\":false}")).distributor();
    assertThat(edited.city()).isEqualTo("Hubli");
    assertThat(edited.active()).isFalse();

    staff(DistributorRules.UPDATE);
    assertStatus(
        () -> service.update("missing", json("[]")),
        HttpStatus.NOT_FOUND,
        DistributorRules.MISSING);
    assertStatus(
        () -> service.update("DST-001", null), HttpStatus.BAD_REQUEST, DistributorRules.NOT_OBJECT);
    assertStatus(
        () -> service.update("DST-001", json("[]")),
        HttpStatus.BAD_REQUEST,
        DistributorRules.NOT_OBJECT);

    DistributorView updated =
        service.update("DST-001", json("{\"city\":\"Mysuru\"}")).distributor();
    assertThat(updated.city()).isEqualTo("Mysuru");
    assertThat(updated.name()).isEqualTo("North Wind");
    assertThat(row.draft().city()).isEqualTo("Mysuru");

    when(transactions.existsByDistributorId(row.getId())).thenReturn(true);
    assertStatus(
        () -> service.update("DST-001", json("{\"openingBalanceRupees\":1}")),
        HttpStatus.BAD_REQUEST,
        DistributorRules.OPENING_LOCKED);
    assertThat(row.draft().openingBalanceRupees()).isEqualTo(1000);
    DistributorView same =
        service.update("DST-001", json("{\"openingBalanceRupees\":1000}")).distributor();
    assertThat(same.openingBalanceRupees()).isEqualTo(1000);

    when(transactions.existsByDistributorId(row.getId())).thenReturn(false);
    assertThat(
            service
                .update("DST-001", json("{\"openingBalanceRupees\":20}"))
                .distributor()
                .openingBalanceRupees())
        .isEqualTo(20);
  }

  @Test
  void statementUsesKolkataDatesAndARunningBalanceFromTheWholeLedger() {
    Distributor row = firm(1, 1000, true);
    DistributorTransaction earlier =
        line(row, 1, DistributorRules.PURCHASE, 100, Instant.parse("2026-05-01T12:00:00Z"));
    DistributorTransaction payment =
        line(row, 2, DistributorRules.PAYMENT, 200, Instant.parse("2026-05-01T20:00:00Z"));
    DistributorTransaction returned =
        line(row, 3, DistributorRules.RETURN, 50, Instant.parse("2026-05-02T03:00:00Z"));
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    when(transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(row.getId()))
        .thenReturn(List.of(earlier, payment, returned));
    staff(DistributorRules.READ);

    Statement window = service.payments("DST-001", "1", "1", "2026-05-02", "2026-05-02");
    assertThat(window.total()).isEqualTo(2);
    assertThat(window.page()).isEqualTo(1);
    assertThat(window.size()).isEqualTo(1);
    assertThat(window.openingBalanceRupees()).isEqualTo(1000);
    assertThat(window.purchaseTotalRupees()).isZero();
    assertThat(window.paymentTotalRupees()).isEqualTo(200);
    assertThat(window.returnTotalRupees()).isEqualTo(50);
    LineView first = window.payments().get(0);
    assertThat(first.id()).isEqualTo("TXN-002");
    assertThat(first.type()).isEqualTo("payment");
    assertThat(first.amountRupees()).isEqualTo(200);
    assertThat(first.runningBalanceRupees()).isEqualTo(900);
    assertThat(first.recordedAt()).isEqualTo(payment.getRecordedAt());
    assertThat(first.mode()).isEqualTo("upi");
    assertThat(first.note()).isEqualTo("paid");
    assertThat(first.reference()).isNull();

    Statement second = service.payments("DST-001", "2", "1", "2026-05-02", "2026-05-02");
    assertThat(second.payments()).extracting(LineView::id).containsExactly("TXN-003");
    assertThat(second.payments().get(0).runningBalanceRupees()).isEqualTo(850);
    Statement past = service.payments("DST-001", "3", "1", "2026-05-02", "2026-05-02");
    assertThat(past.payments()).isEmpty();
    assertThat(past.total()).isEqualTo(2);

    Statement all = service.payments("DST-001", null, null, null, null);
    assertThat(all.total()).isEqualTo(3);
    assertThat(all.size()).isEqualTo(25);
    assertThat(all.purchaseTotalRupees()).isEqualTo(100);

    assertStatus(
        () -> service.payments("DST-001", "nope", null, null, null),
        HttpStatus.BAD_REQUEST,
        DistributorRules.PAGE);
    assertStatus(
        () -> service.payments("DST-001", "1", "25", "2026-05-03", "2026-05-01"),
        HttpStatus.BAD_REQUEST,
        DistributorRules.RANGE);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-404")).thenReturn(Optional.empty());
    assertStatus(
        () -> service.payments("DST-404", "nope", null, null, null),
        HttpStatus.NOT_FOUND,
        DistributorRules.MISSING);
  }

  @Test
  void paymentIsIdempotentAndCannotExceedOutstanding() {
    Distributor row = firm(1, 100, true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    staff(DistributorRules.PAY);
    assertStatus(
        () -> service.pay("DST-001", "pay-1", json("{\"amountRupees\":101,\"mode\":\"cash\"}")),
        HttpStatus.BAD_REQUEST,
        DistributorRules.PAYMENT_CAP);
    verify(transactions, never()).saveAndFlush(any());

    DistributorView paid =
        service
            .pay(
                "DST-001",
                " pay-1 ",
                json("{\"amountRupees\":40,\"mode\":\"upi\",\"note\":\" paid \"}"))
            .distributor();
    assertThat(paid.outstandingRupees()).isEqualTo(60);
    assertThat(paid.transactions()).hasSize(1);
    assertThat(paid.transactions().get(0).id()).isEqualTo("TXN-001");
    assertThat(paid.transactions().get(0).runningBalanceRupees()).isEqualTo(60);
    ArgumentCaptor<DistributorTransaction> saved =
        ArgumentCaptor.forClass(DistributorTransaction.class);
    verify(transactions).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getActorAccountId()).isEqualTo(accountId);
    assertThat(saved.getValue().getRecordedAt()).isEqualTo(NOW);
    assertThat(saved.getValue().getIdempotencyKey()).isEqualTo("pay-1");
    assertThat(saved.getValue().getMode()).isEqualTo("upi");
    assertThat(saved.getValue().getNote()).isEqualTo("paid");
    assertThat(saved.getValue().getReference()).isNull();
    assertThat(saved.getValue().getType()).isEqualTo("payment");

    when(transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, "pay-1"))
        .thenReturn(Optional.of(saved.getValue()));
    when(transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(row.getId()))
        .thenReturn(List.of(saved.getValue()));
    DistributorView retry = service.pay("DST-001", "pay-1", json("{}")).distributor();
    assertThat(retry.outstandingRupees()).isEqualTo(60);
    assertThat(retry.transactions()).extracting(LineView::id).containsExactly("TXN-001");
    verify(transactions).saveAndFlush(any());

    Distributor other = firm(2, 100, true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-002"))
        .thenReturn(Optional.of(other));
    assertStatus(
        () -> service.pay("DST-002", "pay-1", json("{\"amountRupees\":1,\"mode\":\"cash\"}")),
        HttpStatus.CONFLICT,
        DistributorRules.KEY_USED);
  }

  @Test
  void aLostRaceReturnsTheStoredPayment() {
    Distributor row = firm(1, 100, true);
    DistributorTransaction existing = line(row, 1, DistributorRules.PAYMENT, 40, NOW, "pay-1");
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    when(transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, "pay-1"))
        .thenReturn(Optional.empty(), Optional.of(existing));
    when(transactions.findByDistributorIdOrderByRecordedAtAscCodeNumberAsc(row.getId()))
        .thenReturn(List.of(existing));
    doThrow(new DataIntegrityViolationException("distributor_transaction_idempotency"))
        .when(transactions)
        .saveAndFlush(any());
    staff(DistributorRules.PAY);
    DistributorView raced =
        service
            .pay("DST-001", "pay-1", json("{\"amountRupees\":40,\"mode\":\"cash\"}"))
            .distributor();
    assertThat(raced.transactions()).extracting(LineView::id).containsExactly("TXN-001");
    assertThat(raced.outstandingRupees()).isEqualTo(60);

    Distributor other = firm(2, 100, true);
    DistributorTransaction foreign = line(row, 2, DistributorRules.PAYMENT, 10, NOW, "pay-2");
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-002"))
        .thenReturn(Optional.of(other));
    when(transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, "pay-2"))
        .thenReturn(Optional.empty(), Optional.of(foreign));
    assertStatus(
        () -> service.pay("DST-002", "pay-2", json("{\"amountRupees\":10,\"mode\":\"cash\"}")),
        HttpStatus.CONFLICT,
        DistributorRules.KEY_USED);

    when(transactions.findByPharmacyIdAndIdempotencyKey(pharmacyId, "pay-3"))
        .thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> service.pay("DST-001", "pay-3", json("{\"amountRupees\":10,\"mode\":\"card\"}")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void permissionIsCheckedBeforeLookupValidationAndThePharmacyRow() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of());
    assertStatus(() -> service.list(), HttpStatus.FORBIDDEN, DistributorRules.CANNOT_READ);
    assertStatus(
        () -> service.payments("DST-001", "nope", null, null, null),
        HttpStatus.FORBIDDEN,
        DistributorRules.CANNOT_READ);
    assertStatus(
        () -> service.create(json("[]")), HttpStatus.FORBIDDEN, DistributorRules.CANNOT_CREATE);
    assertStatus(
        () -> service.pay("DST-001", null, json("[]")),
        HttpStatus.FORBIDDEN,
        DistributorRules.CANNOT_PAY);
    verify(distributors, never()).findByPharmacyIdAndCode(any(), any());
    verify(distributors, never()).codeNumbers(any());
    verify(pharmacies, never()).lockById(any());
    verify(pharmacies, never()).findById(any());

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(DistributorRules.UPDATE));
    assertStatus(
        () -> service.pay("DST-001", "pay-1", json("{\"amountRupees\":1,\"mode\":\"cash\"}")),
        HttpStatus.FORBIDDEN,
        DistributorRules.CANNOT_PAY);

    signIn(AccountKind.PHARMACY_OWNER, "pending_admin", List.of());
    assertStatus(() -> service.list(), HttpStatus.FORBIDDEN, DistributorRules.CANNOT_READ);

    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of());
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(() -> service.list(), HttpStatus.NOT_FOUND, DistributorRules.PHARMACY_MISSING);
    assertStatus(
        () -> service.create(json("{\"name\":\"North\",\"phone\":\"9000000000\"}")),
        HttpStatus.NOT_FOUND,
        DistributorRules.PHARMACY_MISSING);
    verify(distributors, never()).codeNumbers(any());

    ready();
    DistributorView created =
        service.create(json("{\"name\":\"Owner\",\"phone\":\"9000000000\"}")).distributor();
    assertThat(created.id()).isEqualTo("DST-001");
    Distributor row = firm(1, 10, true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    assertThat(
            service
                .pay("DST-001", "owner-1", json("{\"amountRupees\":1,\"mode\":\"cash\"}"))
                .distributor()
                .outstandingRupees())
        .isEqualTo(9);
    assertStatus(
        () -> service.pay("missing", null, json("{}")),
        HttpStatus.NOT_FOUND,
        DistributorRules.MISSING);
    assertStatus(
        () -> service.pay("DST-001", "  ", json("{\"amountRupees\":1,\"mode\":\"cash\"}")),
        HttpStatus.BAD_REQUEST,
        DistributorRules.KEY_REQUIRED);
  }

  private void staff(String key) {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(key));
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

  private Distributor firm(int number, int opening, boolean active) {
    return Distributor.create(
        pharmacyId,
        number,
        new Draft(
            "North Wind",
            null,
            "9000000000",
            null,
            null,
            null,
            null,
            "Bengaluru",
            "Karnataka",
            "30 days credit",
            opening,
            active,
            true));
  }

  private DistributorTransaction line(
      Distributor distributor, int number, String type, int amount, Instant recordedAt) {
    return line(distributor, number, type, amount, recordedAt, null);
  }

  private DistributorTransaction line(
      Distributor distributor,
      int number,
      String type,
      int amount,
      Instant recordedAt,
      String key) {
    return DistributorTransaction.create(
        pharmacyId,
        distributor.getId(),
        number,
        type,
        amount,
        null,
        "paid",
        "payment".equals(type) ? "upi" : null,
        key,
        accountId,
        recordedAt);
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
