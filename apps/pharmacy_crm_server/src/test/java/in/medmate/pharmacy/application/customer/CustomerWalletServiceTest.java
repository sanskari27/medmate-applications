package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.customer.WalletRules;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.customer.WalletEntryRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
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
import org.junit.jupiter.api.Test;

class CustomerWalletServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final WalletAccountRepository wallets = mock(WalletAccountRepository.class);
  private final WalletEntryRepository entries = mock(WalletEntryRepository.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final CustomerWalletService service =
      new CustomerWalletService(accounts, wallets, entries, clock);
  private final UUID accountId = UUID.randomUUID();

  @AfterEach
  void tearDown() {
    CurrentPrincipal.clear();
  }

  @Test
  void getOpensAWalletAndReferralAttachesOnce() throws Exception {
    customer();
    when(wallets.existsById(accountId)).thenReturn(false, false, true);
    when(wallets.findById(accountId))
        .thenReturn(Optional.of(WalletAccount.open(accountId, "ZZZZZZZZ", NOW)));
    when(wallets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    var opened = service.get();
    assertThat(opened.wallet().balance()).isZero();
    assertThat(opened.wallet().referralCode()).hasSize(8);
    assertThat(opened.wallet().referrerCode()).isNull();

    WalletAccount mine = WalletAccount.open(accountId, opened.wallet().referralCode(), NOW);
    UUID ownerId = UUID.randomUUID();
    WalletAccount owner = WalletAccount.open(ownerId, "AB23CD45", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(mine));
    when(wallets.findByReferralCode("AB23CD45")).thenReturn(Optional.of(owner));
    when(entries.existsByCustomerIdAndKind(accountId, "order")).thenReturn(false);
    when(wallets.attach(accountId, ownerId)).thenReturn(1);
    WalletAccount linked = WalletAccount.open(accountId, mine.getReferralCode(), NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(mine), Optional.of(linked));
    when(wallets.findById(ownerId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"missing\"}")))
        .hasMessage(WalletRules.CODE);
    when(wallets.findByReferralCode("AB23CD45")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"AB23CD45\"}")))
        .hasMessage(WalletRules.MISSING);
    when(wallets.findByReferralCode(mine.getReferralCode())).thenReturn(Optional.of(mine));
    assertThatThrownBy(
            () -> service.refer(JSON.readTree("{\"code\":\"" + mine.getReferralCode() + "\"}")))
        .hasMessage(WalletRules.OWN);
  }

  @Test
  void referralOutcomes() throws Exception {
    customer();
    when(wallets.existsById(any())).thenReturn(true);
    WalletAccount mine = WalletAccount.open(accountId, "ZZZZZZZZ", NOW);
    UUID ownerId = UUID.randomUUID();
    WalletAccount owner = WalletAccount.open(ownerId, "AB23CD45", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(mine));
    when(wallets.findByReferralCode("AB23CD45")).thenReturn(Optional.of(owner));
    when(entries.existsByCustomerIdAndKind(accountId, "order")).thenReturn(false);
    mine.add(0);
    WalletAccount already = WalletAccount.open(accountId, "ZZZZZZZZ", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(refer(already, ownerId)));
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"AB23CD45\"}")))
        .hasMessage(WalletRules.ALREADY);

    when(wallets.findById(accountId)).thenReturn(Optional.of(mine));
    when(entries.existsByCustomerIdAndKind(accountId, "order")).thenReturn(true);
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"AB23CD45\"}")))
        .hasMessage(WalletRules.ORDERED);

    when(entries.existsByCustomerIdAndKind(accountId, "order")).thenReturn(false);
    WalletAccount mutual = WalletAccount.open(ownerId, "AB23CD45", NOW);
    when(wallets.findByReferralCode("AB23CD45")).thenReturn(Optional.of(refer(mutual, accountId)));
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"AB23CD45\"}")))
        .hasMessage(WalletRules.MUTUAL);

    WalletAccount clean = WalletAccount.open(ownerId, "AB23CD45", NOW);
    when(wallets.findByReferralCode("AB23CD45")).thenReturn(Optional.of(clean));
    when(wallets.attach(accountId, ownerId)).thenReturn(0);
    assertThatThrownBy(() -> service.refer(JSON.readTree("{\"code\":\"AB23CD45\"}")))
        .hasMessage(WalletRules.ALREADY);

    WalletAccount saved = refer(WalletAccount.open(accountId, "ZZZZZZZZ", NOW), ownerId);
    when(wallets.findById(accountId)).thenReturn(Optional.of(saved));
    when(wallets.findById(ownerId)).thenReturn(Optional.empty());
    assertThat(service.get().wallet().referrerCode()).isNull();

    when(wallets.attach(accountId, ownerId)).thenReturn(1);
    when(wallets.findById(accountId)).thenReturn(Optional.of(mine), Optional.of(saved));
    when(wallets.findById(ownerId)).thenReturn(Optional.of(clean));
    var linked = service.refer(JSON.readTree("{\"code\":\"ab23cd45\"}"));
    assertThat(linked.wallet().referrerCode()).isEqualTo("AB23CD45");
  }

  @Test
  void aTakenCodeIsReplacedAndEndlessCollisionsFail() {
    customer();
    WalletAccount opened = WalletAccount.open(accountId, "AB23CD45", NOW);
    when(wallets.existsById(accountId)).thenReturn(false, false, true);
    when(wallets.findById(accountId)).thenReturn(Optional.of(opened));
    assertThat(service.get().wallet().referralCode()).isEqualTo("AB23CD45");
    verify(wallets, times(2)).openIfMissing(any(), any(), any());

    when(wallets.existsById(accountId)).thenReturn(false);
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage("Referral code was not allocated");
  }

  @Test
  void theFirstDeliveryAlsoPaysTheReferral() {
    UUID friendId = UUID.randomUUID();
    WalletAccount mine = refer(WalletAccount.open(accountId, "AB23CD45", NOW), friendId);
    WalletAccount friend = WalletAccount.open(friendId, "ZZZZZZZZ", NOW);
    open(accountId, mine);
    open(friendId, friend);
    service.reward(accountId, UUID.randomUUID(), true);
    assertThat(mine.getBalance()).isEqualTo(WalletRules.ORDER + WalletRules.REFERRAL);
    assertThat(friend.getBalance()).isEqualTo(WalletRules.REFERRAL);
    when(entries.existsByCustomerIdAndKind(accountId, "order")).thenReturn(true);
    service.reward(accountId, UUID.randomUUID(), true);
    assertThat(mine.getBalance()).isEqualTo(2 * WalletRules.ORDER + WalletRules.REFERRAL);
    assertThat(friend.getBalance()).isEqualTo(WalletRules.REFERRAL);

    WalletAccount alone = WalletAccount.open(friendId, "ZZZZZZZZ", NOW);
    open(friendId, alone);
    service.reward(friendId, UUID.randomUUID(), true);
    assertThat(alone.getBalance()).isEqualTo(WalletRules.ORDER);
    service.refund(friendId, UUID.randomUUID(), 40);
    assertThat(alone.getBalance()).isEqualTo(WalletRules.ORDER + 40);
    assertThatThrownBy(() -> service.reward(UUID.randomUUID(), UUID.randomUUID(), true))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Wallet credit needs an account");
    CurrentPrincipal.set(new Principal(accountId, AccountKind.RIDER, null));
    assertThatThrownBy(() -> service.get()).isInstanceOf(ApiException.class);
  }

  @Test
  void debitSpendsUpToTheBalance() {
    assertThat(service.debit(accountId, 0)).isZero();
    assertThatThrownBy(() -> service.debit(accountId, 5))
        .isInstanceOf(IllegalArgumentException.class);
    WalletAccount wallet = WalletAccount.open(accountId, "AB23CD45", NOW);
    open(accountId, wallet);
    assertThat(service.debit(accountId, 5)).isZero();
    wallet.add(8);
    assertThat(service.debit(accountId, 5)).isEqualTo(5);
    assertThat(service.debit(accountId, 10)).isEqualTo(3);
  }

  private void open(UUID id, WalletAccount wallet) {
    when(accounts.existsByIdAndAccountType(id, "customer")).thenReturn(true);
    when(wallets.existsById(id)).thenReturn(true);
    when(wallets.lock(id)).thenReturn(Optional.of(wallet));
  }

  private static WalletAccount refer(WalletAccount wallet, UUID referredBy) {
    try {
      var field = WalletAccount.class.getDeclaredField("referredBy");
      field.setAccessible(true);
      field.set(wallet, referredBy);
      return wallet;
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }

  private void customer() {
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.CUSTOMER, null, false, false, null, List.of(), List.of()));
  }
}
