package in.medmate.pharmacy.persistence.teamchat;

import in.medmate.pharmacy.domain.teamchat.TeamChatThread;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamChatThreadRepository extends JpaRepository<TeamChatThread, UUID> {

  Optional<TeamChatThread> findByDirectLowAndDirectHigh(UUID directLow, UUID directHigh);
}
