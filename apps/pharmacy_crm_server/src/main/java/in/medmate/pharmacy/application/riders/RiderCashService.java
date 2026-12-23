package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cash on delivery that riders hold until they hand it in. */
@Service
public class RiderCashService implements RiderCash {

  private final RiderCashEntryRepository entries;
  private final RiderWallets wallets;
  private final AccountRepository accounts;
  private final AppClock clock;

  public RiderCashService(
      RiderCashEntryRepository entries,
      RiderWallets wallets,
      AccountRepository accounts,
      AppClock clock) {
    this.entries = entries;
    this.wallets = wallets;
    this.accounts = accounts;
    this.clock = clock;
  }

  @Override
  @Transactional
  public void collect(UUID accountId, UUID orderId, BigDecimal amount) {
    wallets.lock(accountId);
    entries.save(RiderCashEntry.collected(accountId, orderId, amount, clock.instant()));
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal held(UUID accountId) {
    return entries.held(accountId).setScale(2);
  }

  @Transactional(readOnly = true)
  public Cash mine() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.run(() -> RiderRules.rider(actor, RiderRules.RIDER_ACCESS));
    List<Entry> rows = new ArrayList<>();
    for (RiderCashEntry entry :
        entries.findTop100ByAccountIdOrderByRecordedAtDescIdDesc(actor.accountId())) {
      rows.add(
          new Entry(
              entry.getId(),
              entry.getKind(),
              entry.getAmount().toPlainString(),
              entry.getOrderId(),
              entry.getRecordedAt()));
    }
    return new Cash(held(actor.accountId()).toPlainString(), rows);
  }

  @Transactional(readOnly = true)
  public Holdings holdings() {
    compliance();
    Map<UUID, BigDecimal> held = new HashMap<>();
    List<RiderCashEntryRepository.Holding> found = entries.holdings();
    found.forEach(row -> held.put(row.getAccountId(), row.getHeld()));
    Map<UUID, Account> riders = new HashMap<>();
    accounts.findAllById(held.keySet()).forEach(row -> riders.put(row.getId(), row));
    List<Holding> rows = new ArrayList<>();
    for (RiderCashEntryRepository.Holding row : found) {
      Account rider = riders.get(row.getAccountId());
      rows.add(
          new Holding(
              row.getAccountId(),
              rider.getDisplayName(),
              rider.getPhone(),
              row.getHeld().setScale(2).toPlainString()));
    }
    return new Holdings(rows);
  }

  @Transactional
  public Deposit deposit(UUID accountId, String idempotencyKey, JsonNode body) {
    Principal actor = compliance();
    if (!accounts.existsById(accountId)) {
      throw ApiException.notFound("Rider was not found");
    }
    String key = RiderHttp.get(() -> RiderRules.depositKey(idempotencyKey));
    wallets.lock(accountId);
    BigDecimal held = held(accountId);
    RiderCashEntry done = entries.findByAccountIdAndIdempotencyKey(accountId, key).orElse(null);
    if (done != null) {
      return new Deposit(
          accountId, done.getAmount().negate().toPlainString(), held.toPlainString());
    }
    BigDecimal amount = RiderHttp.get(() -> RiderRules.deposit(body, held));
    entries.save(
        RiderCashEntry.deposited(accountId, amount, key, actor.accountId(), clock.instant()));
    return new Deposit(accountId, amount.toPlainString(), held.subtract(amount).toPlainString());
  }

  private static Principal compliance() {
    Principal actor = CurrentPrincipal.require();
    RiderHttp.run(() -> RiderRules.compliance(actor));
    return actor;
  }

  public record Entry(UUID id, String kind, String amount, UUID orderId, Instant recordedAt) {}

  public record Cash(String held, List<Entry> entries) {}

  public record Holding(UUID accountId, String name, String phone, String held) {}

  public record Holdings(List<Holding> riders) {}

  public record Deposit(UUID accountId, String amount, String held) {}
}
