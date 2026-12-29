package in.medmate.pharmacy.persistence.teamchat;

import in.medmate.pharmacy.domain.teamchat.TeamChatMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

public interface TeamChatMemberRepository extends JpaRepository<TeamChatMember, UUID> {

  List<TeamChatMember> findByThreadId(UUID threadId);

  List<TeamChatMember> findByAccountId(UUID accountId);

  Optional<TeamChatMember> findByThreadIdAndAccountId(UUID threadId, UUID accountId);

  long countByThreadId(UUID threadId);

  @Modifying
  @Transactional
  void deleteByThreadIdAndAccountId(UUID threadId, UUID accountId);
}
