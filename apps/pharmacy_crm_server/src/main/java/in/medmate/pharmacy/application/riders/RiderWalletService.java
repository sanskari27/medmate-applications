package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderWalletService implements RiderEarnings {

  public record Wallet(String balance) {}

  public record Entry(
      UUID id, String amount, String kind, UUID orderId, UUID cashoutId, Instant createdAt) {}

  public record Ledger(List<Entry> entries) {}

  public record Cashout(
      UUID id,
      String amount,
      String balance,
      String status,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId) {}

  public record CashoutRow(
      UUID id,
      UUID accountId,
      String amount,
      String status,
      String payoutKind,
      String accountHolder,
      String accountNumber,
      String ifsc,
      String upiId,
      Instant createdAt) {}

  public record CashoutList(List<CashoutRow> cashouts) {}

  public record CashoutDecision(UUID id, String amount, String status) {}

  private final RiderWalletRepository wallets;
  private final RiderWalletEntryRepository entries;
  private final RiderCashoutRepository cashouts;
  private final RiderProfileRepository profiles;
  private final AppClock clock;

  public RiderWalletService(
      RiderWalletRepository wallets,
      RiderWalletEntryRepository entries,
      RiderCashoutRepository cashouts,
      RiderProfileRepository profiles,
      AppClock clock) {
    this.wallets = wallets;
    this.entries = entries;
    this.cashouts = cashouts;
    this.profiles = profiles;
    this.clock = clock;
  }

  @Transactional
  public Wallet view() {
    return new Wallet(RiderRules.rupees(ensure(rider()).getBalance()));
  }

  @Transactional
  public Ledger ledger() {
    UUID accountId = rider();
    ensure(accountId);
    List<Entry> rows = new ArrayList<>();
    for (RiderWalletEntry entry : entries.findByAccountIdOrderByCreatedAtDescIdDesc(accountId)) {
      rows.add(
          new Entry(
              entry.getId(),
              RiderRules.rupees(entry.getAmount()),
              entry.getKind(),
              entry.getOrderId(),
              entry.getCashoutId(),
              entry.getCreatedAt()));
    }
    return new Ledger(rows);
  }

  @Transactional
  public Cashout cashout(JsonNode body) {
    UUID accountId = rider();
    RiderProfile profile = profiles.findById(accountId).orElse(null);
    RiderHttp.get(
        () -> {
          RiderRules.payoutReady(
              profile == null ? null : profile.getPayoutKind(),
              profile != null && profile.isPayoutAccepted(),
              profile == null ? null : profile.getAccountHolder(),
              profile == null ? null : profile.getAccountNumber(),
              profile == null ? null : profile.getIfsc(),
              profile == null ? null : profile.getUpiId());
          return Boolean.TRUE;
        });
    RiderWallet wallet = locked(accountId);
    int amount = RiderHttp.get(() -> RiderRules.cashoutAmount(body, wallet.getBalance()));
    Instant now = clock.instant();
    RiderCashout row =
        RiderCashout.request(
            accountId,
            amount,
            profile.getPayoutKind(),
            "bank".equals(profile.getPayoutKind()) ? profile.getAccountHolder() : null,
            "bank".equals(profile.getPayoutKind()) ? profile.getAccountNumber() : null,
            "bank".equals(profile.getPayoutKind()) ? profile.getIfsc() : null,
            "upi".equals(profile.getPayoutKind()) ? profile.getUpiId() : null,
            now);
    wallet.add(-amount, now);
    cashouts.save(row);
    entries.save(RiderWalletEntry.cashout(accountId, row.getId(), -amount, now));
    return new Cashout(
        row.getId(),
        RiderRules.rupees(row.getAmount()),
        RiderRules.rupees(wallet.getBalance()),
        row.getStatus(),
        row.getPayoutKind(),
        row.getAccountHolder(),
        row.getAccountNumber(),
        row.getIfsc(),
        row.getUpiId());
  }

  @Override
  @Transactional
  public void creditEarn(UUID accountId, UUID orderId, int rupees) {
    if (accountId == null || orderId == null || rupees <= 0) {
      return;
    }
    if (entries.existsByAccountIdAndOrderId(accountId, orderId)) {
      return;
    }
    RiderWallet wallet = locked(accountId);
    entries.save(RiderWalletEntry.earn(accountId, orderId, rupees, clock.instant()));
    wallet.add(rupees, clock.instant());
  }

  @Transactional(readOnly = true)
  public CashoutList queue() {
    compliance();
    List<CashoutRow> rows = new ArrayList<>();
    for (RiderCashout row : cashouts.findByStatusOrderByCreatedAtAscIdAsc("requested")) {
      rows.add(row(row));
    }
    return new CashoutList(rows);
  }

  @Transactional
  public CashoutDecision decide(UUID id, JsonNode body) {
    Principal actor = compliance();
    RiderCashout row =
        cashouts.findById(id).orElseThrow(() -> ApiException.notFound("Cash-out was not found"));
    String next =
        RiderHttp.get(() -> RiderRules.cashout(row.getStatus(), RiderRules.text(body, "decision")));
    Instant now = clock.instant();
    row.decide(next, actor.accountId(), now);
    if ("rejected".equals(next)) {
      RiderWallet wallet = locked(row.getAccountId());
      wallet.add(row.getAmount(), now);
      entries.save(RiderWalletEntry.cashout(row.getAccountId(), row.getId(), row.getAmount(), now));
    }
    return new CashoutDecision(row.getId(), RiderRules.rupees(row.getAmount()), row.getStatus());
  }

  private CashoutRow row(RiderCashout row) {
    return new CashoutRow(
        row.getId(),
        row.getAccountId(),
        RiderRules.rupees(row.getAmount()),
        row.getStatus(),
        row.getPayoutKind(),
        row.getAccountHolder(),
        row.getAccountNumber(),
        row.getIfsc(),
        row.getUpiId(),
        row.getCreatedAt());
  }

  private RiderWallet ensure(UUID accountId) {
    return wallets.findById(accountId).orElseGet(() -> insert(accountId));
  }

  private RiderWallet insert(UUID accountId) {
    try {
      return wallets.saveAndFlush(RiderWallet.open(accountId, clock.instant()));
    } catch (DataIntegrityViolationException ex) {
      return wallets.findById(accountId).orElseThrow(() -> ex);
    }
  }

  private RiderWallet locked(UUID accountId) {
    ensure(accountId);
    return wallets
        .lock(accountId)
        .orElseThrow(() -> ApiException.internalError("Wallet could not be opened"));
  }

  private static UUID rider() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.rider(actor, RiderRules.RIDER_ACCESS);
          return Boolean.TRUE;
        });
    return actor.accountId();
  }

  private static Principal compliance() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.get(
        () -> {
          RiderRules.compliance(actor);
          return Boolean.TRUE;
        });
    return actor;
  }
}
