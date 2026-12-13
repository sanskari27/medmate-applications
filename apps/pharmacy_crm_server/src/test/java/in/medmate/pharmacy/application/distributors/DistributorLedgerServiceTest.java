package in.medmate.pharmacy.application.distributors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.application.distributors.DistributorLedger.LedgerEntry;
import in.medmate.pharmacy.application.distributors.DistributorLedger.Posted;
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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class DistributorLedgerServiceTest {

  private static final Instant NOW = Instant.parse("2026-05-13T04:30:00Z");

  private final DistributorRepository distributors = mock(DistributorRepository.class);
  private final DistributorTransactionRepository transactions =
      mock(DistributorTransactionRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final DistributorLedgerService ledger =
      new DistributorLedgerService(distributors, transactions, pharmacies, clock);
  private final UUID pharmacyId = UUID.randomUUID();
  private final UUID actorId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    when(transactions.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    Pharmacy pharmacy = new Pharmacy(pharmacyId, actorId, NOW);
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
  }

  @Test
  void stockCanPostAPurchaseAndAReturnAgainstAnActiveDistributor() {
    Distributor row = firm(true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001")).thenReturn(Optional.of(row));
    when(transactions.codeNumbers(pharmacyId)).thenReturn(List.of(), List.of(1));

    Posted purchase =
        ledger.post(
            new LedgerEntry(
                pharmacyId,
                actorId,
                "DST-001",
                DistributorRules.PURCHASE,
                500,
                "PUR-001",
                "INV-1"));
    assertThat(purchase.code()).isEqualTo("TXN-001");
    assertThat(purchase.distributorCode()).isEqualTo("DST-001");
    assertThat(purchase.type()).isEqualTo("purchase");
    assertThat(purchase.amountRupees()).isEqualTo(500);
    assertThat(purchase.recordedAt()).isEqualTo(NOW);

    Posted returned =
        ledger.post(
            new LedgerEntry(
                pharmacyId, actorId, "DST-001", DistributorRules.RETURN, 20, "RET-001", null));
    assertThat(returned.code()).isEqualTo("TXN-002");
    assertThat(returned.type()).isEqualTo("return");
    assertThat(returned.amountRupees()).isEqualTo(20);

    ArgumentCaptor<DistributorTransaction> saved =
        ArgumentCaptor.forClass(DistributorTransaction.class);
    verify(transactions, org.mockito.Mockito.times(2)).saveAndFlush(saved.capture());
    DistributorTransaction first = saved.getAllValues().get(0);
    assertThat(first.getActorAccountId()).isEqualTo(actorId);
    assertThat(first.getReference()).isEqualTo("PUR-001");
    assertThat(first.getNote()).isEqualTo("INV-1");
    assertThat(first.getMode()).isNull();
    assertThat(first.getIdempotencyKey()).isNull();
    assertThat(first.getRecordedAt()).isEqualTo(NOW);
    assertThat(saved.getAllValues().get(1).getReference()).isEqualTo("RET-001");
    assertThat(saved.getAllValues().get(1).getNote()).isNull();
  }

  @Test
  void anInactiveDistributorAndABadLineAreRefused() {
    Distributor inactive = firm(false);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001"))
        .thenReturn(Optional.of(inactive));
    assertStatus(
        () ->
            ledger.post(
                new LedgerEntry(
                    pharmacyId, actorId, "DST-001", DistributorRules.PURCHASE, 1, null, null)),
        HttpStatus.BAD_REQUEST,
        DistributorRules.INACTIVE);
    verify(transactions, never()).codeNumbers(any());
    verify(transactions, never()).saveAndFlush(any());

    Distributor active = firm(true);
    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-001"))
        .thenReturn(Optional.of(active));
    assertStatus(
        () ->
            ledger.post(
                new LedgerEntry(
                    pharmacyId, actorId, "DST-001", DistributorRules.PAYMENT, 1, null, null)),
        HttpStatus.BAD_REQUEST,
        DistributorRules.TYPE);
    assertStatus(
        () ->
            ledger.post(
                new LedgerEntry(
                    pharmacyId, actorId, "DST-001", DistributorRules.PURCHASE, 0, null, null)),
        HttpStatus.BAD_REQUEST,
        DistributorRules.AMOUNT);
    verify(transactions, never()).saveAndFlush(any());

    when(distributors.findByPharmacyIdAndCode(pharmacyId, "DST-404")).thenReturn(Optional.empty());
    assertStatus(
        () ->
            ledger.post(
                new LedgerEntry(
                    pharmacyId, actorId, "DST-404", DistributorRules.PURCHASE, 1, null, null)),
        HttpStatus.NOT_FOUND,
        DistributorRules.MISSING);

    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () ->
            ledger.post(
                new LedgerEntry(
                    pharmacyId, actorId, "DST-001", DistributorRules.RETURN, 1, null, null)),
        HttpStatus.NOT_FOUND,
        DistributorRules.PHARMACY_MISSING);
    verify(distributors, never()).findByPharmacyIdAndCode(pharmacyId, "DST-009");
  }

  private Distributor firm(boolean active) {
    return Distributor.create(
        pharmacyId,
        1,
        new Draft(
            "North Wind",
            null,
            "9000000000",
            null,
            null,
            null,
            null,
            null,
            null,
            "30 days credit",
            0,
            active,
            true));
  }

  private static void assertStatus(Runnable call, HttpStatus status, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(error -> ((ApiException) error).getStatus())
        .isEqualTo(status);
  }
}
