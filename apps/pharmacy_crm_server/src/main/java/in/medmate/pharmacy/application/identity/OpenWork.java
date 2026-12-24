package in.medmate.pharmacy.application.identity;

import in.medmate.pharmacy.application.support.SupportEvents;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.prep.PrepList;
import in.medmate.pharmacy.domain.support.SupportCase;
import in.medmate.pharmacy.domain.support.SupportRules;
import in.medmate.pharmacy.persistence.prep.PrepListRepository;
import in.medmate.pharmacy.persistence.support.SupportCaseRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/**
 * Everything that belongs to one person today: the support cases that the person took, and the
 * opening stock sheets, which only their owner can open.
 */
@Component
class OpenWork {

  public record Case(UUID id, String ticket, String subject) {}

  public record Sheet(UUID id, String name) {}

  public record Work(List<Case> cases, List<Sheet> sheets) {}

  private final SupportCaseRepository cases;
  private final PrepListRepository sheets;
  private final SupportEvents events;
  private final AppClock clock;

  OpenWork(
      SupportCaseRepository cases,
      PrepListRepository sheets,
      SupportEvents events,
      AppClock clock) {
    this.cases = cases;
    this.sheets = sheets;
    this.events = events;
    this.clock = clock;
  }

  Work of(UUID person) {
    return new Work(
        cases.findByAssigneeIdAndStatusOrderByCreatedAtAsc(person, SupportCase.OPEN).stream()
            .map(
                row ->
                    new Case(
                        row.getId(), SupportRules.ticket(row.getTicketNumber()), row.getSubject()))
            .toList(),
        sheets.findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(person).stream()
            .map(row -> new Sheet(row.getId(), row.getName()))
            .toList());
  }

  /**
   * Call it with the account locked. Cases go back to the waiting queue. A sheet has no queue, so
   * it moves to the admin who ended the access.
   */
  void release(Account person, UUID to, Consumer<AuditEntry> audit) {
    for (SupportCase row : cases.lockTakenBy(person.getId())) {
      row.release();
      cases.save(row);
      audit.accept(
          AuditEntry.of("case.release", "case", row.getId())
              .change("assigneeId", person.getId(), null)
              .change("status", SupportCase.OPEN, row.getStatus()));
      events.caseUpdated(row.getId(), row.getPharmacyId(), row.getOpenedBy());
    }
    for (PrepList row : sheets.findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(person.getId())) {
      String name = row.getName();
      if (sheets.existsByOwnerAccountIdAndNameKey(to, row.getNameKey())) {
        row.rename(row.freeName(), clock.instant());
      }
      row.moveTo(to);
      sheets.saveAndFlush(row);
      audit.accept(
          AuditEntry.of("prep.move", "prep_sheet", row.getId())
              .change("ownerId", person.getId(), to)
              .change("listName", name, row.getName()));
    }
  }
}
