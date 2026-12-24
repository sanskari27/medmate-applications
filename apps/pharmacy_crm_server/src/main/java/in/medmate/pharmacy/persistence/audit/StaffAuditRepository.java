package in.medmate.pharmacy.persistence.audit;

import in.medmate.pharmacy.domain.audit.StaffAuditRow;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Adds and reads. There is no method to change or delete a row, and the database refuses both. */
public interface StaffAuditRepository extends Repository<StaffAuditRow, UUID> {

  /**
   * Flushed at once: a mail or a refund that follows must not leave while the row can still fail.
   */
  StaffAuditRow saveAndFlush(StaffAuditRow row);

  Optional<StaffAuditRow> findById(UUID id);

  /** An empty text turns a filter off. */
  @Query(
      """
      select r from StaffAuditRow r
      where r.at >= :from and r.at < :to
        and (:person = ''
          or cast(r.actorAccountId as string) = :person
          or lower(r.actorName) like :name escape '\\')
        and (:action = '' or r.action = :action)
        and (:type = '' or r.recordType = :type)
        and (:record = '' or r.recordId = :record)
        and (:mark = '' or r.mark = :mark)
      order by r.at desc, r.id desc
      """)
  Page<StaffAuditRow> search(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("person") String person,
      @Param("name") String name,
      @Param("action") String action,
      @Param("type") String type,
      @Param("record") String record,
      @Param("mark") String mark,
      Pageable page);

  /**
   * Whether staff ever approved this rider. Only the stop of an approved rider has a reason code,
   * so it also shows an approval from before the log existed.
   */
  @Query(
      """
      select count(r) > 0 from StaffAuditRow r
      where r.recordType = 'rider' and r.recordId = :rider
        and (r.action = 'rider.approve' or (r.action = 'rider.reject' and r.reasonCode is not null))
      """)
  boolean riderApproved(@Param("rider") String rider);

  /** When this admin last created or enabled this person, or changed the roles. */
  @Query(
      """
      select max(r.at) from StaffAuditRow r
      where r.recordType = 'staff' and r.recordId = :person and r.actorAccountId = :admin
        and r.action in ('staff.create', 'staff.enable', 'staff.roles') and r.at > :since
      """)
  Optional<Instant> accessGiven(
      @Param("person") String person, @Param("admin") UUID admin, @Param("since") Instant since);

  /** How often this admin ended the sessions of this person. */
  @Query(
      """
      select count(r) from StaffAuditRow r
      where r.recordType = 'staff' and r.recordId = :person and r.actorAccountId = :admin
        and r.action = 'staff.sessions_end' and r.at > :since
      """)
  int sessionsEnded(
      @Param("person") String person, @Param("admin") UUID admin, @Param("since") Instant since);

  /** Changes in the catalogue that never reported back. */
  @Query(
      """
      select r from StaffAuditRow r
      where r.phase = 'started' and r.at < :to
        and not exists (select d.id from StaffAuditRow d where d.startedId = r.id)
      order by r.at
      """)
  List<StaffAuditRow> unfinished(@Param("to") Instant to);
}
