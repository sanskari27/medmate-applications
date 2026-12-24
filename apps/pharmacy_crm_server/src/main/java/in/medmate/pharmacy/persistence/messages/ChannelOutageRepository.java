package in.medmate.pharmacy.persistence.messages;

import in.medmate.pharmacy.domain.messages.ChannelOutage;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelOutageRepository extends JpaRepository<ChannelOutage, UUID> {

  Optional<ChannelOutage> findByChannelAndEndedAtIsNull(String channel);
}
