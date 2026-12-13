package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.FamilyMember;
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

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from FamilyMember member where member.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
