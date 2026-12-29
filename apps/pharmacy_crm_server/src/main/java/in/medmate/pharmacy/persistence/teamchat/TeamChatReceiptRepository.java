package in.medmate.pharmacy.persistence.teamchat;

import in.medmate.pharmacy.domain.teamchat.TeamChatReceipt;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamChatReceiptRepository extends JpaRepository<TeamChatReceipt, UUID> {

  List<TeamChatReceipt> findByMessageIdIn(Collection<UUID> messageIds);

  boolean existsByMessageIdAndAccountId(UUID messageId, UUID accountId);
}
