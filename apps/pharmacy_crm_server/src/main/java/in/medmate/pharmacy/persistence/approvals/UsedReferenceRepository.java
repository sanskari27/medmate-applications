package in.medmate.pharmacy.persistence.approvals;

import in.medmate.pharmacy.domain.approvals.UsedReference;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsedReferenceRepository extends JpaRepository<UsedReference, String> {

  /** Zero when somebody used the reference before. Waits for a transaction that uses it now. */
  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into used_reference (reference_key, used_for, used_id)
          values (:key, :usedFor, :id) on conflict do nothing
          """,
      nativeQuery = true)
  int use(@Param("key") String key, @Param("usedFor") String usedFor, @Param("id") UUID id);

  /** What the reference was first used for. Nobody else can look at it until the end. */
  @Query(
      value = "select used_for from used_reference where reference_key = :key for update",
      nativeQuery = true)
  Optional<String> lock(@Param("key") String key);
}
