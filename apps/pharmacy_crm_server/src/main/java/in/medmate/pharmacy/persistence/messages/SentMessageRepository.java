package in.medmate.pharmacy.persistence.messages;

import in.medmate.pharmacy.domain.messages.SentMessage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SentMessageRepository extends JpaRepository<SentMessage, UUID> {

  interface Counts {
    long getTotal();

    long getFailed();

    /** Those of the failed ones that are a fault of the channel itself. */
    long getFaults();
  }

  interface Waiting {
    long getTotal();

    long getStuck();

    Instant getOldestAt();

    /** The last try that failed because of the channel itself. */
    Instant getFaultAt();

    /** When the newest email was written that is late and was never tried. */
    Instant getUntriedAt();
  }

  /**
   * An email to try, as it was when the list was read. The number of tries belongs to the claim: a
   * row that is read later already has the try of another server in it.
   */
  interface Due {
    UUID getId();

    Instant getAt();

    int getAttempts();
  }

  /** A row without its text, so that a text that cannot be read does not hide the row. */
  interface Line {
    UUID getId();

    Instant getAt();

    String getChannel();

    String getType();

    String getReceiver();

    String getState();

    String getError();

    String getRecordType();

    String getRecordId();

    int getAttempts();

    Instant getNextTryAt();

    Instant getEndedAt();

    Instant getUsedAt();
  }

  /** An empty text turns a filter off. The type "care" finds both clinical types. */
  @Query(
      """
      select m.id as id, m.at as at, m.channel as channel, m.type as type, m.receiver as receiver,
        m.state as state, m.error as error, m.recordType as recordType, m.recordId as recordId,
        m.attempts as attempts, m.nextTryAt as nextTryAt, m.endedAt as endedAt, m.usedAt as usedAt
      from SentMessage m
      where (:person = '' or m.phone = :person or lower(m.email) = :person)
        and (:record = '' or m.recordId = :record)
        and (:channel = '' or m.channel = :channel)
        and (:state = '' or m.state = :state)
        and (:type = '' or m.type = :type
          or (:type = 'care' and m.type in ('prescription', 'medicine_request')))
      order by m.at desc, m.id desc
      """)
  Page<Line> search(
      @Param("person") String person,
      @Param("record") String record,
      @Param("channel") String channel,
      @Param("state") String state,
      @Param("type") String type,
      Pageable page);

  /** Emails to try now. */
  @Query(
      """
      select m.id as id, m.at as at, m.attempts as attempts from SentMessage m
      where m.state = 'waiting' and m.nextTryAt <= :now and m.at <= :before
      order by m.nextTryAt
      """)
  List<Due> due(@Param("now") Instant now, @Param("before") Instant before, Limit limit);

  /**
   * Older emails about the same record to the same address that wait too, the oldest first. They
   * must arrive before this one. One whose text cannot be read holds nothing up.
   */
  @Query(
      """
      select older.id as id, older.at as at, older.attempts as attempts from SentMessage m join SentMessage older
        on older.recordId = m.recordId and lower(older.email) = lower(m.email) and older.at < m.at
      where m.id = :id and older.state = 'waiting'
        and (older.error is null or older.error <> :unreadable)
      order by older.at
      """)
  List<Due> older(@Param("id") UUID id, @Param("unreadable") String unreadable);

  /**
   * Takes one try. Returns 0 when another server has it or had it since the list was read. A server
   * that stops now leaves the row for the next try after {@code until}.
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update SentMessage m set m.attempts = m.attempts + 1, m.nextTryAt = :next,
        m.busyUntil = :until
      where m.id = :id and m.state = 'waiting' and m.attempts = :attempts
        and (m.busyUntil is null or m.busyUntil <= :now)
      """)
  int claim(
      @Param("id") UUID id,
      @Param("attempts") int attempts,
      @Param("now") Instant now,
      @Param("until") Instant until,
      @Param("next") Instant next);

  /** Books the next try of an email whose text could not be read, without reading it. */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update SentMessage m set m.attempts = m.attempts + 1, m.error = :error, m.triedAt = :now,
        m.nextTryAt = :next
      where m.id = :id and m.state = 'waiting'
        and (m.busyUntil is null or m.busyUntil <= :now)
      """)
  void postpone(
      @Param("id") UUID id,
      @Param("error") String error,
      @Param("now") Instant now,
      @Param("next") Instant next);

  /**
   * Ends an email without another try and without reading its text. 0 when it has ended already or
   * when another server sends it now.
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update SentMessage m set m.state = 'failed', m.error = :error, m.endedAt = :now,
        m.nextTryAt = null, m.subject = null, m.body = null
      where m.id = :id and m.state = 'waiting'
        and (m.busyUntil is null or m.busyUntil <= :now)
      """)
  int fail(@Param("id") UUID id, @Param("error") String error, @Param("now") Instant now);

  /** Messages that ended in this time. The own faults are {@code MessageRules.OWN_FAULTS}. */
  @Query(
      """
      select count(m) as total, coalesce(sum(case when m.state = 'failed' then 1 else 0 end), 0)
        as failed,
        coalesce(sum(case when m.state = 'failed' and (m.error is null or m.error not in :own)
          then 1 else 0 end), 0) as faults
      from SentMessage m
      where m.channel = :channel and m.state <> 'waiting'
        and m.endedAt >= :from and m.endedAt <= :to
      """)
  Counts ended(
      @Param("channel") String channel,
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("own") Set<String> own);

  /** How many different addresses were refused with this error after this moment. */
  @Query(
      """
      select count(distinct lower(m.email)) from SentMessage m
      where m.channel = :channel and m.state in ('waiting', 'failed') and m.error = :error
        and coalesce(m.endedAt, m.triedAt) > :after
      """)
  long refused(
      @Param("channel") String channel,
      @Param("error") String error,
      @Param("after") Instant after);

  long countByUsedAtGreaterThanEqual(Instant from);

  /** Used codes that were sent after this moment and after the last code that failed. */
  @Query(
      """
      select count(m) from SentMessage m
      where m.channel = :channel and m.at > :after and m.usedAt is not null
        and not exists (
          select 1 from SentMessage failed
          where failed.channel = m.channel and failed.state = 'failed' and failed.endedAt >= m.at)
      """)
  long signIns(@Param("channel") String channel, @Param("after") Instant after);

  /** Stuck are those with a failed try and those that are older than {@code late}. */
  @Query(
      """
      select count(m) as total, min(m.at) as oldestAt,
        coalesce(sum(case when m.error is not null or m.at < :late then 1 else 0 end), 0) as stuck,
        max(case when m.error not in :own then m.triedAt end) as faultAt,
        max(case when m.attempts = 0 and m.at < :late then m.at end) as untriedAt
      from SentMessage m where m.channel = :channel and m.state = 'waiting'
      """)
  Waiting waiting(
      @Param("channel") String channel, @Param("late") Instant late, @Param("own") Set<String> own);

  @Query("select max(m.endedAt) from SentMessage m where m.channel = :channel and m.state = :state")
  Instant last(@Param("channel") String channel, @Param("state") String state);

  Optional<SentMessage> findFirstByPhoneAndAccountTypeAndTypeAndUsedAtIsNullOrderByAtDesc(
      String phone, String accountType, String type);

  /** The addresses that got this message about this record after this moment, the oldest first. */
  @Query(
      """
      select m.email from SentMessage m
      where m.recordId = :record and m.type = :type and m.email is not null and m.at > :since
      group by m.email order by min(m.at)
      """)
  List<String> addresses(
      @Param("type") String type,
      @Param("record") String recordId,
      @Param("since") Instant since,
      Limit most);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from SentMessage m where m.at < :before")
  int deleteOlder(@Param("before") Instant before);

  /** A rider, a shop or a member of staff can have the same number. Their rows stay. */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from SentMessage m where m.phone = :phone and m.accountType = 'customer'")
  int forgetCustomer(@Param("phone") String phone);
}
