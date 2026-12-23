package in.medmate.pharmacy.application.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.domain.riders.RiderBonusStage;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import in.medmate.pharmacy.persistence.riders.RiderBonusStageRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class RiderWalletServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final UUID id = UUID.randomUUID();
  private final RiderWalletRepository rows = mock(RiderWalletRepository.class);
  private final RiderWalletEntryRepository entries = mock(RiderWalletEntryRepository.class);
  private final RiderCashoutRepository cashouts = mock(RiderCashoutRepository.class);
  private final RiderProfileRepository profiles = mock(RiderProfileRepository.class);
  private final RiderBonusStageRepository stages = mock(RiderBonusStageRepository.class);
  private final RiderCash cash = mock(RiderCash.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final RiderWalletService service =
      new RiderWalletService(
          new RiderWallets(rows, clock), cash, entries, cashouts, profiles, stages, clock);

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void aBonusIsPaidOnlyAtItsStage() {
    RiderWallet wallet = RiderWallet.open(id, NOW);
    when(rows.lock(id)).thenReturn(Optional.of(wallet));
    when(stages.findById(5)).thenReturn(Optional.of(RiderBonusStage.create(5, 75)));
    when(stages.findById(6)).thenReturn(Optional.of(RiderBonusStage.create(6, 0)));
    service.creditBonus(id, UUID.randomUUID(), 4);
    service.creditBonus(id, UUID.randomUUID(), 6);
    assertThat(wallet.getBalance()).isZero();
    service.creditBonus(id, UUID.randomUUID(), 5);
    assertThat(wallet.getBalance()).isEqualTo(75);
  }

  @Test
  void walletLedgerAndEarn() {
    CurrentPrincipal.set(new Principal(id, AccountKind.RIDER, null));
    RiderWallet wallet = RiderWallet.open(id, NOW);
    when(rows.lock(id)).thenReturn(Optional.of(wallet));
    assertThat(service.view().balance()).isEqualTo("0.00");
    verify(rows).openIfMissing(id, NOW);
    RiderWalletEntry earn = RiderWalletEntry.earn(id, id, 20, NOW);
    when(entries.findByAccountIdOrderByCreatedAtDescIdDesc(id)).thenReturn(List.of(earn));
    RiderWalletService.Entry entry = service.ledger().entries().get(0);
    assertThat(entry.amount()).isEqualTo("20.00");
    assertThat(entry.kind()).isEqualTo("earn");
    assertThat(entry.orderId()).isEqualTo(id);
    assertThat(entry.cashoutId()).isNull();
    assertThat(entry.id()).isEqualTo(earn.getId());
    assertThat(entry.createdAt()).isEqualTo(NOW);
    when(entries.findByAccountIdOrderByCreatedAtDescIdDesc(id)).thenReturn(List.of());
    assertThat(service.ledger().entries()).isEmpty();
    service.creditEarn(null, id, 10);
    service.creditEarn(id, null, 10);
    service.creditEarn(id, id, 0);
    service.creditEarn(id, id, -1);
    when(entries.existsByAccountIdAndOrderId(id, id)).thenReturn(true);
    service.creditEarn(id, id, 20);
    verify(entries, never()).save(any());
    when(entries.existsByAccountIdAndOrderId(id, id)).thenReturn(false);
    when(rows.lock(id)).thenReturn(Optional.of(wallet));
    service.creditEarn(id, UUID.randomUUID(), 15);
    assertThat(wallet.getBalance()).isEqualTo(15);
    when(rows.lock(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.creditEarn(id, UUID.randomUUID(), 1))
        .isInstanceOf(ApiException.class)
        .hasMessage("Wallet could not be opened");
  }

  @Test
  void cashoutRequestsAndAdminDecides() throws Exception {
    CurrentPrincipal.set(new Principal(id, AccountKind.RIDER, null));
    when(cash.held(id)).thenReturn(BigDecimal.ZERO);
    RiderProfile profile = RiderProfile.open(id, NOW);
    profile.apply(draft("upi"), NOW);
    when(profiles.findById(id)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.cashout(JSON.readTree("{\"amount\":10}")))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    when(profiles.findById(id)).thenReturn(Optional.of(RiderProfile.open(id, NOW)));
    assertThatThrownBy(() -> service.cashout(JSON.readTree("{\"amount\":10}")))
        .hasMessage(RiderRules.PAYOUT_SAVE);
    when(profiles.findById(id)).thenReturn(Optional.of(profile));
    profile.apply(draft("bank"), NOW);
    RiderWallet wallet = RiderWallet.open(id, NOW);
    wallet.add(35, NOW);
    when(rows.lock(id)).thenReturn(Optional.of(wallet));
    RiderWalletService.Cashout bank = service.cashout(JSON.readTree("{\"amount\":20}"));
    assertThat(bank.amount()).isEqualTo("20.00");
    assertThat(bank.balance()).isEqualTo("15.00");
    assertThat(bank.status()).isEqualTo("requested");
    assertThat(bank.payoutKind()).isEqualTo("bank");
    assertThat(bank.accountNumber()).isEqualTo("123456789012");
    assertThat(bank.upiId()).isNull();
    assertThat(bank.accountHolder()).isEqualTo("Asha Rao");
    assertThat(bank.ifsc()).isEqualTo("HDFC0001234");
    profile.apply(draft("upi"), NOW);
    wallet.add(20, NOW);
    RiderWalletService.Cashout upi = service.cashout(null);
    assertThat(upi.payoutKind()).isEqualTo("upi");
    assertThat(upi.upiId()).isEqualTo("asha@okaxis");
    assertThat(upi.accountNumber()).isNull();
    CurrentPrincipal.set(new Principal(id, AccountKind.ADMIN, null));
    when(cashouts.findByStatusOrderByCreatedAtAscIdAsc("requested")).thenReturn(List.of());
    assertThat(service.queue().cashouts()).isEmpty();
    RiderCashout row = RiderCashout.request(id, 20, "upi", null, null, null, "asha@okaxis", NOW);
    when(cashouts.findByStatusOrderByCreatedAtAscIdAsc("requested")).thenReturn(List.of(row));
    RiderWalletService.CashoutRow listed = service.queue().cashouts().get(0);
    assertThat(listed.createdAt()).isEqualTo(NOW);
    assertThat(listed.accountId()).isEqualTo(id);
    assertThat(listed.upiId()).isEqualTo("asha@okaxis");
    when(cashouts.lock(row.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.decide(row.getId(), JSON.readTree("{\"decision\":\"paid\"}")))
        .hasMessage("Cash-out was not found");
    when(cashouts.lock(row.getId())).thenReturn(Optional.of(row));
    RiderWalletService.CashoutDecision paid =
        service.decide(row.getId(), JSON.readTree("{\"decision\":\"paid\"}"));
    assertThat(paid.status()).isEqualTo("paid");
    assertThat(paid.amount()).isEqualTo("20.00");
    RiderCashout open =
        RiderCashout.request(id, 10, "bank", "Asha Rao", "123456789012", "HDFC0001234", null, NOW);
    when(cashouts.lock(open.getId())).thenReturn(Optional.of(open));
    when(rows.lock(id)).thenReturn(Optional.of(wallet));
    int before = wallet.getBalance();
    assertThat(service.decide(open.getId(), JSON.readTree("{\"decision\":\"rejected\"}")).status())
        .isEqualTo("rejected");
    assertThat(wallet.getBalance()).isEqualTo(before + 10);
    CurrentPrincipal.set(new Principal(id, AccountKind.RIDER, null));
    assertThatThrownBy(() -> service.queue())
        .satisfies(
            thrown ->
                assertThat(((ApiException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  private static in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft draft(String kind) {
    boolean bank = "bank".equals(kind);
    return new in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft(
        null,
        "Asha",
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        kind,
        bank ? "Asha Rao" : null,
        bank ? "123456789012" : null,
        bank ? "HDFC0001234" : null,
        bank ? null : "asha@okaxis",
        true,
        "approved",
        false,
        List.of(),
        List.of());
  }
}
