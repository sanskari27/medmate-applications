package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.application.notifications.ports.InboxStream;
import in.medmate.pharmacy.domain.notifications.InboxRules;
import in.medmate.pharmacy.domain.notifications.PharmacyNotification;
import in.medmate.pharmacy.persistence.notifications.PharmacyNotificationRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class PharmacyInboxService {

  private final PharmacyNotificationRepository notifications;
  private final InboxStream stream;
  private final AppClock clock;

  public PharmacyInboxService(
      PharmacyNotificationRepository notifications, InboxStream stream, AppClock clock) {
    this.notifications = notifications;
    this.stream = stream;
    this.clock = clock;
  }

  @Transactional
  public void record(
      UUID pharmacyId,
      String type,
      String title,
      String body,
      String subjectId,
      String href,
      String dedupeKey) {
    if (pharmacyId == null || type == null || dedupeKey == null) {
      return;
    }
    if (notifications.existsByPharmacyIdAndDedupeKeyAndClearedAtIsNull(pharmacyId, dedupeKey)) {
      return;
    }
    PharmacyNotification row =
        PharmacyNotification.open(
            pharmacyId, type, title, body, subjectId, href, dedupeKey, clock.instant());
    try {
      notifications.saveAndFlush(row);
    } catch (DataIntegrityViolationException duplicate) {
      return;
    }
    InboxItem item = item(row);
    defer(() -> stream.created(item));
  }

  @Transactional(readOnly = true)
  public InboxList list() {
    Principal actor = reader();
    List<InboxItem> rows = new ArrayList<>();
    for (PharmacyNotification row :
        notifications.findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(
            actor.pharmacyId())) {
      if (InboxRules.visible(actor, row.getType())) {
        rows.add(item(row));
      }
    }
    return new InboxList(List.copyOf(rows));
  }

  @Transactional
  public void clear(UUID id) {
    Principal actor = reader();
    PharmacyNotification row =
        notifications
            .findByIdAndPharmacyIdAndClearedAtIsNull(id, actor.pharmacyId())
            .orElseThrow(() -> ApiException.notFound(InboxRules.MISSING));
    if (!InboxRules.visible(actor, row.getType())) {
      throw ApiException.notFound(InboxRules.MISSING);
    }
    row.clear(clock.instant());
    notifications.save(row);
    UUID pharmacyId = actor.pharmacyId();
    defer(() -> stream.cleared(pharmacyId, List.of(id), false));
  }

  @Transactional
  public void clearAll() {
    Principal actor = reader();
    List<UUID> ids = new ArrayList<>();
    for (PharmacyNotification row :
        notifications.findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(
            actor.pharmacyId())) {
      if (!InboxRules.visible(actor, row.getType())) {
        continue;
      }
      row.clear(clock.instant());
      notifications.save(row);
      ids.add(row.getId());
    }
    UUID pharmacyId = actor.pharmacyId();
    boolean all = remaining(pharmacyId) == 0;
    defer(() -> stream.cleared(pharmacyId, List.copyOf(ids), all));
  }

  public Principal reader() {
    Principal actor = CurrentPrincipal.require();
    if (!InboxRules.member(actor)) {
      throw ApiException.forbidden(InboxRules.CANNOT_READ);
    }
    return actor;
  }

  public SseEmitter open() {
    return stream.open(reader());
  }

  static InboxItem item(PharmacyNotification row) {
    return new InboxItem(
        row.getId(),
        row.getPharmacyId(),
        row.getType(),
        row.getTitle(),
        row.getBody(),
        row.getSubjectId(),
        row.getHref(),
        row.getCreatedAt());
  }

  private int remaining(UUID pharmacyId) {
    return notifications
        .findByPharmacyIdAndClearedAtIsNullOrderByCreatedAtDescIdDesc(pharmacyId)
        .size();
  }

  private static void defer(Runnable job) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              job.run();
            }
          });
      return;
    }
    job.run();
  }
}
