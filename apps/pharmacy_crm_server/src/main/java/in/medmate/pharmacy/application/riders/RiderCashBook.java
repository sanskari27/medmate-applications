package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.application.riders.ports.RiderCash;
import in.medmate.pharmacy.domain.approvals.ApprovalRules;
import in.medmate.pharmacy.domain.approvals.UsedReference;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.riders.RiderCashEntry;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.persistence.approvals.UsedReferenceRepository;
import in.medmate.pharmacy.persistence.riders.RiderCashEntryRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The entries of one rider. Lock the rider first and read after that, because every sum here
 * decides about the next entry.
 */
@Component
class RiderCashBook implements RiderCash {

  static final String TAKEN =
      "This reference was used before, for a deposit, a cash-out or a payment to a pharmacy. One"
          + " transfer is recorded once.";

  private final RiderCashEntryRepository entries;
  private final UsedReferenceRepository references;
  private final RiderWallets wallets;
  private final RiderNews news;
  private final AppClock clock;

  RiderCashBook(
      RiderCashEntryRepository entries,
      UsedReferenceRepository references,
      RiderWallets wallets,
      RiderNews news,
      AppClock clock) {
    this.entries = entries;
    this.references = references;
    this.wallets = wallets;
    this.news = news;
    this.clock = clock;
  }

  void lock(UUID accountId) {
    wallets.lock(accountId);
  }

  @Override
  @Transactional
  public void collect(UUID accountId, UUID orderId, BigDecimal amount) {
    // The credit of the customer can cover the whole order. Then no cash changed hands.
    if (amount.signum() == 0) {
      return;
    }
    lock(accountId);
    entries.save(RiderCashEntry.collected(accountId, orderId, amount, clock.instant()));
  }

  @Override
  @Transactional(readOnly = true)
  public Sums sums(UUID accountId) {
    RiderCashEntryRepository.Sums sums = entries.sums(accountId);
    return new Sums(sums.getHeld().setScale(2), sums.getOwed().setScale(2));
  }

  /** The sums at a moment in the past. */
  Sums before(UUID accountId, Instant moment) {
    RiderCashEntryRepository.Sums sums = entries.sumsBefore(accountId, moment);
    return new Sums(sums.getHeld().setScale(2), sums.getOwed().setScale(2));
  }

  /** Changes with everything that people record, and not with a new collection. */
  String recorded(UUID accountId) {
    RiderCashEntryRepository.Sums sums = entries.sums(accountId);
    return money(sums.getRecorded()) + " " + money(sums.getOwed());
  }

  /** Writes one entry, its row for the log and the message to the rider. */
  AuditEntry add(String action, RiderCashEntry entry, Sums before) {
    if (entry.getReferenceKey() != null && entry.getCorrectsId() == null) {
      claim(entry);
    }
    entries.saveAndFlush(entry);
    news.cash(entry.getAccountId(), entry.getId());
    AuditEntry audit =
        AuditEntry.of(action, "rider", entry.getAccountId())
            .reason(entry.getReasonCode(), entry.getNote());
    if (entry.getAmount().signum() != 0) {
      audit.change("held", before.held(), before.held().add(entry.getAmount()));
    }
    if (entry.getOwed().signum() != 0) {
      audit.change("owed", before.owed(), before.owed().add(entry.getOwed()));
    }
    if (entry.getMethod() != null) {
      audit.change("method", null, entry.getMethod());
    }
    if (entry.getReference() != null) {
      audit.change("reference", null, entry.getReference());
    }
    return audit;
  }

  /**
   * A deposit for the wrong rider is taken back and recorded for the right one, with the same
   * reference. So a reference is free again when nothing of its deposit is left.
   */
  private void claim(RiderCashEntry entry) {
    if (references.use(entry.getReferenceKey(), UsedReference.RIDER_CASH, entry.getId()) == 1) {
      return;
    }
    if (!onlyFor(entry.getReferenceKey(), null)) {
      throw ApiException.conflict(TAKEN);
    }
  }

  /**
   * True when no entry with this reference has money left, apart from the given one. It locks the
   * reference, so that two riders cannot both get it.
   */
  private boolean onlyFor(String key, UUID entryId) {
    if (!UsedReference.RIDER_CASH.equals(references.lock(key).orElseThrow())) {
      return false;
    }
    List<RiderCashEntry> all = entries.findByReferenceKey(key);
    return all.stream()
        .filter(row -> row.getCorrectsId() == null && !row.getId().equals(entryId))
        .allMatch(row -> left(row, all).signum() == 0);
  }

  /** What can still be taken back of an entry. */
  BigDecimal left(RiderCashEntry entry) {
    return left(entry, corrections(entry.getAccountId()));
  }

  List<RiderCashEntry> corrections(UUID accountId) {
    return entries.findByAccountIdAndKind(accountId, RiderCashEntry.CORRECTION);
  }

  List<RiderCashEntry> entries(List<UUID> ids) {
    return entries.findAllById(ids);
  }

  /** A correction that was itself taken back gives its part free again. */
  static BigDecimal left(RiderCashEntry entry, List<RiderCashEntry> corrections) {
    return corrections.stream()
        .filter(row -> entry.getId().equals(row.getCorrectsId()))
        .map(row -> left(row, corrections))
        .reduce(entry.size(), BigDecimal::subtract);
  }

  RiderCashEntry entry(UUID accountId, UUID id) {
    return entries
        .findByIdAndAccountId(id, accountId)
        .orElseThrow(() -> ApiException.notFound("Entry was not found"));
  }

  /** What a correction may be: at most what is left, and neither sum can fall below zero. */
  void check(RiderCashEntry wrong, BigDecimal amount) {
    if (RiderCashEntry.COLLECTED.equals(wrong.getKind())) {
      throw ApiException.badRequest(
          "The rider confirmed this amount at the door. It is not corrected here.");
    }
    BigDecimal left = left(wrong);
    if (!ApprovalRules.correctable(left, BigDecimal.ZERO, amount)) {
      throw ApiException.badRequest(
          "You can take back at most what is left of this entry, and that is "
              + ApprovalRules.rupees(left)
              + ".");
    }
    Sums now = sums(wrong.getAccountId());
    if (now.held().add(wrong.heldBack(amount)).signum() < 0) {
      throw ApiException.badRequest(
          "The rider holds only " + ApprovalRules.rupees(now.held()) + " now.");
    }
    if (now.owed().add(wrong.owedBack(amount)).signum() < 0) {
      throw ApiException.badRequest(
          "The rider owes only " + ApprovalRules.rupees(now.owed()) + " now.");
    }
    if (RiderCashEntry.CORRECTION.equals(wrong.getKind())
        && wrong.getReferenceKey() != null
        && !onlyFor(wrong.getReferenceKey(), root(wrong).getId())) {
      throw ApiException.conflict(
          "Another deposit was recorded with this reference since then. Take that one back first.");
    }
  }

  private RiderCashEntry root(RiderCashEntry entry) {
    return entry.getCorrectsId() == null
        ? entry
        : root(entry(entry.getAccountId(), entry.getCorrectsId()));
  }

  static BigDecimal amount(String raw, BigDecimal most, String high) {
    return RiderHttp.get(() -> RiderRules.handIn(raw, most, high));
  }

  static String money(BigDecimal amount) {
    return amount.setScale(2).toPlainString();
  }
}
