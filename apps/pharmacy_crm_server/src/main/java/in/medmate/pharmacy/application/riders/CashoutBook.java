package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The end of a cash-out that was not paid, or not in the end. The money returns to the wallet. */
@Component
class CashoutBook {

  private final RiderCashoutRepository cashouts;
  private final RiderWalletEntryRepository entries;
  private final RiderWallets wallets;
  private final RiderNews news;
  private final AppClock clock;

  CashoutBook(
      RiderCashoutRepository cashouts,
      RiderWalletEntryRepository entries,
      RiderWallets wallets,
      RiderNews news,
      AppClock clock) {
    this.cashouts = cashouts;
    this.entries = entries;
    this.wallets = wallets;
    this.news = news;
    this.clock = clock;
  }

  /** Before anything about it is read. Two people who decide about it come one after the other. */
  RiderCashout lock(UUID id) {
    return cashouts.lock(id).orElseThrow(() -> ApiException.notFound("Cash-out was not found"));
  }

  AuditEntry reject(RiderCashout row, UUID by, String code, String note) {
    String before = row.getStatus();
    RiderWallet wallet = wallets.lock(row.getAccountId());
    // Taken after the lock, so that the entries are in the order of the balance.
    Instant now = clock.instant();
    row.reject(by, code, note, now);
    wallet.add(row.getAmount(), now);
    entries.save(RiderWalletEntry.cashout(row.getAccountId(), row.getId(), row.getAmount(), now));
    news.cashout(row);
    return AuditEntry.of("cashout.reject", "cashout", row.getId())
        .change("status", before, row.getStatus())
        .reason(code, note);
  }

  /**
   * @param approvalId needed when {@link RiderCashout#failing} gives a reason
   */
  AuditEntry fail(RiderCashout row, UUID by, String code, String note, UUID approvalId) {
    String before = row.getStatus();
    RiderWallet wallet = wallets.lock(row.getAccountId());
    Instant now = clock.instant();
    row.fail(by, code, note, approvalId, now);
    wallet.add(row.getAmount(), now);
    entries.save(RiderWalletEntry.returned(row.getAccountId(), row.getId(), row.getAmount(), now));
    news.cashout(row);
    return AuditEntry.of(CashoutFailedApproval.TYPE, "cashout", row.getId())
        .change("status", before, row.getStatus())
        .change("amount", null, row.getAmount())
        .reason(code, note);
  }
}
