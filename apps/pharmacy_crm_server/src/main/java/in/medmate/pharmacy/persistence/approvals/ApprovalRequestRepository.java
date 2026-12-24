package in.medmate.pharmacy.persistence.approvals;

import in.medmate.pharmacy.domain.approvals.ApprovalRequest;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from ApprovalRequest r where r.id = :id")
  Optional<ApprovalRequest> lock(@Param("id") UUID id);

  @Query(
      """
      select r.id from ApprovalRequest r
      where r.state = 'waiting' and r.type = :type and r.targetType = :targetType
        and r.targetId = :targetId
      """)
  Optional<UUID> waitingFor(
      @Param("type") String type,
      @Param("targetType") String targetType,
      @Param("targetId") String targetId);

  /**
   * The open request, unless somebody decides it at this moment. That decision then finds the
   * record changed. Waiting here would let both wait for each other.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
  @Query(
      """
      select r from ApprovalRequest r
      where r.state = 'waiting' and r.type = :type and r.targetType = :targetType
        and r.targetId = :targetId
      """)
  Optional<ApprovalRequest> lockFree(
      @Param("type") String type,
      @Param("targetType") String targetType,
      @Param("targetId") String targetId);

  /** Held until the transaction ends. Two payments to one receiver are counted one by one. */
  @Query(
      value = "select cast(pg_advisory_xact_lock(hashtextextended(:receiver, 0)) as text)",
      nativeQuery = true)
  String lockReceiver(@Param("receiver") String receiver);

  @Query(
      """
      select r.receiverId as receiverId, sum(r.amount) as amount from ApprovalRequest r
      where r.state = 'waiting' and r.receiverType = :type and r.receiverId in :ids
      group by r.receiverId
      """)
  List<ReceiverSum> waiting(@Param("type") String receiverType, @Param("ids") Collection<UUID> ids);

  List<ApprovalRequest> findByReceiverIdAndState(UUID receiverId, String state);

  @Query("select r.id from ApprovalRequest r where r.askedBy = :person and r.id in :ids")
  Set<UUID> askedBy(@Param("person") UUID person, @Param("ids") Collection<UUID> ids);

  @Query("select r.id from ApprovalRequest r where r.state = 'waiting' and r.id in :ids")
  List<UUID> stillWaiting(@Param("ids") Collection<UUID> ids);

  @Query(
      "select r.id from ApprovalRequest r where r.state = 'waiting' and r.askedAt <= :before"
          + " order by r.askedAt")
  List<UUID> olderThan(@Param("before") Instant before);

  @Query(
      "select r.id from ApprovalRequest r where r.state = 'waiting' and r.singleAdmin = true"
          + " order by r.askedAt")
  List<UUID> ofTheOnlyAdmin();

  @Query(
      """
      select r from ApprovalRequest r
      where (:state = '' or r.state = :state) and (:everybody = true or r.askedBy = :askedBy)
      """)
  Page<ApprovalRequest> search(
      @Param("state") String state,
      @Param("everybody") boolean everybody,
      @Param("askedBy") UUID askedBy,
      Pageable page);

  List<ApprovalRequest> findTop10ByReceiverIdAndIdNotOrderByAskedAtDesc(UUID receiverId, UUID id);

  List<ApprovalRequest> findTop10ByTargetTypeAndTargetIdAndIdNotOrderByAskedAtDesc(
      String targetType, String targetId, UUID id);
}
