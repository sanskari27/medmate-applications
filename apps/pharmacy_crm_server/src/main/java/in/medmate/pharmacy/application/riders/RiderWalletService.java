package in.medmate.pharmacy.application.riders;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.application.riders.ports.RiderEarnings;
import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.riders.RiderBankChange;
import in.medmate.pharmacy.domain.riders.RiderBonusStage;
import in.medmate.pharmacy.domain.riders.RiderCashout;
import in.medmate.pharmacy.domain.riders.RiderProfile;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderTexts;
import in.medmate.pharmacy.domain.riders.RiderTexts.Text;
import in.medmate.pharmacy.domain.riders.RiderWallet;
import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import in.medmate.pharmacy.persistence.riders.RiderBankChangeRepository;
import in.medmate.pharmacy.persistence.riders.RiderBonusStageRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashoutRepository;
import in.medmate.pharmacy.persistence.riders.RiderProfileRepository;
import in.medmate.pharmacy.persistence.riders.RiderWalletEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderWalletService implements RiderEarnings {

  public record Wallet(String balance) {}

  /**
   * The fields from {@code status} on describe the cash-out of the entry as it is now, and are null
   * for pay and bonus.
   *
   * @param kind {@code earn}, {@code bonus}, {@code cashout} or {@code cashout_failed}
   * @param reason why a cash-out was not paid
   * @param title and {@code text} are the same words as in the message on the phone
   */
  public record Entry(
      UUID id,
      String amount,
      String kind,
      UUID orderId,
      UUID cashoutId,
      Instant createdAt,
      String status,
      String reference,
      LocalDate paidOn,
      String reason,
      String title,
      String text) {}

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

  private final RiderWallets wallets;
  private final RiderCash cash;
  private final RiderWalletEntryRepository entries;
  private final RiderCashoutRepository cashouts;
  private final RiderProfileRepository profiles;
  private final RiderBonusStageRepository stages;
  private final RiderBankChangeRepository changes;
  private final RiderBankHold hold;
  private final AppClock clock;

  public RiderWalletService(
      RiderWallets wallets,
      RiderCash cash,
      RiderWalletEntryRepository entries,
      RiderCashoutRepository cashouts,
      RiderProfileRepository profiles,
      RiderBonusStageRepository stages,
      RiderBankChangeRepository changes,
      RiderBankHold hold,
      AppClock clock) {
    this.wallets = wallets;
    this.cash = cash;
    this.entries = entries;
    this.cashouts = cashouts;
    this.profiles = profiles;
    this.stages = stages;
    this.changes = changes;
    this.hold = hold;
    this.clock = clock;
  }

  @Transactional
  public Wallet view() {
    return new Wallet(RiderRules.rupees(wallets.lock(rider()).getBalance()));
  }

  @Transactional
  public Ledger ledger() {
    UUID accountId = rider();
    List<RiderWalletEntry> found = entries.findByAccountIdOrderByCreatedAtDescIdDesc(accountId);
    Map<UUID, RiderCashout> asked = new HashMap<>();
    cashouts
        .findAllById(
            found.stream()
                .map(RiderWalletEntry::getCashoutId)
                .filter(Objects::nonNull)
                .distinct()
                .toList())
        .forEach(row -> asked.put(row.getId(), row));
    List<Entry> rows = found.stream().map(entry -> entry(entry, asked)).toList();
    return new Ledger(rows);
  }

  private Entry entry(RiderWalletEntry entry, Map<UUID, RiderCashout> asked) {
    RiderCashout row = asked.get(entry.getCashoutId());
    Text text = row == null ? null : RiderTexts.cashout(row, clock.zone());
    return new Entry(
        entry.getId(),
        RiderRules.rupees(entry.getAmount()),
        entry.getKind(),
        entry.getOrderId(),
        entry.getCashoutId(),
        entry.getCreatedAt(),
        row == null ? null : row.getStatus(),
        row == null ? null : row.getReference(),
        row == null ? null : row.getPaidOn(),
        row == null || row.getReasonCode() == null || !RiderCashout.REJECTED.equals(row.getStatus())
            ? null
            : ReasonCodes.told(ReasonCodes.CASHOUT_REJECT, row.getReasonCode()),
        text == null ? null : text.title(),
        text == null ? null : text.body());
  }

  @Transactional
  public Cashout cashout(JsonNode body) {
    UUID accountId = rider();
    // The lock keeps the details and their hold together while the rider saves new ones.
    RiderProfile profile = profiles.lock(accountId).orElse(null);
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
    RiderWallet wallet = wallets.lock(accountId);
    int amount =
        RiderHttp.get(
            () ->
                RiderRules.cashoutAmount(body, wallet.getBalance(), cash.sums(accountId).total()));
    Instant now = clock.instant();
    RiderCashout row =
        RiderCashout.request(
            accountId,
            amount,
            profile.bank(),
            hold.waiting(accountId).map(RiderBankChange::getId).orElse(null),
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
    RiderWallet wallet = wallets.lock(accountId);
    entries.save(RiderWalletEntry.earn(accountId, orderId, rupees, clock.instant()));
    wallet.add(rupees, clock.instant());
  }

  @Override
  @Transactional
  public void creditBonus(UUID accountId, UUID orderId, int deliveredToday) {
    int rupees = stages.findById(deliveredToday).map(RiderBonusStage::getBonusRupees).orElse(0);
    if (rupees <= 0) {
      return;
    }
    RiderWallet wallet = wallets.lock(accountId);
    entries.save(RiderWalletEntry.bonus(accountId, orderId, rupees, clock.instant()));
    wallet.add(rupees, clock.instant());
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
}
