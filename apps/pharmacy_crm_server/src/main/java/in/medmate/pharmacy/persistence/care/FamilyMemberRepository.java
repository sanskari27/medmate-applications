package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.FamilyMember;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FamilyMemberRepository extends JpaRepository<FamilyMember, UUID> {

  List<FamilyMember> findByAccountId(UUID accountId);

  Optional<FamilyMember> findByIdAndAccountId(UUID id, UUID accountId);

  Optional<FamilyMember> findByAccountIdAndRelation(UUID accountId, String relation);

  @Modifying(flushAutomatically = true)
  @Query(
      value =
          """
          insert into customer_family_member
            (id, account_id, display_name, relation, consent, created_at, updated_at)
          values (:id, :accountId, :name, 'self', true, :now, :now)
          on conflict do nothing
          """,
      nativeQuery = true)
  int openSelf(
      @Param("id") UUID id,
      @Param("accountId") UUID accountId,
      @Param("name") String name,
      @Param("now") Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from FamilyMember member where member.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
