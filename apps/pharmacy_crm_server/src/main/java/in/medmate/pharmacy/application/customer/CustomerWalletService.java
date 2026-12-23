package in.medmate.pharmacy.application.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.customer.ports.CustomerWallet;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.WalletAccount;
import in.medmate.pharmacy.domain.customer.WalletEntry;
import in.medmate.pharmacy.domain.customer.WalletRules;
import in.medmate.pharmacy.domain.customer.WalletRules.Link;
import in.medmate.pharmacy.domain.customer.WalletRules.Snapshot;
import in.medmate.pharmacy.persistence.customer.WalletAccountRepository;
import in.medmate.pharmacy.persistence.customer.WalletEntryRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.security.SecureRandom;
import java.util.Random;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerWalletService implements CustomerWallet {

  private static final String ACCOUNT = "Wallet credit needs an account";

  private final AccountRepository accounts;
  private final WalletAccountRepository wallets;
  private final WalletEntryRepository entries;
  private final AppClock clock;
  private final Random random = new SecureRandom();

  public CustomerWalletService(
      AccountRepository accounts,
      WalletAccountRepository wallets,
      WalletEntryRepository entries,
      AppClock clock) {
    this.accounts = accounts;
    this.wallets = wallets;
    this.entries = entries;
    this.clock = clock;
  }

  @Transactional
  public WalletBody get() {
    WalletAccount wallet = open(customer());
    return new WalletBody(view(wallet));
  }

  @Transactional
  public WalletBody refer(JsonNode body) {
    UUID accountId = customer();
    String code =
        CustomerBodies.check(
            () -> WalletRules.referral(CustomerBodies.fields(body, WalletRules.CODE).get("code")));
    WalletAccount mine = open(accountId);
    WalletAccount owner = wallets.findByReferralCode(code).orElse(null);
    Link link =
        WalletRules.judge(
            new Snapshot(mine.getCustomerId(), mine.getReferredBy()),
            owner == null ? null : new Snapshot(owner.getCustomerId(), owner.getReferredBy()),
            entries.existsByCustomerIdAndKind(accountId, "order"));
    switch (link) {
      case MISSING -> throw ApiException.notFound(WalletRules.MISSING);
      case OWN -> throw ApiException.badRequest(WalletRules.OWN);
      case ALREADY -> throw ApiException.conflict(WalletRules.ALREADY);
      case ORDERED -> throw ApiException.badRequest(WalletRules.ORDERED);
      case MUTUAL -> throw ApiException.badRequest(WalletRules.MUTUAL);
      case OK -> {}
    }
    if (wallets.attach(accountId, owner.getCustomerId()) == 0) {
      throw ApiException.conflict(WalletRules.ALREADY);
    }
    WalletAccount saved = wallets.findById(accountId).orElseThrow();
    return new WalletBody(view(saved));
  }

  @Override
  @Transactional
  public void reward(UUID accountId, UUID orderId, boolean earnsReferral) {
    WalletAccount wallet = locked(accountId);
    boolean first = !entries.existsByCustomerIdAndKind(accountId, "order");
    credit(wallet, "order", WalletRules.ORDER, orderId);
    if (first && earnsReferral && wallet.getReferredBy() != null) {
      credit(wallet, "referral", WalletRules.REFERRAL, orderId);
      credit(locked(wallet.getReferredBy()), "referral", WalletRules.REFERRAL, orderId);
    }
  }

  @Override
  @Transactional
  public void refund(UUID accountId, UUID orderId, int amount) {
    credit(locked(accountId), "refund", amount, orderId);
  }

  @Override
  @Transactional
  public int debit(UUID accountId, int amount) {
    if (amount < 1) {
      return 0;
    }
    WalletAccount wallet = locked(accountId);
    int taken = Math.min(wallet.getBalance(), amount);
    if (taken < 1) {
      return 0;
    }
    wallet.add(-taken);
    wallets.save(wallet);
    entries.save(WalletEntry.payment(accountId, -taken, clock.instant()));
    return taken;
  }

  private void credit(WalletAccount wallet, String kind, int amount, UUID orderId) {
    wallet.add(amount);
    wallets.save(wallet);
    entries.save(
        WalletEntry.credit(wallet.getCustomerId(), kind, amount, orderId, clock.instant()));
  }

  /** The row must not be read before the lock, or the old balance is used. */
  private WalletAccount locked(UUID accountId) {
    if (!accounts.existsByIdAndAccountType(accountId, "customer")) {
      throw new IllegalArgumentException(ACCOUNT);
    }
    allocate(accountId);
    return wallets.lock(accountId).orElseThrow();
  }

  public record WalletView(int balance, String referralCode, String referrerCode) {}

  public record WalletBody(WalletView wallet) {}

  private WalletView view(WalletAccount wallet) {
    String referrer = null;
    if (wallet.getReferredBy() != null) {
      referrer =
          wallets.findById(wallet.getReferredBy()).map(WalletAccount::getReferralCode).orElse(null);
    }
    return new WalletView(wallet.getBalance(), wallet.getReferralCode(), referrer);
  }

  private WalletAccount open(UUID accountId) {
    allocate(accountId);
    return wallets.findById(accountId).orElseThrow();
  }

  /** The insert skips a taken code or an existing wallet instead of failing the transaction. */
  private void allocate(UUID accountId) {
    for (int attempt = 0; attempt < 8; attempt++) {
      if (wallets.existsById(accountId)) {
        return;
      }
      wallets.openIfMissing(accountId, WalletRules.code(random), clock.instant());
    }
    throw ApiException.internalError("Referral code was not allocated");
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }
}
