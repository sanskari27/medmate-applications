package in.medmate.pharmacy.application.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.customer.WalletRules;
import in.medmate.pharmacy.domain.identity.Account;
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
import org.springframework.dao.DataIntegrityViolationException;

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
    when(wallets.findById(accountId)).thenReturn(Optional.empty());
    when(wallets.existsByReferralCode(any())).thenReturn(true, false);
    when(wallets.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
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
  void openRetriesACollidingCode() {
    customer();
    when(wallets.findById(accountId)).thenReturn(Optional.empty());
    when(wallets.existsByReferralCode(any())).thenReturn(false);
    when(wallets.saveAndFlush(any()))
        .thenThrow(new DataIntegrityViolationException("code"))
        .thenAnswer(invocation -> invocation.getArgument(0));
    assertThat(service.get().wallet().referralCode()).hasSize(8);

    WalletAccount raced = WalletAccount.open(accountId, "AB23CD45", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.empty(), Optional.of(raced));
    when(wallets.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("row"));
    assertThat(service.get().wallet().referralCode()).isEqualTo("AB23CD45");

    when(wallets.findById(accountId)).thenReturn(Optional.of(raced));
    assertThat(service.get().wallet().balance()).isZero();

    when(wallets.findById(accountId)).thenReturn(Optional.empty());
    when(wallets.existsByReferralCode(any())).thenReturn(true);
    assertThatThrownBy(() -> service.get())
        .isInstanceOf(ApiException.class)
        .hasMessage("Referral code was not allocated");
  }

  @Test
  void creditGrantsOrderAndReferralAmounts() {
    Account customer = new Account(accountId, "+919800011122", "customer", null, NOW);
    Account pharmacy = new Account(UUID.randomUUID(), "+919800011123", "pharmacy", null, NOW);
    when(accounts.findById(accountId)).thenReturn(Optional.of(customer));
    when(accounts.findById(pharmacy.getId())).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(UUID.fromString("00000000-0000-0000-0000-000000000000")))
        .thenReturn(Optional.empty());
    WalletAccount wallet = WalletAccount.open(accountId, "AB23CD45", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(wallet));
    when(wallets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(entries.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    service.credit(accountId, "order", 15);
    assertThat(wallet.getBalance()).isEqualTo(15);
    service.credit(accountId, "referral", 100);
    assertThat(wallet.getBalance()).isEqualTo(115);
    assertThatThrownBy(() -> service.credit(accountId, "payment", -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.credit(pharmacy.getId(), "order", 15))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Wallet credit needs an account");
    assertThatThrownBy(
            () ->
                service.credit(
                    UUID.fromString("00000000-0000-0000-0000-000000000000"), "order", 15))
        .isInstanceOf(IllegalArgumentException.class);
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.RIDER, null, false, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.get()).isInstanceOf(ApiException.class);
  }

  @Test
  void debitSpendsUpToTheBalance() {
    assertThat(service.debit(accountId, 0)).isZero();
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.debit(accountId, 5))
        .isInstanceOf(IllegalArgumentException.class);
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919000000000", "rider", null, NOW)));
    assertThatThrownBy(() -> service.debit(accountId, 5))
        .isInstanceOf(IllegalArgumentException.class);
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "+919000000000", "customer", null, NOW)));
    WalletAccount wallet = WalletAccount.open(accountId, "AB23CD45", NOW);
    when(wallets.findById(accountId)).thenReturn(Optional.of(wallet));
    when(wallets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(entries.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    assertThat(service.debit(accountId, 5)).isZero();
    wallet.add(8);
    assertThat(service.debit(accountId, 5)).isEqualTo(5);
    assertThat(service.debit(accountId, 10)).isEqualTo(3);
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
